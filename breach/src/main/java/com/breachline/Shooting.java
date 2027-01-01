package com.breachline;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

final class Shooting {
    private static final DustParticleOptions BLOOD = new DustParticleOptions(new Vector3f(0.45f, 0f, 0f), 1.4f);

    static void shoot(LivingEntity shooter, Vec3 aim, GunItem gun, float damage, double spread) {
        if (!(shooter.level() instanceof ServerLevel level)) return;
        RandomSource random = shooter.getRandom();
        SoundEvent shot = gun.scope ? BreachLine.SHOT_SNIPER.get() : gun.pellets > 1 ? BreachLine.SHOT_SHOTGUN.get()
                : gun.delay >= 4 ? BreachLine.SHOT_PISTOL.get() : BreachLine.SHOT_RIFLE.get();
        level.playSound(null, shooter.getX(), shooter.getEyeY(), shooter.getZ(), shot,
                SoundSource.PLAYERS, 2f, 0.95f + random.nextFloat() * 0.1f);
        Vec3 from = shooter.getEyePosition();
        for (int n = 0; n < gun.pellets; n++) {
            Vec3 dir = aim.add(random.nextGaussian() * spread, random.nextGaussian() * spread,
                    random.nextGaussian() * spread).normalize();
            trace(level, shooter, from, dir, damage);
        }
    }

    private static void trace(ServerLevel level, LivingEntity shooter, Vec3 from, Vec3 dir, float damage) {
        Vec3 to = from.add(dir.scale(80));
        BlockHitResult block = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter));
        if (block.getType() != HitResult.Type.MISS) to = block.getLocation();

        LivingEntity target = null;
        Vec3 point = null;
        for (Entity e : level.getEntities(shooter, new AABB(from, to).inflate(1),
                x -> x instanceof LivingEntity && x.isAlive() && !x.isSpectator())) {
            if (Match.friends(shooter, (LivingEntity) e)) continue;
            Vec3 hit = e.getBoundingBox().inflate(0.1).clip(from, to).orElse(null);
            if (hit != null && (point == null || from.distanceToSqr(hit) < from.distanceToSqr(point))) {
                target = (LivingEntity) e;
                point = hit;
            }
        }

        Vec3 end = point != null ? point : to;
        double length = from.distanceTo(end);
        for (double d = 2; d < length; d += 2.5) {
            Vec3 p = from.add(dir.scale(d));
            level.sendParticles(ParticleTypes.CRIT, p.x, p.y - 0.1, p.z, 1, 0, 0, 0, 0);
        }

        if (target == null) {
            if (block.getType() != HitResult.Type.MISS)
                level.sendParticles(ParticleTypes.SMOKE, end.x, end.y, end.z, 4, 0.05, 0.05, 0.05, 0.01);
            return;
        }
        boolean head = point.y > target.getEyeY() - 0.25;
        DamageSource source = shooter instanceof ServerPlayer player
                ? level.damageSources().playerAttack(player)
                : level.damageSources().mobAttack(shooter);
        target.invulnerableTime = 0;
        if (!target.hurt(source, head ? damage * 2.5f : damage)) return;
        level.sendParticles(BLOOD, point.x, point.y, point.z, head ? 40 : 14, 0.15, 0.15, 0.15, 0.05);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.REDSTONE_BLOCK.defaultBlockState()),
                point.x, point.y, point.z, head ? 30 : 8, 0.1, 0.1, 0.1, 0.15);
        Splats.spray(level, point, dir, head, shooter);
        if (shooter instanceof ServerPlayer player)
            player.playNotifySound(SoundEvents.ARROW_HIT_PLAYER, SoundSource.PLAYERS, 0.6f, head ? 1.6f : 1f);
    }
}
