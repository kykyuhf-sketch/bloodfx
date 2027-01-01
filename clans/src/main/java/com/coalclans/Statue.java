package com.coalclans;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import java.util.Optional;
import java.util.UUID;

public class Statue extends Mob {
    static final int RETREAT = 0, DEFEND = 1, ATTACK = 2, CASTLE = 3;
    /** відстань до воріт замку позаду статуї */
    static final double GATE = 4.5;

    private static final EntityDataAccessor<Integer> TEAM = SynchedEntityData.defineId(Statue.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> GOLD = SynchedEntityData.defineId(Statue.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ORDER = SynchedEntityData.defineId(Statue.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Optional<UUID>> OWNER = SynchedEntityData.defineId(Statue.class, EntityDataSerializers.OPTIONAL_UUID);

    private static final EntityDataAccessor<Integer> STYLE = SynchedEntityData.defineId(Statue.class, EntityDataSerializers.INT);
    static final String[] DESIGNS = {"Воїн", "Король", "Крилатий", "Два клинки"};
    static final int[] COLORS = {0x2C4F70, 0x7D1C16, 0x2E9E55, 0x8E44AD, 0xD99A1E, 0x16A3A3};

    UUID enemy;
    private int level = 1, wait = 80;
    private float bank;
    private int calm;

    public Statue(EntityType<? extends Statue> type, Level world) {
        super(type, world);
    }

    static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, 400)
            .add(Attributes.MOVEMENT_SPEED, 0)
            .add(Attributes.KNOCKBACK_RESISTANCE, 1);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(TEAM, 0);
        entityData.define(GOLD, 0);
        entityData.define(ORDER, DEFEND);
        entityData.define(OWNER, Optional.empty());
        entityData.define(STYLE, Kind.GIANT.ordinal() * 8);
    }

    void setup(int team, UUID owner, int battleLevel, float yaw) {
        entityData.set(TEAM, team);
        entityData.set(OWNER, Optional.of(owner));
        level = battleLevel;
        setGold(team == 0 ? 300 : 150 + battleLevel * 60);
        float hp = team == 0 ? 400 : 400 + (battleLevel - 1) * 30;
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(hp);
        setHealth(hp);
        setYRot(yaw);
        yBodyRot = yaw;
        yHeadRot = yaw;
        setPersistenceRequired();
    }

    /** вигляд * 64 + тип статуї * 8 + номер кольору */
    void style(int style) { entityData.set(STYLE, style); }
    Kind statueKind() { return Kind.of(entityData.get(STYLE) / 8 % 8); }
    int design() { return entityData.get(STYLE) / 64 % DESIGNS.length; }
    int color() { return COLORS[Math.floorMod(entityData.get(STYLE) % 8, COLORS.length)]; }
    int team() { return entityData.get(TEAM); }
    int gold() { return entityData.get(GOLD); }
    int order() { return entityData.get(ORDER); }
    UUID owner() { return entityData.get(OWNER).orElse(null); }
    void setGold(int gold) { entityData.set(GOLD, gold); }
    void addGold(int gold) { setGold(gold() + gold); }
    void setOrder(int order) { entityData.set(ORDER, order); }

    @Override
    protected void tickDeath() {
        deathTime++;
    }

    @Override
    public boolean isPickable() { return isAlive() && super.isPickable(); }

    @Override
    public boolean removeWhenFarAway(double distance) { return false; }

    @Override
    public boolean isPushable() { return false; }

    @Override
    public void push(double x, double y, double z) {}

    @Override
    protected void doPush(Entity entity) {}

    @Override
    public AABB getBoundingBoxForCulling() {
        return super.getBoundingBoxForCulling().inflate(10);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Team", team());
        tag.putInt("Gold", gold());
        tag.putInt("Order", order());
        tag.putInt("Battle", level);
        tag.putInt("Style", entityData.get(STYLE));
        if (owner() != null) tag.putUUID("Owner", owner());
        if (enemy != null) tag.putUUID("Enemy", enemy);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(TEAM, tag.getInt("Team"));
        entityData.set(GOLD, tag.getInt("Gold"));
        entityData.set(ORDER, tag.getInt("Order"));
        level = Math.max(1, tag.getInt("Battle"));
        if (tag.contains("Style")) style(tag.getInt("Style"));
        if (tag.hasUUID("Owner")) entityData.set(OWNER, Optional.of(tag.getUUID("Owner")));
        if (tag.hasUUID("Enemy")) enemy = tag.getUUID("Enemy");
    }

    @Override
    public void tick() {
        super.tick();
        yBodyRot = getYRot();
        yHeadRot = getYRot();
        if (!(level() instanceof ServerLevel server) || !isAlive()) return;
        if (team() == 1) think(server);
        else if (tickCount % 20 == 0 && owner() != null
                && server.getPlayerByUUID(owner()) instanceof ServerPlayer p && p.distanceToSqr(this) < 96 * 96) {
            int army = Battle.army(server, this);
            p.displayClientMessage(Component.literal("§6Золото " + gold() + "§r  |  Рівень " + level + "  |  Воїнів " + army
                + "/20  |  Статуя " + (int) getHealth() + "  |  §eG§r накази, крамниця біля мага"), true);
        }
    }

    /** ворожий командир: копить золото, наймає військо, вирішує, коли атакувати */
    private void think(ServerLevel server) {
        bank += (2 + level * 1.4f) / 20f;
        if (bank >= 1) {
            addGold((int) bank);
            bank -= (int) bank;
        }
        if (--wait > 0 || !(enemy != null && server.getEntity(enemy) instanceof Statue ours)) return;
        wait = 40;
        Kind[] pool = {Kind.MINER, Kind.SWORD, Kind.SWORD, Kind.BOW, Kind.SPEAR, Kind.MAGE, Kind.GIANT};
        Kind pick = pool[random.nextInt(2 + Math.min(5, level + 1))];
        if (pick == Kind.MINER && Battle.count(server, this, Kind.MINER) > 3) pick = Kind.SWORD;
        if (gold() >= pick.cost && Battle.army(server, this) < 18) {
            setGold(gold() - pick.cost);
            Battle.spawn(server, pick, this, ours);
        }
        int fighters = Battle.army(server, this) - Battle.count(server, this, Kind.MINER);
        // слабкий ворог ховається в замок, коли ми підійшли близько
        int theirs = Battle.army(server, ours) - Battle.count(server, ours, Kind.MINER);
        boolean close = !server.getEntitiesOfClass(Stickman.class, getBoundingBox().inflate(14),
            s -> s.isAlive() && s.team() == 0 && s.kind() != Kind.MINER).isEmpty();
        boolean weak = fighters <= 4 && theirs > fighters;
        if (order() == CASTLE) {
            calm = close ? 0 : calm + 1;
            if (weak && calm < 3) return;
        }
        if (weak && close) {
            calm = 0;
            castle(server, this);
            return;
        }
        setOrder(fighters > 2 + level % 3 ? ATTACK : DEFEND);
    }

    void castle(ServerLevel server, Statue foe) {
        if (order() == CASTLE) return;
        setOrder(CASTLE);
        Battle.guards(server, this, foe);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.getEntity() instanceof net.minecraft.world.entity.player.Player p && team() == 0 && p.getUUID().equals(owner())) return false;
        return super.hurt(source, amount);
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level() instanceof ServerLevel server) Battle.finish(server, this);
    }
}
