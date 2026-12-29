package com.nightfall;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import java.util.ArrayList;
import java.util.List;

/** Blood on the floor, flying drops and the pieces that fall out. */
@Mod.EventBusSubscriber(modid = Nightfall.ID, value = Dist.CLIENT)
public final class ClientGore {
    private static final RandomSource RANDOM = RandomSource.create();
    private static final ResourceLocation WHITE = new ResourceLocation("textures/misc/white.png");
    private static final int LIFE = 2400;

    private static final class Decal {
        Vec3 pos;
        float size = 0.1f, target, angle = RANDOM.nextFloat() * 6.28f;
        int texture, age;
    }

    /** A drop, or an organ when size is large. */
    private static final class Bit {
        Vec3 pos, old, vel;
        float size;
        int color, age;
        boolean organ, resting;
    }

    private static final List<Decal> DECALS = new ArrayList<>();
    private static final List<Bit> BITS = new ArrayList<>();

    private static double random(double amount) {
        return (RANDOM.nextDouble() - 0.5) * 2 * amount;
    }

    /** kind: 0 = a limb, 1 = the head and the insides, 2 = a dying boss. */
    static void spawn(int entityId, int kind) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !ClientConfig.GORE.get()) return;
        Entity entity = mc.level.getEntity(entityId);
        if (entity == null) return;
        Vec3 at = entity.position().add(0, 1.0, 0);
        for (int i = 0; i < (kind == 0 ? 120 : 220); i++) bit(at, 0.025f + RANDOM.nextFloat() * 0.03f, 0x7A0408, 0.22, false);
        decal(mc.level, at, kind == 0 ? 2.0f : 3.2f, 3);
        for (int i = 0; i < 6; i++) decal(mc.level, at.add(random(1.6), 0, random(1.6)), 0.6f + RANDOM.nextFloat(), i % 3);
        if (kind == 0) {
            for (int i = 0; i < 4; i++) bit(at, 0.11f, i == 0 ? 0xE6DFC8 : 0x8E1018, 0.14, true);
        } else {
            int[] colors = {0x8E0A14, 0xC9707A, 0xC9707A, 0x5E2018, 0xC78A6E, 0xE6DFC8, 0xE6DFC8};
            for (int color : colors) bit(at, 0.2f, color, 0.16, true);
            for (int i = 0; i < 24; i++) bit(at, 0.1f, i % 3 == 0 ? 0xA84450 : 0xD4747E, 0.09, true);
        }
    }

    private static void bit(Vec3 at, float size, int color, double speed, boolean organ) {
        if (BITS.size() > 600) BITS.remove(0);
        Bit b = new Bit();
        b.pos = b.old = at;
        b.vel = new Vec3(random(speed), random(speed) + speed * 0.7, random(speed));
        b.size = size;
        b.color = color;
        b.organ = organ;
        BITS.add(b);
    }

    private static BlockHitResult clip(ClientLevel level, Vec3 from, Vec3 to) {
        var player = Minecraft.getInstance().player;
        if (player == null) return null;
        BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        return hit.getType() == HitResult.Type.BLOCK ? hit : null;
    }

    private static void decal(ClientLevel level, Vec3 from, float target, int texture) {
        BlockHitResult hit = clip(level, from, from.add(0, -4, 0));
        if (hit == null) return;
        if (DECALS.size() > 300) DECALS.remove(0);
        Decal d = new Decal();
        d.pos = hit.getLocation().add(0, 0.004 + RANDOM.nextFloat() * 0.01, 0);
        d.target = target;
        d.texture = texture;
        DECALS.add(d);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.level == null || mc.isPaused()) return;
        for (int i = BITS.size() - 1; i >= 0; i--) {
            Bit b = BITS.get(i);
            b.age++;
            b.old = b.pos;
            if (b.resting) {
                if (b.age > LIFE) BITS.remove(i);
                continue;
            }
            b.vel = b.vel.add(0, -0.045, 0).scale(0.97);
            BlockHitResult hit = clip(mc.level, b.pos, b.pos.add(b.vel));
            if (hit == null) {
                b.pos = b.pos.add(b.vel);
                if (b.age > 100) BITS.remove(i);
            } else if (b.organ) {
                b.pos = hit.getLocation().add(Vec3.atLowerCornerOf(hit.getDirection().getNormal()).scale(0.02));
                if (hit.getDirection().getStepY() > 0) {
                    b.resting = true;
                    decal(mc.level, b.pos.add(0, 0.2, 0), 0.5f, 3);
                } else {
                    b.vel = new Vec3(0, b.vel.y, 0);
                }
            } else {
                if (RANDOM.nextInt(4) == 0) decal(mc.level, hit.getLocation().add(0, 0.2, 0), 0.15f + RANDOM.nextFloat() * 0.3f, RANDOM.nextInt(3));
                BITS.remove(i);
            }
        }
        for (Decal d : DECALS) {
            d.age++;
            d.size += (d.target - d.size) * 0.03f;
        }
        DECALS.removeIf(d -> d.age > LIFE);
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || DECALS.isEmpty() && BITS.isEmpty()) return;
        Vec3 camera = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        String[] names = {"splat0", "splat1", "splat2", "pool"};
        for (int t = 0; t < names.length; t++) {
            VertexConsumer out = buffers.getBuffer(RenderType.entityTranslucent(
                new ResourceLocation(Nightfall.ID, "textures/gore/" + names[t] + ".png")));
            for (Decal d : DECALS) {
                if (d.texture != t) continue;
                Vec3 c = d.pos.subtract(camera);
                Vec3 u = new Vec3(Math.cos(d.angle), 0, Math.sin(d.angle)).scale(d.size / 2);
                Vec3 v = new Vec3(-u.z, 0, u.x);
                int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(d.pos.add(0, 0.1, 0)));
                int red = (int) (55 + 65 * Math.max(0f, 1f - d.age / 900f));
                int alpha = d.age > LIFE - 200 ? (LIFE - d.age) : 225;
                vertex(out, m, n, c.subtract(u).subtract(v), 0, 0, red << 16 | 0x0303, alpha, light);
                vertex(out, m, n, c.subtract(u).add(v), 0, 1, red << 16 | 0x0303, alpha, light);
                vertex(out, m, n, c.add(u).add(v), 1, 1, red << 16 | 0x0303, alpha, light);
                vertex(out, m, n, c.add(u).subtract(v), 1, 0, red << 16 | 0x0303, alpha, light);
            }
        }
        VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(WHITE));
        for (Bit b : BITS) {
            Vec3 c = b.old.lerp(b.pos, event.getPartialTick()).subtract(camera);
            int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(b.pos.add(0, 0.1, 0)));
            cube(out, m, n, c.add(0, b.size / 2, 0), b.size / 2, b.color, light);
        }
        buffers.endBatch();
    }

    private static void cube(VertexConsumer out, Matrix4f m, Matrix3f n, Vec3 c, float r, int color, int light) {
        for (int axis = 0; axis < 3; axis++)
            for (int sign = -1; sign <= 1; sign += 2) {
                float shade = axis == 1 ? (sign > 0 ? 1f : 0.55f) : axis == 0 ? 0.75f : 0.85f;
                int shaded = (int) ((color >> 16 & 255) * shade) << 16 | (int) ((color >> 8 & 255) * shade) << 8
                    | (int) ((color & 255) * shade);
                for (int[] k : new int[][] {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}}) {
                    double[] p = new double[3];
                    p[axis] = sign * r;
                    p[(axis + 1) % 3] = k[0] * r;
                    p[(axis + 2) % 3] = k[1] * r;
                    vertex(out, m, n, c.add(p[0], p[1], p[2]), 0.5f, 0.5f, shaded, 255, light);
                }
            }
    }

    private static void vertex(VertexConsumer out, Matrix4f m, Matrix3f n, Vec3 p, float u, float v,
                               int color, int alpha, int light) {
        out.vertex(m, (float) p.x, (float) p.y, (float) p.z)
           .color(color >> 16 & 255, color >> 8 & 255, color & 255, alpha)
           .uv(u, v)
           .overlayCoords(OverlayTexture.NO_OVERLAY)
           .uv2(light)
           .normal(n, 0, 1, 0)
           .endVertex();
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        DECALS.clear();
        BITS.clear();
    }
}
