package com.coalclans;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.block.Blocks;
import org.joml.Vector3f;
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

import java.util.List;
import java.util.UUID;

public class Stickman extends PathfinderMob {
    static final int MAX_CORPSES = 100;
    static final int ATTACK_TICKS = 9;
    static final int CUT = 0, ARROW = 1, SMASH = 2, BURN = 3;

    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(Stickman.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> TEAM = SynchedEntityData.defineId(Stickman.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ARROWS = SynchedEntityData.defineId(Stickman.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> BAG = SynchedEntityData.defineId(Stickman.class, EntityDataSerializers.INT);
    /** пакунок: поза (4 біти), причина (2), голова відрубана (1), насіння (решта) */
    private static final EntityDataAccessor<Integer> DEATH = SynchedEntityData.defineId(Stickman.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> CORPSE_YAW = SynchedEntityData.defineId(Stickman.class, EntityDataSerializers.FLOAT);

    /** сховані в замку та шість лучників на стіні */
    private static final EntityDataAccessor<Boolean> HIDDEN = SynchedEntityData.defineId(Stickman.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> GUARD = SynchedEntityData.defineId(Stickman.class, EntityDataSerializers.BOOLEAN);

    UUID home, enemyHome, owner;
    int attackStart = -100;
    private int cooldown, swing, dig, summon;
    private LivingEntity victim;
    /** руна чаклуна: перезарядка, тіки до вибуху, місце */
    private int spell = 40, charge;
    private Vec3 spot, blast;
    private static final int FUSE = 20;
    private static final double BLAST = 3.0;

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
        entityData.define(HIDDEN, false);
        entityData.define(GUARD, false);
    }

    void setup(Kind kind, int team, Statue own, Statue foe) {
        entityData.set(KIND, kind.ordinal());
        entityData.set(TEAM, team);
        home = own == null ? null : own.getUUID();
        owner = own == null ? null : own.owner();
        enemyHome = foe == null ? null : foe.getUUID();
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(kind.hp);
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(kind.speed);
        getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(kind == Kind.GIANT ? 0.8 : 0);
        setHealth(kind.hp);
        setPersistenceRequired();
    }

    boolean hidden() { return entityData.get(HIDDEN); }
    boolean guard() { return entityData.get(GUARD); }
    void makeGuard() {
        entityData.set(GUARD, true);
        setNoGravity(true);
    }
    private boolean safe() { return hidden() || guard(); }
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
    public boolean isPickable() { return isAlive() && !safe() && super.isPickable(); }

    @Override
    public boolean isPushable() { return isAlive() && !safe() && super.isPushable(); }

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
        if (owner != null) tag.putUUID("Owner", owner);
        tag.putBoolean("Hidden", hidden());
        tag.putBoolean("Guard", guard());
        tag.putInt("Death", entityData.get(DEATH));
        tag.putFloat("CorpseYaw", corpseYaw());
        if (enemyHome != null) tag.putUUID("Foe", enemyHome);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(KIND, tag.getInt("Kind"));
        entityData.set(TEAM, tag.getInt("Team"));
        entityData.set(BAG, tag.getInt("Bag"));
        home = tag.hasUUID("Home") ? tag.getUUID("Home") : null;
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        entityData.set(HIDDEN, tag.getBoolean("Hidden"));
        if (tag.getBoolean("Guard")) makeGuard();
        entityData.set(DEATH, tag.getInt("Death"));
        entityData.set(CORPSE_YAW, tag.getFloat("CorpseYaw"));
        enemyHome = tag.hasUUID("Foe") ? tag.getUUID("Foe") : null;
    }

    // ---------- поведінка ----------

    private Statue statue(UUID id) {
        if (id == null || !(level() instanceof ServerLevel server)) return null;
        return server.getEntity(id) instanceof Statue s && s.isAlive() ? s : null;
    }

    static boolean hostile(int team, Entity e) {
        if (e instanceof Stickman s) return s.team() != team && !s.safe();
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
            if (k == Kind.MAGE && spell <= 0) {
                spot = e.position();
                charge = FUSE;
                spell = 160;
                cooldown = FUSE + 20;
                level().broadcastEntityEvent(this, (byte) 70);
                playSound(SoundEvents.EVOKER_PREPARE_ATTACK, 1.2f, 1f);
                return;
            }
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
        if (guard()) {
            watch(own);
            return;
        }
        if (own == null) return;
        if (spell > 0) spell--;
        if (charge > 0) {
            if (own.order() == Statue.CASTLE || own.order() == Statue.RETREAT) {
                charge = 0;
            } else {
                getNavigation().stop();
                rune();
                if (--charge == 0) explode();
                return;
            }
        }
        Statue foeStatue = statue(enemyHome);
        Kind k = kind();
        int order = own.order();
        Vec3 ahead = Vec3.directionFromRotation(0, own.getYRot());
        Vec3 side = new Vec3(-ahead.z, 0, ahead.x);
        double lane = (Math.floorMod(getUUID().hashCode(), 9) - 4) * 0.8;

        if (order == Statue.CASTLE) {
            if (!hidden() && walk(own.position().add(ahead.scale(-Statue.GATE)), 1.8)) entityData.set(HIDDEN, true);
            return;
        }
        if (hidden()) entityData.set(HIDDEN, false);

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

    /** лучник на стіні замку: стріляє, поки військо сховане */
    private void watch(Statue own) {
        if (own == null || own.order() != Statue.CASTLE) {
            discard();
            return;
        }
        LivingEntity foe = null;
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(32, 12, 32),
                e -> e.isAlive() && !(e instanceof Statue) && hostile(team(), e))) {
            if (foe == null || distanceToSqr(e) < distanceToSqr(foe)) foe = e;
        }
        if (foe == null) return;
        face(foe);
        if (cooldown <= 0) {
            cooldown = 30 + random.nextInt(12);
            swing = ATTACK_TICKS;
            victim = foe;
            level().broadcastEntityEvent(this, (byte) 70);
        }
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

    /** круг на землі: зовнішнє кільце та внутрішнє, що стискається до вибуху */
    private void rune() {
        if (!(level() instanceof ServerLevel server) || charge % 2 != 0) return;
        var glow = new DustParticleOptions(new Vector3f(0.65f, 0.15f, 1f), 1.4f);
        var hot = new DustParticleOptions(new Vector3f(1f, 0.2f, 0.15f), 1.2f);
        double inner = BLAST * charge / FUSE;
        for (int i = 0; i < 48; i++) {
            double a = i * Math.PI / 24, cos = Math.cos(a), sin = Math.sin(a);
            server.sendParticles(glow, spot.x + cos * BLAST, spot.y + 0.1, spot.z + sin * BLAST, 1, 0, 0, 0, 0);
            if (i % 2 == 0) server.sendParticles(hot, spot.x + cos * inner, spot.y + 0.15, spot.z + sin * inner, 1, 0, 0, 0, 0);
        }
        // п'ятикутна зірка всередині
        for (int i = 0; i < 5; i++) {
            double a = i * Math.PI * 4 / 5, b = (i + 1) * Math.PI * 4 / 5;
            for (int n = 0; n < 10; n++) {
                double t = n / 10.0;
                server.sendParticles(glow, spot.x + BLAST * (Math.cos(a) * (1 - t) + Math.cos(b) * t), spot.y + 0.1,
                    spot.z + BLAST * (Math.sin(a) * (1 - t) + Math.sin(b) * t), 1, 0, 0, 0, 0);
            }
        }
    }

    /** вибух у крузі: вбиває, розкидає тіла й бризкає кров'ю */
    private void explode() {
        if (!(level() instanceof ServerLevel server)) return;
        server.sendParticles(ParticleTypes.EXPLOSION_EMITTER, spot.x, spot.y + 0.5, spot.z, 1, 0, 0, 0, 0);
        server.sendParticles(ParticleTypes.FLAME, spot.x, spot.y + 0.3, spot.z, 80, 0.4, 0.2, 0.4, 0.25);
        server.playSound(null, spot.x, spot.y, spot.z, SoundEvents.GENERIC_EXPLODE, getSoundSource(), 1.5f, 1f);
        var gore = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.REDSTONE_BLOCK.defaultBlockState());
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, new AABB(spot, spot).inflate(BLAST, 3, BLAST),
                e -> e.isAlive() && hostile(team(), e))) {
            double dx = e.getX() - spot.x, dz = e.getZ() - spot.z, far = Math.sqrt(dx * dx + dz * dz);
            if (far > BLAST + e.getBbWidth() / 2) continue;
            server.sendParticles(gore, e.getX(), e.getY() + e.getBbHeight() / 2, e.getZ(), 60, 0.3, 0.5, 0.3, 0.2);
            if (e instanceof Stickman s) s.blast = spot;
            hit(e, damageSources().indirectMagic(this, this), 40);
            if (e instanceof Stickman s) s.blast = null;
            if (!(e instanceof Statue) && e.isAlive()) {
                double away = far < 0.1 ? 0 : 0.9 / far;
                e.setDeltaMovement(dx * away, 0.65, dz * away);
                e.hurtMarked = true;
            }
        }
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
            double far = Math.sqrt(dx * dx + dz * dz);
            float speed = guard() ? 2.2f : 1.7f;
            arrow.shoot(dx, dy + (guard() ? far * far * 0.0055 : far * 0.14), dz, speed, 2f);
            arrow.setBaseDamage(k.damage / speed);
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
        if (safe() && !source.is(net.minecraft.world.damagesource.DamageTypes.FELL_OUT_OF_WORLD)) return false;
        boolean done = super.hurt(source, amount);
        if (done && !level().isClientSide) {
            if (source.getDirectEntity() instanceof AbstractArrow) entityData.set(ARROWS, Math.min(8, arrows() + 1));
        }
        return done;
    }

    @Override
    public void die(DamageSource source) {
        if (!level().isClientSide) {
            Entity killer = source.getEntity();
            Kind by = killer instanceof Stickman s ? s.kind() : null;
            int cause = source.getDirectEntity() instanceof AbstractArrow ? ARROW
                : blast != null ? SMASH : by == Kind.MAGE ? BURN : by == Kind.GIANT ? SMASH : CUT;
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
            // від вибуху тіло летить геть від центру круга
            if (blast != null) yaw = (float) (Mth.atan2(blast.z - getZ(), blast.x - getX()) * Mth.RAD_TO_DEG) - 90;
            entityData.set(CORPSE_YAW, yaw);
            entityData.set(DEATH, pose | (cause << 4) | ((off ? 1 : 0) << 6) | (random.nextInt(1 << 20) << 7));
        }
        super.die(source);
        if (owner != null && level() instanceof ServerLevel server) Battle.trim(server, owner);
    }

    @Override
    protected void tickDeath() {
        deathTime++;
        // тіло лежить, доки битву не приберуть; на сервері воно теж падає
        if (!level().isClientSide && isNoGravity() && !guard()) setNoGravity(false);
    }
}
