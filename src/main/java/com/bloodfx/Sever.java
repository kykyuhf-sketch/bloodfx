package com.bloodfx;

import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

/**
 * Cutting limbs off any mob. The limbs are found in the mob's own model, hidden on the
 * living mob and dropped on the ground with the mob's own texture.
 */
@Mod.EventBusSubscriber(modid = "bloodfx", value = Dist.CLIENT)
public final class Sever {
    private static final RandomSource RANDOM = RandomSource.create();

    /** One or more model pieces that come off together, with their box in model space (blocks, y down). */
    static final class Limb {
        final List<ModelPart> parts = new ArrayList<>();
        final Vector3f min = new Vector3f(1e9f, 1e9f, 1e9f), max = new Vector3f(-1e9f, -1e9f, -1e9f);

        float volume() {
            return (max.x - min.x) * (max.y - min.y) * (max.z - min.z);
        }

        Vector3f center() {
            return new Vector3f(min).add(max).mul(0.5f);
        }

        private boolean samePivot(Limb other) {
            ModelPart a = parts.get(0), b = other.parts.get(0);
            return Math.abs(a.x - b.x) + Math.abs(a.y - b.y) + Math.abs(a.z - b.z) < 0.5f;
        }

        private void take(Limb other) {
            parts.addAll(other.parts);
            min.min(other.min);
            max.max(other.max);
        }
    }

    private static final class Wound {
        final LivingEntity entity;
        final Vector3f pivot;
        final int color;
        int age;

        Wound(LivingEntity entity, Vector3f pivot, int color) {
            this.entity = entity;
            this.pivot = pivot;
            this.color = color;
        }
    }

    private static final Map<Integer, Set<ModelPart>> LOST = new HashMap<>();
    private static final List<ModelPart> HIDDEN = new ArrayList<>();
    private static final List<Wound> WOUNDS = new ArrayList<>();

    static void clear() {
        LOST.clear();
        WOUNDS.clear();
    }

    private static void collect(Object value, Set<ModelPart> seen, List<ModelPart> out, int depth) {
        if (!(value instanceof ModelPart part) || depth > 3 || !seen.add(part)) return;
        boolean[] own = {false};
        part.visit(new PoseStack(), (pose, path, index, cube) -> own[0] |= path.isEmpty());
        if (own[0]) {
            out.add(part);
            return;
        }
        // an empty joint: look at what hangs from it
        for (Field field : ModelPart.class.getDeclaredFields()) {
            if (!Map.class.isAssignableFrom(field.getType())) continue;
            try {
                field.setAccessible(true);
                for (Object child : ((Map<?, ?>) field.get(part)).values()) collect(child, seen, out, depth + 1);
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // this model simply cannot be cut
            }
        }
    }

    /** Everything that can come off: all groups of the model except the biggest one, the body. */
    private static List<Limb> limbs(Object model) {
        Set<ModelPart> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        List<ModelPart> parts = new ArrayList<>();
        for (Class<?> type = model.getClass(); type != null && type != Object.class; type = type.getSuperclass())
            for (Field field : type.getDeclaredFields()) {
                if (!ModelPart.class.isAssignableFrom(field.getType())) continue;
                try {
                    field.setAccessible(true);
                    collect(field.get(model), seen, parts, 0);
                } catch (ReflectiveOperationException | RuntimeException ignored) {
                    // skip what cannot be read
                }
            }
        List<Limb> limbs = new ArrayList<>();
        for (ModelPart part : parts) {
            Limb limb = new Limb();
            limb.parts.add(part);
            part.visit(new PoseStack(), (pose, path, index, cube) -> {
                for (int i = 0; i < 8; i++) {
                    Vector3f corner = new Vector3f((i & 1) == 0 ? cube.minX : cube.maxX,
                        (i & 2) == 0 ? cube.minY : cube.maxY, (i & 4) == 0 ? cube.minZ : cube.maxZ).div(16f);
                    pose.pose().transformPosition(corner);
                    limb.min.min(corner);
                    limb.max.max(corner);
                }
            });
            limbs.add(limb);
        }
        limbs.sort((a, b) -> Float.compare(b.volume(), a.volume()));
        if (limbs.isEmpty()) return limbs;
        Limb body = limbs.remove(0);
        // hats, sleeves and beaks stay with the piece they sit on
        for (int i = 0; i < limbs.size(); i++)
            for (int j = limbs.size() - 1; j > i; j--) {
                Limb big = limbs.get(i), small = limbs.get(j);
                boolean overlay = big.center().distance(small.center()) < 0.13f;
                if (overlay || big.samePivot(small) && small.volume() < big.volume() * 0.3f) {
                    big.take(small);
                    limbs.remove(j);
                }
            }
        // overlays of the body (jacket) must not come off on their own
        limbs.removeIf(l -> l.center().distance(body.center()) < 0.13f || l.volume() < 0.001f);
        return limbs;
    }

    private static Vec3 toWorld(LivingEntity e, Vector3f model) {
        float scale = e.isBaby() ? 0.55f : 1f;
        Vector3f p = new Vector3f(-model.x, 1.501f - model.y, model.z).mul(scale)
            .rotateY((180f - e.yBodyRot) * Mth.DEG_TO_RAD);
        return e.position().add(p.x, p.y, p.z);
    }

    /** Cuts off the limb closest to the line of sight, or a random one. */
    static boolean cut(LivingEntity e, Vec3 eye, Vec3 look, int color) {
        if (!(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(e) instanceof LivingEntityRenderer<?, ?> renderer))
            return false;
        Set<ModelPart> lost = LOST.computeIfAbsent(e.getId(), id -> Collections.newSetFromMap(new IdentityHashMap<>()));
        List<Limb> limbs = limbs(renderer.getModel());
        limbs.removeIf(l -> lost.contains(l.parts.get(0)));
        if (limbs.isEmpty()) return false;
        Limb limb = limbs.get(RANDOM.nextInt(limbs.size()));
        if (eye != null) {
            double best = Double.MAX_VALUE;
            for (Limb candidate : limbs) {
                Vec3 to = toWorld(e, candidate.center()).subtract(eye);
                double off = to.subtract(look.scale(to.dot(look))).lengthSqr();
                if (off < best) {
                    best = off;
                    limb = candidate;
                }
            }
        }
        lost.addAll(limb.parts);

        Vector3f center = limb.center();
        Vec3 at = toWorld(e, center);
        Vec3 push = look == null ? Vec3.ZERO : look.scale(0.12);
        Debris piece = new Debris(List.of(), 0.1f, texture(renderer, e), at,
            new Vec3(push.x + (RANDOM.nextDouble() - 0.5) * 0.12, 0.2, push.z + (RANDOM.nextDouble() - 0.5) * 0.12),
            0.2f + RANDOM.nextFloat() * 0.3f);
        piece.limb = limb;
        piece.poses = limb.parts.stream().map(ModelPart::storePose).toArray(PartPose[]::new);
        piece.yaw = e.yBodyRot;
        piece.scale = e.isBaby() ? 0.55f : 1f;
        piece.wet = color != 0;
        piece.blood = color;
        Gore.add(piece);

        ModelPart joint = limb.parts.get(0);
        if (color != 0) {
            WOUNDS.add(new Wound(e, new Vector3f(joint.x / 16f, joint.y / 16f, joint.z / 16f), color));
            Blood.splash(at, push, 40, 0.12, color);
        }
        return true;
    }

    @SuppressWarnings("unchecked")
    private static <T extends LivingEntity> ResourceLocation texture(LivingEntityRenderer<?, ?> renderer, T entity) {
        return ((LivingEntityRenderer<T, ?>) renderer).getTextureLocation(entity);
    }

    @SubscribeEvent
    public static void attack(AttackEntityEvent event) {
        var player = event.getEntity();
        if (!player.level().isClientSide || player != Minecraft.getInstance().player) return;
        if (!(event.getTarget() instanceof LivingEntity target) || ClientEvents.skin(target) != null
                || target.isDeadOrDying() || !Mobs.cuttable(target)) return;
        var item = player.getMainHandItem().getItem();
        // only a full swing with a blade cuts
        if (!(item instanceof SwordItem || item instanceof AxeItem) || player.getAttackStrengthScale(0.5f) < 0.85f) return;
        if (RANDOM.nextFloat() < (item instanceof AxeItem ? 0.6f : 0.45f))
            cut(target, player.getEyePosition(), player.getViewVector(1f), Mobs.blood(target));
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.level == null || mc.isPaused()) return;
        for (Wound w : WOUNDS) {
            w.age++;
            if (!w.entity.isAlive() || w.age % 3 != 0) continue;
            Blood.drop(toWorld(w.entity, w.pivot),
                new Vec3((RANDOM.nextDouble() - 0.5) * 0.1, 0.05, (RANDOM.nextDouble() - 0.5) * 0.1), w.color);
        }
        WOUNDS.removeIf(w -> w.age > 160 || w.entity.isRemoved());
        if (mc.level.getGameTime() % 200 == 0) LOST.keySet().removeIf(id -> mc.level.getEntity(id) == null);
    }

    // the model is shared by all mobs of a kind, so parts are hidden only while this one is drawn
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void before(RenderLivingEvent.Pre<?, ?> event) {
        Set<ModelPart> lost = LOST.get(event.getEntity().getId());
        if (lost == null) return;
        for (ModelPart part : lost)
            if (part.visible) {
                part.visible = false;
                HIDDEN.add(part);
            }
    }

    @SubscribeEvent
    public static void after(RenderLivingEvent.Post<?, ?> event) {
        HIDDEN.forEach(part -> part.visible = true);
        HIDDEN.clear();
    }
}
