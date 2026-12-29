package com.nightfall;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Stands still while somebody looks at it, rushes when they look away. */
public class Stalker extends Horror {
    public Stalker(EntityType<? extends Stalker> type, Level level) {
        super(type, level);
        setMaxUpStep(1.0f);
    }

    static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes()
            .add(Attributes.MAX_HEALTH, 40).add(Attributes.ATTACK_DAMAGE, 8)
            .add(Attributes.MOVEMENT_SPEED, 0.36).add(Attributes.FOLLOW_RANGE, 48);
    }

    private int stun;

    boolean stunned() {
        return stun > 0;
    }

    void stun(int ticks) {
        stun = ticks;
    }

    void wake() {
        stun = 0;
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        if (stunned()) return false;
        if (target instanceof ServerPlayer player && Grab.start(this, player)) return true;
        return super.doHurtTarget(target);
    }

    protected boolean watched() {
        if (hasCustomName() && getTarget() != null && distanceToSqr(getTarget()) < 16) return false;
        for (Player player : level().players()) {
            if (player.isSpectator() || player.isCreative() || player.distanceToSqr(this) > 48 * 48) continue;
            Vec3 to = position().add(0, getBbHeight() * 0.7, 0).subtract(player.getEyePosition()).normalize();
            if (player.getViewVector(1f).dot(to) > 0.8 && player.hasLineOfSight(this)) return true;
        }
        return false;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (!level().isClientSide && stun > 0) stun--;
        if (!level().isClientSide && getTarget() != null && (stunned() || watched())) {
            getNavigation().stop();
            getMoveControl().setWantedPosition(getX(), getY(), getZ(), 0);
            setZza(0);
            setDeltaMovement(0, Math.min(getDeltaMovement().y, 0), 0);
        }
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return Nightfall.STALKER_AMBIENT.get();
    }
}
