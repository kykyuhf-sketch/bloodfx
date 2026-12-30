package com.coalclans;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.List;
import java.util.UUID;

public class Stickman extends PathfinderMob {
    static final int CORPSE_TICKS = 260;
    static final int ATTACK_TICKS = 9;
    static final int CUT = 0, ARROW = 1, SMASH = 2, BURN = 3;

    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(Stickman.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> TEAM = SynchedEntityData.defineId(Stickman.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ARROWS = SynchedEntityData.defineId(Stickman.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> BAG = SynchedEntityData.defineId(Stickman.class, EntityDataSerializers.INT);
    /** пакунок: поза (4 біти), причина (2), голова відрубана (1), насіння (решта) */
    private static final EntityDataAccessor<Integer> DEATH = SynchedEntityData.defineId(Stickman.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> CORPSE_YAW = SynchedEntityData.defineId(Stickman.class, EntityDataSerializers.FLOAT);

    UUID home, enemyHome;
    int attackStart = -100;
    private int cooldown, swing, dig, summon;
    private LivingEntity victim;

    public Stickman(EntityType<? extends Stickman> type, Level level) {
        super(type, level);
    }

    static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, 20)
            .add(Attributes.MOVEMENT_SPEED, 0.3)
            .add(Attributes.FOLLOW_RANGE, 80);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(KIND, 0);
        entityData.define(TEAM, 0);
        entityData.define(ARROWS, 0);
        entityData.define(BAG, 0);
        entityData.define(DEATH, 0);
        entityData.define(CORPSE_YAW, 0f);
    }

    void setup(Kind kind, int team, Statue own, Statue foe) {
        entityData.set(KIND, kind.ordinal());
        entityData.set(TEAM, team);
        home = own == null ? null : own.getUUID();
        enemyHome = foe == null ? null : foe.getUUID();
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(kind.hp);
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(kind.speed);
        getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(kind == Kind.GIANT ? 0.8 : 0);
        setHealth(kind.hp);
        setPersistenceRequired();
    }

    Kind kind() { return Kind.of(entityData.get(KIND)); }
    int team() { return entityData.get(TEAM); }
    int arrows() { return entityData.get(ARROWS); }
    int bag() { return entityData.get(BAG); }
    float corpseYaw() { return entityData.get(CORPSE_YAW); }
    int deathPose() { return entityData.get(DEATH) & 15; }
    int deathCause() { return (entityData.get(DEATH) >> 4) & 3; }
    boolean headOff() { return ((entityData.get(DEATH) >> 6) & 1) == 1; }
    int seed() { return entityData.get(DEATH) >>> 7; }

    @Override
    public boolean removeWhenFarAway(double distance) { return false; }

    @Override
    public boolean isPickable() { return isAlive() && super.isPickable(); }

    @Override
    public boolean isPushable() { return isAlive() && super.isPushable(); }

    @Override
    public AABB getBoundingBoxForCulling() {
        return super.getBoundingBoxForCulling().inflate(isAlive() ? 1 : 10);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Kind", entityData.get(KIND));
        tag.putInt("Team", team());
        tag.putInt("Bag", bag());
        if (home != null) tag.putUUID("Home", home);
        if (enemyHome != null) tag.putUUID("Foe", enemyHome);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(KIND, tag.getInt("Kind"));
        entityData.set(TEAM, tag.getInt("Team"));
        entityData.set(BAG, tag.getInt("Bag"));
        home = tag.hasUUID("Home") ? tag.getUUID("Home") : null;
        enemyHome = tag.hasUUID("Foe") ? tag.getUUID("Foe") : null;
    }

    // ---------- поведінка ----------

    private Statue statue(UUID id) {
        if (id == null || !(level() instanceof ServerLevel server)) return null;
        return server.getEntity(id) instanceof Statue s && s.isAlive() ? s : null;
    }

    static boolean hostile(int team, Entity e) {
        if (e instanceof Stickman s) return s.team() != team;
        if (e instanceof Statue s) return s.team() != team;
        return team == 1 && e instanceof Player p && !p.isCreative() && !p.isSpectator();
    }

    private LivingEntity nearestFoe(double radius) {
        List<LivingEntity> list = level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(radius, 8, radius),
            e -> e.isAlive() && !(e instanceof Statue) && hostile(team(), e));
        LivingEntity best = null;
        for (LivingEntity e : list) if (best == null || distanceToSqr(e) < distanceToSqr(best)) best = e;
        return best;
    }

    private double gap(Entity e) {
        double dx = e.getX() - getX(), dz = e.getZ() - getZ();
        return Math.sqrt(dx * dx + dz * dz) - e.getBbWidth() / 2 - getBbWidth() / 2;
    }

    private boolean walk(Vec3 to, double close) {
        double dx = to.x - getX(), dz = to.z - getZ();
        if (dx * dx + dz * dz < close * close) {
            getNavigation().stop();
            return true;
        }
        if (tickCount % 10 == 0 || getNavigation().isDone()) getNavigation().moveTo(to.x, to.y, to.z, 1.0);
        return false;
    }

    private void face(Entity e) {
        float yaw = (float) (Mth.atan2(e.getZ() - getZ(), e.getX() - getX()) * Mth.RAD_TO_DEG) - 90;
        setYRot(yaw);
        yBodyRot = yaw;
        yHeadRot = yaw;
        getLookControl().setLookAt(e, 30, 30);
    }

    private void fight(LivingEntity e) {
        Kind k = kind();
        double reach = k.range;
        if (gap(e) <= reach && (reach < 5 || hasLineOfSight(e))) {
            getNavigation().stop();
            face(e);
            if (cooldown <= 0) {
                cooldown = k.cooldown;
                swing = ATTACK_TICKS;
                victim = e;
                level().broadcastEntityEvent(this, (byte) 70);
            }
        } else if (tickCount % 10 == 0 || getNavigation().isDone()) {
            getNavigation().moveTo(e, 1.0);
        }
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == 70) attackStart = tickCount;
        else super.handleEntityEvent(id);
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (cooldown > 0) cooldown--;
        if (swing > 0 && --swing == ATTACK_TICKS / 2) strike();

        Statue own = statue(home);
        if (own == null) return;
        Statue foeStatue = statue(enemyHome);
        Kind k = kind();
        int order = own.order();
        Vec3 ahead = Vec3.directionFromRotation(0, own.getYRot());
        Vec3 side = new Vec3(-ahead.z, 0, ahead.x);
        double lane = (Math.floorMod(getUUID().hashCode(), 9) - 4) * 0.8;

        if (k == Kind.MINER) {
            mine(own, ahead, side, order);
            return;
        }
        if (k == Kind.MAGE && summon-- <= 0) summon(own, foeStatue);

        if (order == Statue.RETREAT) {
            walk(own.position().add(ahead.scale(-3)).add(side.scale(lane)), 1.2);
            return;
        }
        LivingEntity foe = nearestFoe(order == Statue.ATTACK ? 20 : Math.max(9, k.range));
        if (order == Statue.DEFEND) {
            double row = k == Kind.GIANT ? 13 : k == Kind.SPEAR || k == Kind.SWORD || k == Kind.MINION ? 11 : 7;
            Vec3 slot = own.position().add(ahead.scale(row)).add(side.scale(lane));
            if (foe != null && (gap(foe) <= k.range || foe.position().distanceTo(slot) < 9)) fight(foe);
            else walk(slot, 1.2);
            return;
        }
        if (foe != null) fight(foe);
        else if (foeStatue != null) fight(foeStatue);
    }

    private void mine(Statue own, Vec3 ahead, Vec3 side, int order) {
        LivingEntity near = nearestFoe(2.2);
        if (order == Statue.RETREAT) {
            walk(own.position().add(ahead.scale(-3)), 1.5);
        } else if (near != null) {
            fight(near);
        } else if (bag() >= 3) {
            if (walk(own.position().add(ahead.scale(1.4)), 1.6)) {
                own.addGold(own.team() == 0 ? 45 : 30);
                entityData.set(BAG, 0);
            }
        } else {
            double s = (getId() & 1) == 0 ? 1.25 : -1.25;
            Vec3 rock = own.position().add(ahead.scale(4)).add(side.scale(s));
            if (walk(rock.add(ahead.scale(-0.9)), 1.3)) {
                float yaw = (float) (Mth.atan2(rock.z - getZ(), rock.x - getX()) * Mth.RAD_TO_DEG) - 90;
                setYRot(yaw);
                yBodyRot = yaw;
                if (cooldown <= 0) {
                    cooldown = kind().cooldown;
                    level().broadcastEntityEvent(this, (byte) 70);
                    playSound(SoundEvents.STONE_HIT, 0.6f, 1.2f);
                }
                if (++dig >= 30) {
                    dig = 0;
                    entityData.set(BAG, bag() + 1);
                }
            }
        }
    }

    private void summon(Statue own, Statue foeStatue) {
        summon = 100;
        if (nearestFoe(20) == null || !(level() instanceof ServerLevel server)) return;
        int mine = level().getEntitiesOfClass(Stickman.class, getBoundingBox().inflate(20),
            s -> s.isAlive() && s.team() == team() && s.kind() == Kind.MINION).size();
        if (mine >= 3) return;
        Stickman m = CoalClans.STICKMAN.get().create(server);
        if (m == null) return;
        m.setup(Kind.MINION, team(), own, foeStatue);
        m.moveTo(getX() + random.nextDouble() - 0.5, getY(), getZ() + random.nextDouble() - 0.5, getYRot(), 0);
        server.addFreshEntity(m);
        server.sendParticles(ParticleTypes.WITCH, m.getX(), m.getY() + 1, m.getZ(), 20, 0.3, 0.6, 0.3, 0);
    }

    private void hit(LivingEntity e, DamageSource source, float amount) {
        e.invulnerableTime = 0;
        e.hurt(source, amount);
    }

    private void strike() {
        LivingEntity e = victim;
        if (e == null || !e.isAlive() || !(level() instanceof ServerLevel server)) return;
        Kind k = kind();
        if (k == Kind.BOW) {
            Arrow arrow = new Arrow(level(), this);
            double dx = e.getX() - getX(), dz = e.getZ() - getZ();
            double dy = e.getY(0.5) - arrow.getY();
            arrow.shoot(dx, dy + Math.sqrt(dx * dx + dz * dz) * 0.14, dz, 1.7f, 2f);
            arrow.setBaseDamage(k.damage / 1.7);
            arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
            level().addFreshEntity(arrow);
            playSound(SoundEvents.ARROW_SHOOT, 0.7f, 1.1f);
        } else if (k == Kind.MAGE) {
            server.sendParticles(ParticleTypes.FLAME, e.getX(), e.getY() + 0.3, e.getZ(), 45, 0.8, 0.6, 0.8, 0.03);
            server.sendParticles(ParticleTypes.LARGE_SMOKE, e.getX(), e.getY() + 0.5, e.getZ(), 10, 0.6, 0.5, 0.6, 0.01);
            playSound(SoundEvents.FIRECHARGE_USE, 0.8f, 0.9f);
            splash(e.position(), 2.5, damageSources().indirectMagic(this, this), k.damage);
            if (e instanceof Statue) hit(e, damageSources().indirectMagic(this, this), k.damage);
        } else if (gap(e) <= k.range + 1) {
            if (k == Kind.GIANT) {
                splash(e.position(), 2.0, damageSources().mobAttack(this), k.damage);
                if (e instanceof Statue) hit(e, damageSources().mobAttack(this), k.damage);
                server.sendParticles(ParticleTypes.CLOUD, e.getX(), e.getY() + 0.1, e.getZ(), 14, 0.8, 0.1, 0.8, 0.02);
                playSound(SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, 0.6f, 0.7f);
            } else {
                hit(e, damageSources().mobAttack(this), k.damage);
                playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 0.5f, 1.2f);
            }
        }
    }

    private void splash(Vec3 at, double radius, DamageSource source, float amount) {
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(radius, 2, radius),
                e -> e.isAlive() && !(e instanceof Statue) && hostile(team(), e))) {
            hit(e, source, amount);
        }
    }

    // ---------- рани та смерть ----------

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean done = super.hurt(source, amount);
        if (done && !level().isClientSide) {
            if (source.getDirectEntity() instanceof AbstractArrow) entityData.set(ARROWS, Math.min(8, arrows() + 1));
            if (level() instanceof ServerLevel server) {
                server.sendParticles(new DustParticleOptions(new Vector3f(0.4f, 0.01f, 0.01f), 1.1f),
                    getX(), getY(0.6), getZ(), 14, 0.18, 0.25, 0.18, 0);
            }
        }
        return done;
    }

    @Override
    public void die(DamageSource source) {
        if (!level().isClientSide) {
            Entity killer = source.getEntity();
            Kind by = killer instanceof Stickman s ? s.kind() : null;
            int cause = source.getDirectEntity() instanceof AbstractArrow ? ARROW
                : by == Kind.MAGE ? BURN : by == Kind.GIANT ? SMASH : CUT;
            int[] cuts = {Poses.BELLY, Poses.SIT, Poses.KNEES, Poses.BACK, Poses.FRONT, Poses.CLUTCH, Poses.CURL, Poses.CRAWL};
            int pose = switch (cause) {
                case ARROW -> Poses.BACK;
                case SMASH -> random.nextBoolean() ? Poses.BACK : Poses.STAR;
                case BURN -> Poses.KNEES;
                default -> cuts[random.nextInt(cuts.length)];
            };
            boolean off = cause == CUT && kind() != Kind.GIANT && random.nextFloat() < 0.3f;
            if (off) pose = Poses.KNEES;
            float yaw = killer == null ? getYRot()
                : (float) (Mth.atan2(killer.getZ() - getZ(), killer.getX() - getX()) * Mth.RAD_TO_DEG) - 90;
            entityData.set(CORPSE_YAW, yaw);
            entityData.set(DEATH, pose | (cause << 4) | ((off ? 1 : 0) << 6) | (random.nextInt(1 << 20) << 7));
        }
        super.die(source);
    }

    @Override
    protected void tickDeath() {
        deathTime++;
        if (level().isClientSide) bleed();
        else if (deathTime >= CORPSE_TICKS && !isRemoved()) remove(Entity.RemovalReason.KILLED);
    }

    /** кров, що б'є з шиї, коли голову відрубано */
    private void bleed() {
        if (!headOff() || deathTime > 28 || (deathTime & 3) == 3) return;
        float[] v = Poses.sample(deathPose(), deathTime / 20f);
        double unit = kind().scale / 32.0;
        Vec3 ahead = Vec3.directionFromRotation(0, corpseYaw());
        double x = getX() + ahead.x * v[2] * unit, y = getY() + v[3] * unit, z = getZ() + ahead.z * v[2] * unit;
        for (int i = 0; i < 5; i++) {
            level().addParticle(new DustParticleOptions(new Vector3f(0.45f, 0f, 0f), 1.3f),
                x + (random.nextDouble() - 0.5) * 0.2, y + random.nextDouble() * 0.35, z + (random.nextDouble() - 0.5) * 0.2, 0, 0, 0);
        }
    }
}
