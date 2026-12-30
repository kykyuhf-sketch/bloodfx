package com.bloodfx;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Blood and insides for every mob: a spray on each hit, a trail while wounded,
 * and organs, bones and a pool on death. Modded mobs bleed red.
 */
@Mod.EventBusSubscriber(modid = "bloodfx", value = Dist.CLIENT)
public final class Mobs {
    private static final RandomSource RANDOM = RandomSource.create();

    /** What a mob is made of. */
    private record Kind(int blood, boolean organs, boolean bones) {
    }

    private static final Kind FLESH = new Kind(Blood.RED, true, true);
    private static final Kind UNDEAD = new Kind(0x4E0606, true, true);
    private static final Kind BONES = new Kind(0, false, true);
    private static final Kind BUG = new Kind(0x4F7A14, true, false);
    private static final Kind ENDER = new Kind(0x5A1478, true, true);
    private static final Kind SLIME = new Kind(0x3C9E3C, false, false);
    private static final Kind MAGMA = new Kind(0xE06A10, false, false);
    private static final Kind SQUID = new Kind(0x142840, true, false);
    private static final Kind NOTHING = new Kind(0, false, false);

    private static final Map<Integer, Integer> HURT = new HashMap<>();
    private static final Map<Integer, Float> HEALTH = new HashMap<>();

    private static Kind kind(LivingEntity e) {
        EntityType<?> t = e.getType();
        if (e instanceof ArmorStand || t == EntityType.IRON_GOLEM || t == EntityType.SNOW_GOLEM || t == EntityType.VEX
                || t == EntityType.BLAZE || t == EntityType.SHULKER || t == EntityType.ALLAY) return NOTHING;
        if (t == EntityType.SKELETON || t == EntityType.STRAY || t == EntityType.WITHER_SKELETON
                || t == EntityType.SKELETON_HORSE || t == EntityType.WITHER) return BONES;
        if (t == EntityType.SPIDER || t == EntityType.CAVE_SPIDER || t == EntityType.SILVERFISH
                || t == EntityType.ENDERMITE || t == EntityType.BEE || t == EntityType.CREEPER) return BUG;
        if (t == EntityType.ENDERMAN || t == EntityType.ENDER_DRAGON) return ENDER;
        if (t == EntityType.SLIME) return SLIME;
        if (t == EntityType.MAGMA_CUBE) return MAGMA;
        if (t == EntityType.SQUID || t == EntityType.GLOW_SQUID) return SQUID;
        if (t == EntityType.ZOMBIE || t == EntityType.HUSK || t == EntityType.DROWNED || t == EntityType.ZOMBIE_VILLAGER
                || t == EntityType.ZOMBIFIED_PIGLIN || t == EntityType.ZOGLIN || t == EntityType.PHANTOM
                || t == EntityType.ZOMBIE_HORSE) return UNDEAD;
        return FLESH;
    }

    static boolean cuttable(LivingEntity e) {
        Kind k = kind(e);
        return k.organs || k.bones;
    }

    static int blood(LivingEntity e) {
        return kind(e).blood;
    }

    static void clear() {
        HURT.clear();
        HEALTH.clear();
    }

    private static double random(double amount) {
        return (RANDOM.nextDouble() - 0.5) * 2 * amount;
    }

    private static Vec3 somewhere(LivingEntity e) {
        double w = e.getBbWidth() * 0.35;
        return e.position().add(random(w), e.getBbHeight() * (0.35 + RANDOM.nextDouble() * 0.45), random(w));
    }

    @SubscribeEvent
    public static void living(LivingEvent.LivingTickEvent event) {
        LivingEntity e = event.getEntity();
        if (!(e.level() instanceof ClientLevel level)) return;
        Kind kind = kind(e);
        if (kind == NOTHING) return;
        int id = e.getId();
        boolean fresh = e.hurtTime > HURT.getOrDefault(id, 0);
        HURT.put(id, e.hurtTime);
        float before = HEALTH.getOrDefault(id, e.getMaxHealth());
        HEALTH.put(id, e.getHealth());
        boolean cubes = ClientEvents.skin(e) != null;

        if (fresh) {
            // stronger hits throw more; a hit we cannot measure counts as a small one
            float damage = Math.max(1f, before - e.getHealth());
            Vec3 at = somewhere(e);
            Vec3 push = away(e, at).scale(0.12);
            if (kind.blood != 0) {
                Blood.splash(at, push, 10 + (int) Math.min(50, damage * 5), 0.09, kind.blood);
                if (damage >= 5) Blood.splash(at, push.scale(-0.6), 14, 0.07, kind.blood);
            }
            if (!cubes) {
                if (kind == BONES) chips(at, push, 6, Part.BONE);
                else if (damage >= 5 && kind.organs) chips(at, push, 3, Part.FLESH);
            }
            sound(level, at, "hit", 0.6f);
        }

        float health = e.getHealth() / e.getMaxHealth();
        // wounded mobs leave a trail
        if (kind.blood != 0 && e.isAlive() && health < 0.6f && e.tickCount % (health < 0.3f ? 3 : 8) == 0)
            Blood.drop(somewhere(e), new Vec3(random(0.02), 0, random(0.02)), kind.blood);

        if (e.deathTime == 1 && !cubes && !e.getPersistentData().getBoolean("bloodfxDead")) {
            e.getPersistentData().putBoolean("bloodfxDead", true);
            die(level, e, kind);
        }
    }

    /** Away from the local player if they are close, so blood flies along the swing. */
    private static Vec3 away(LivingEntity e, Vec3 at) {
        var player = Minecraft.getInstance().player;
        if (player == null || player == e || player.distanceToSqr(e) > 36) return new Vec3(random(1), 0.3, random(1)).normalize();
        return at.subtract(player.getEyePosition()).normalize();
    }

    private static void die(ClientLevel level, LivingEntity e, Kind kind) {
        Vec3 center = e.position().add(0, e.getBbHeight() * 0.55, 0);
        float volume = (float) Math.min(4, e.getBbWidth() * e.getBbWidth() * e.getBbHeight());
        float size = (float) Math.max(0.035, Math.min(0.11, Math.cbrt(volume) * 0.06));
        if (kind.blood != 0) {
            Blood.splash(center, Vec3.ZERO, 40 + (int) (volume * 30), 0.16, kind.blood);
            Blood.pool(level, center, 0.8f + e.getBbWidth(), kind.blood);
        }
        // death tears off a limb or two
        if (cuttable(e))
            for (int i = 0; i < 1 + RANDOM.nextInt(2); i++) Sever.cut(e, null, null, kind.blood);
        if (kind.organs) {
            organ(center, Part.HEART, 2, size, kind.blood);
            organ(center, Part.LUNG, 3, size, kind.blood);
            organ(center, Part.LUNG, 3, size, kind.blood);
            organ(center, Part.LIVER, 3, size, kind.blood);
            organ(center, Part.STOMACH, 2, size, kind.blood);
            if (e.getBbHeight() > 0.6f) organ(center, Part.BRAIN, 2, size, kind.blood);
            for (int i = 0; i < 3 + (int) (volume * 3); i++) intestine(center, size * 0.7f, kind.blood);
        }
        if (kind.bones)
            for (int i = 0; i < 4 + (int) (volume * 4); i++) bone(center, size * 0.7f, kind.blood);
        if (!kind.organs && kind.blood != 0) chips(center, Vec3.ZERO, 12 + (int) (volume * 10), Part.NONE, size, kind.blood);
        sound(level, center, "sever", 1f);
    }

    private static Vec3 burst() {
        return new Vec3(random(0.12), 0.1 + RANDOM.nextDouble() * 0.14, random(0.12));
    }

    private static void add(List<Debris.Cube> cubes, float size, Vec3 at, Vec3 vel, int blood) {
        Debris debris = new Debris(cubes, size, Cubes.WHITE, at.add(random(0.15), random(0.15), random(0.15)), vel,
            (float) random(0.3));
        if (blood != 0) {
            debris.wet = true;
            debris.blood = blood;
        }
        Gore.add(debris);
    }

    /** A lumpy block of cubes, width x width x width with a few corners missing. */
    private static void organ(Vec3 at, int material, int width, float size, int blood) {
        List<Debris.Cube> cubes = new ArrayList<>();
        float middle = (width - 1) / 2f;
        for (int x = 0; x < width; x++)
            for (int y = 0; y < width; y++)
                for (int z = 0; z < width; z++) {
                    boolean corner = width > 2 && x != 1 && y != 1 && z != 1;
                    if (corner && RANDOM.nextBoolean()) continue;
                    cubes.add(new Debris.Cube((x - middle) * size, (y - middle) * size, (z - middle) * size,
                        Cubes.color(material, RANDOM.nextInt(100))));
                }
        add(cubes, size, at, burst(), blood);
    }

    private static void intestine(Vec3 at, float size, int blood) {
        List<Debris.Cube> cubes = new ArrayList<>();
        for (int i = -4; i <= 4; i++)
            cubes.add(new Debris.Cube(i * size * 0.8f, 0, (float) Math.sin(i * 1.3) * size, Cubes.color(Part.GUT, i + 9)));
        add(cubes, size, at, burst(), blood);
    }

    private static void bone(Vec3 at, float size, int blood) {
        List<Debris.Cube> cubes = new ArrayList<>();
        for (int i = -2; i <= 2; i++) cubes.add(new Debris.Cube(i * size, 0, 0, Cubes.color(Part.BONE, i + 5)));
        cubes.add(new Debris.Cube(-2 * size, size, 0, Cubes.color(Part.BONE, 1)));
        cubes.add(new Debris.Cube(2 * size, size, 0, Cubes.color(Part.BONE, 2)));
        add(cubes, size, at, burst(), blood);
    }

    private static void chips(Vec3 at, Vec3 push, int count, int material) {
        chips(at, push, count, material, 0.05f, 0);
    }

    /** Small single cubes. With no material they take the color of the blood (slime). */
    private static void chips(Vec3 at, Vec3 push, int count, int material, float size, int color) {
        for (int i = 0; i < count; i++) {
            int c = material == Part.NONE ? color : Cubes.color(material, RANDOM.nextInt(100));
            Gore.add(new Debris(List.of(new Debris.Cube(0, 0, 0, c)), size, Cubes.WHITE, at,
                push.add(random(0.08), 0.05 + random(0.08), random(0.08)), (float) random(0.5)));
        }
    }

    private static void sound(ClientLevel level, Vec3 at, String name, float volume) {
        SoundEvent event = SoundEvent.createVariableRangeEvent(new ResourceLocation("bloodfx", name));
        level.playLocalSound(at.x, at.y, at.z, event, SoundSource.HOSTILE, volume, 0.9f + RANDOM.nextFloat() * 0.2f, false);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.level == null || mc.level.getGameTime() % 200 != 0) return;
        HURT.keySet().removeIf(id -> mc.level.getEntity(id) == null);
        HEALTH.keySet().removeIf(id -> mc.level.getEntity(id) == null);
    }
}
