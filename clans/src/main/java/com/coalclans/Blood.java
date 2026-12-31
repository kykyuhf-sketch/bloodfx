package com.coalclans;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/** Краплі крові летять, падають і лишають плями на блоках. Тільки клієнт. */
final class Blood {
    private static final int[] COLORS = {0x5E0303, 0x4A0101, 0x720606, 0x3C0000};
    private static final Random R = new Random();

    private static final class Drop {
        double x, y, z, px, py, pz, vx, vy, vz;
        float size;
        int color;
    }

    private record Stain(double x, double y, double z, float size, float angle, int color, long born) {}

    private static final List<Drop> DROPS = new ArrayList<>();
    private static final List<Stain> STAINS = new ArrayList<>();
    private static final Map<LivingEntity, Integer> HURT = new WeakHashMap<>();
    /** гравці, в яких зараз іде битва */
    static final Set<UUID> FIGHTERS = new HashSet<>();
    private static ClientLevel world;
    private static long time;

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != world) {
            world = mc.level;
            DROPS.clear();
            STAINS.clear();
            HURT.clear();
        }
        if (world == null || mc.isPaused()) return;
        time++;
        FIGHTERS.clear();
        for (var e : world.entitiesForRendering()) {
            if (e instanceof Statue s && s.isAlive() && s.team() == 0 && s.owner() != null) FIGHTERS.add(s.owner());
        }
        for (var e : world.entitiesForRendering()) {
            if (e instanceof Statue s) chips(s);
            boolean fighter = e instanceof Stickman || e instanceof Player p && FIGHTERS.contains(p.getUUID());
            if (!fighter) continue;
            LivingEntity living = (LivingEntity) e;
            int last = HURT.getOrDefault(living, 0);
            HURT.put(living, living.hurtTime);
            if (living.hurtTime > last) {
                Vec3 v = living.position().subtract(living.xo, living.yo, living.zo);
                spray(living.getX(), living.getY() + living.getBbHeight() * 0.65, living.getZ(), v.x * 0.6, v.z * 0.6, 26);
            }
            if (e instanceof Stickman s && s.headOff() && s.deathTime > 0 && s.deathTime <= 28 && (s.deathTime & 3) != 3) {
                float[] pose = Poses.sample(s.deathPose(), s.deathTime / 20f);
                double unit = s.kind().scale / 32.0;
                Vec3 ahead = Vec3.directionFromRotation(0, s.corpseYaw());
                spray(s.getX() + ahead.x * pose[2] * unit, s.getY() + pose[3] * unit, s.getZ() + ahead.z * pose[2] * unit, 0, 0, 5);
            }
        }
        for (Iterator<Drop> it = DROPS.iterator(); it.hasNext();) {
            Drop d = it.next();
            d.px = d.x;
            d.py = d.y;
            d.pz = d.z;
            d.vy -= 0.045;
            d.x += d.vx;
            d.y += d.vy;
            d.z += d.vz;
            BlockPos at = BlockPos.containing(d.x, d.y, d.z);
            var shape = world.getBlockState(at).getCollisionShape(world, at);
            if (!shape.isEmpty() && d.y - at.getY() <= shape.max(net.minecraft.core.Direction.Axis.Y)) {
                double floor = Ground.top(world, d.px, d.py, d.pz);
                STAINS.add(new Stain(d.px, floor + 0.004 + R.nextDouble() * 0.006, d.pz, d.size * (1.6f + R.nextFloat() * 1.8f),
                    R.nextFloat() * 3.14f, d.color, time));
                it.remove();
            } else if (d.y < world.getMinBuildHeight()) {
                it.remove();
            }
        }
        while (STAINS.size() > 900) STAINS.remove(0);
        STAINS.removeIf(s -> time - s.born() > 900);
    }

    /** удар по статуї вибиває крихти каменю */
    private static void chips(Statue s) {
        int last = HURT.getOrDefault(s, 0);
        HURT.put(s, s.hurtTime);
        if (s.hurtTime <= last) return;
        var stone = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState());
        for (int i = 0; i < 24; i++) {
            world.addParticle(stone, s.getX() + R.nextGaussian() * 0.4, s.getY() + 1 + R.nextDouble() * 3,
                s.getZ() + R.nextGaussian() * 0.4, R.nextGaussian() * 0.1, 0.1, R.nextGaussian() * 0.1);
        }
        world.playLocalSound(s.getX(), s.getY() + 2, s.getZ(), SoundEvents.STONE_BREAK, SoundSource.BLOCKS, 1, 0.7f, false);
    }

    static void spray(double x, double y, double z, double vx, double vz, int count) {
        for (int i = 0; i < count && DROPS.size() < 700; i++) {
            Drop d = new Drop();
            d.x = d.px = x + (R.nextDouble() - 0.5) * 0.15;
            d.y = d.py = y + (R.nextDouble() - 0.5) * 0.25;
            d.z = d.pz = z + (R.nextDouble() - 0.5) * 0.15;
            d.vx = vx * R.nextDouble() + R.nextGaussian() * 0.07;
            d.vy = R.nextDouble() * 0.28 - 0.03;
            d.vz = vz * R.nextDouble() + R.nextGaussian() * 0.07;
            d.size = 0.025f + R.nextFloat() * R.nextFloat() * 0.06f;
            d.color = COLORS[R.nextInt(COLORS.length)];
            DROPS.add(d);
        }
    }

    static void render(PoseStack pose, Vec3 camera, float partial) {
        if (world == null || DROPS.isEmpty() && STAINS.isEmpty()) return;
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        Brush b = new Brush(pose, buffers, 0);
        for (Stain s : STAINS) {
            if (camera.distanceToSqr(s.x(), s.y(), s.z()) > 48 * 48) continue;
            b.light = LevelRenderer.getLightColor(world, BlockPos.containing(s.x(), s.y() + 0.1, s.z()));
            float shrink = Math.min(1, (900 - (time - s.born())) / 100f);
            b.push();
            pose.translate(s.x(), s.y(), s.z());
            b.spin(s.angle());
            float r = s.size() * shrink;
            b.box(-r, 0, -r * 0.55f, r, 0.002f, r * 0.55f, s.color());
            b.box(-r * 0.5f, 0, -r * 0.85f, r * 0.6f, 0.0025f, r * 0.85f, s.color());
            b.pop();
        }
        for (Drop d : DROPS) {
            b.light = LevelRenderer.getLightColor(world, BlockPos.containing(d.x, d.y, d.z));
            b.push();
            pose.translate(d.px + (d.x - d.px) * partial, d.py + (d.y - d.py) * partial, d.pz + (d.z - d.pz) * partial);
            float s = d.size;
            b.bone(0, 0, 0, (float) -d.vx * 0.5f, (float) -d.vy * 0.5f + 0.02f, (float) -d.vz * 0.5f, s, d.color);
            b.pop();
        }
        pose.popPose();
        buffers.endBatch(RenderType.entityCutoutNoCull(Brush.WHITE));
    }

    private Blood() {}
}
