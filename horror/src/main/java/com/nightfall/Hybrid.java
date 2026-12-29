package com.nightfall;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;

/** All three in one: grabs like the Stalker, calls crawlers, brings the Mourner's darkness. */
public class Hybrid extends Stalker {
    private int phase;

    public Hybrid(EntityType<? extends Hybrid> type, Level level) {
        super(type, level);
    }

    static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes()
            .add(Attributes.MAX_HEALTH, 250).add(Attributes.ATTACK_DAMAGE, 10)
            .add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.FOLLOW_RANGE, 64)
            .add(Attributes.KNOCKBACK_RESISTANCE, 0.8);
    }

    @Override
    protected boolean watched() {
        return false;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide || getTarget() == null) return;
        float health = getHealth() / getMaxHealth();
        if (phase == 0 && health < 0.66f) {
            phase = 1;
            playSound(Nightfall.ROAR.get(), 2f, 1.2f);
            for (int side = -2; side <= 2; side += 4) {
                Crawler crawler = Nightfall.CRAWLER.get().create(level());
                if (crawler == null) continue;
                crawler.moveTo(getX() + side, getY(), getZ(), getYRot(), 0);
                crawler.getPersistentData().merge(getPersistentData().copy());
                level().addFreshEntity(crawler);
                crawler.setTarget(getTarget());
            }
        } else if (phase == 1 && health < 0.33f) {
            phase = 2;
            playSound(Nightfall.ROAR.get(), 2f, 0.8f);
            addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 12000, 0));
        }
        if (phase == 2 && tickCount % 60 == 0 && distanceToSqr(getTarget()) < 144)
            getTarget().addEffect(new MobEffectInstance(MobEffects.DARKNESS, 80, 0), this);
    }
}
