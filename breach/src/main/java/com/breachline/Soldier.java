package com.breachline;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class Soldier extends Monster implements RangedAttackMob {
    private static final EntityDataAccessor<Integer> TEAM =
            SynchedEntityData.defineId(Soldier.class, EntityDataSerializers.INT);

    /** Куди йти, коли немає ворога (точка бомби). */
    BlockPos goal;
    /** Лише на клієнті: тіло вже замінене на ragdoll. */
    boolean ragdolled;

    public Soldier(EntityType<? extends Soldier> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 20)
                .add(Attributes.MOVEMENT_SPEED, 0.28)
                .add(Attributes.FOLLOW_RANGE, 64);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(TEAM, 0);
    }

    int team() {
        return entityData.get(TEAM);
    }

    void equip(int team, ItemStack weapon) {
        entityData.set(TEAM, team);
        weapon.getOrCreateTag().putBoolean("dropped", true); // у руках бота модель без рук від першої особи
        setItemSlot(EquipmentSlot.MAINHAND, weapon);
        setDropChance(EquipmentSlot.MAINHAND, 0f);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new RangedAttackGoal(this, 1.0, 14, 24f));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.9));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 12f));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, LivingEntity.class, 10, true, false,
                e -> (e instanceof Soldier || e instanceof Player) && !Match.friends(this, e)));
    }

    @Override
    public void performRangedAttack(LivingEntity target, float power) {
        if (!(getMainHandItem().getItem() instanceof GunItem gun) || Match.friends(this, target)) return;
        Vec3 aim = target.getEyePosition().add(0, -0.4, 0).subtract(getEyePosition()).normalize();
        Shooting.shoot(this, aim, gun, Math.min(gun.damage, 6f) * 0.5f, 0.05);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide || isDeadOrDying() || getTarget() != null || tickCount % 20 != 0) return;
        if (goal != null) {
            getNavigation().moveTo(goal.getX() + 0.5, goal.getY(), goal.getZ() + 0.5, 1.0);
        } else if (Match.center() != null && tickCount % 40 == 0) {
            Vec3 c = Vec3.atBottomCenterOf(Match.center());
            getNavigation().moveTo(c.x + random.nextInt(17) - 8, c.y + 1, c.z + random.nextInt(17) - 8, 1.0);
        }
    }

    /** Зброя випадає з рук. */
    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level().isClientSide) return;
        ItemStack weapon = getMainHandItem();
        if (!weapon.isEmpty()) {
            spawnAtLocation(weapon.copy(), 1f);
            setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        }
        Splats.pool((ServerLevel) level(), this);
        Match.killed(this, source.getEntity());
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        Entity by = source.getEntity();
        if (by instanceof LivingEntity living && living != this && Match.friends(this, living)) return false;
        return super.hurt(source, amount);
    }

    /** Тіла лежать 15 секунд. */
    @Override
    protected void tickDeath() {
        deathTime++;
        if (deathTime >= 300 && !level().isClientSide && !isRemoved()) remove(Entity.RemovalReason.KILLED);
    }

    @Override
    protected boolean shouldDespawnInPeaceful() {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("team", team());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(TEAM, tag.getInt("team"));
    }
}
