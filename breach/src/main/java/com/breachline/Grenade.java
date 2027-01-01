package com.breachline;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;

public final class Grenade extends ThrowableItemProjectile {
    public Grenade(EntityType<? extends Grenade> type, Level level) {
        super(type, level);
    }

    public Grenade(Level level, LivingEntity owner) {
        super(BreachLine.GRENADE.get(), owner, level);
    }

    @Override
    protected Item getDefaultItem() {
        return BreachLine.FRAG.get();
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (level().isClientSide) return;
        // вибух не ламає блоки арени
        level().explode(this, getX(), getY(), getZ(), 3f, Level.ExplosionInteraction.NONE);
        discard();
    }
}
