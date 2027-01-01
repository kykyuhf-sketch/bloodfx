package com.coalclans;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

final class Battle {
    static final int START = 0, STOP = 1, HIRE = 2, ORDER = 3, FOOD = 4;
    static final int FOOD_COST = 20;
    private static final double LENGTH = 40;

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("clans")
            .then(Commands.literal("start").executes(c -> { action(c.getSource().getPlayerOrException(), START, Kind.GIANT.ordinal() * 8); return 1; }))
            .then(Commands.literal("stop").executes(c -> { action(c.getSource().getPlayerOrException(), STOP, 0); return 1; }))
            .then(Commands.literal("hire").then(Commands.argument("kind", StringArgumentType.word()).executes(c -> {
                String name = StringArgumentType.getString(c, "kind").toUpperCase(Locale.ROOT);
                for (Kind k : Kind.values()) {
                    if (k.name().equals(name)) action(c.getSource().getPlayerOrException(), HIRE, k.ordinal());
                }
                return 1;
            })))
            .then(Commands.literal("castle").executes(c -> { action(c.getSource().getPlayerOrException(), ORDER, Statue.CASTLE); return 1; }))
            .then(Commands.literal("retreat").executes(c -> { action(c.getSource().getPlayerOrException(), ORDER, Statue.RETREAT); return 1; }))
            .then(Commands.literal("defend").executes(c -> { action(c.getSource().getPlayerOrException(), ORDER, Statue.DEFEND); return 1; }))
            .then(Commands.literal("attack").executes(c -> { action(c.getSource().getPlayerOrException(), ORDER, Statue.ATTACK); return 1; })));
    }

    /** по гравцю бійці б'ють у 6 разів слабше */
    @SubscribeEvent
    public static void softer(LivingHurtEvent event) {
        if (event.getEntity() instanceof Player && event.getSource().getEntity() instanceof Stickman) {
            event.setAmount(event.getAmount() / 6f);
        }
    }

    /** шість лучників на стіні, по три з кожного боку від статуї */
    static void guards(ServerLevel level, Statue own, Statue foe) {
        Vec3 ahead = Vec3.directionFromRotation(0, own.getYRot());
        for (double side : new double[] {-3.4, -2.6, -1.8, 1.8, 2.6, 3.4}) {
            Stickman s = CoalClans.STICKMAN.get().create(level);
            if (s == null) return;
            s.setup(Kind.BOW, own.team(), own, foe);
            s.makeGuard();
            double x = own.getX() - ahead.x * Statue.GATE - ahead.z * side;
            double z = own.getZ() - ahead.z * Statue.GATE + ahead.x * side;
            s.moveTo(x, own.getY() + 3.15, z, own.getYRot(), 0);
            level.addFreshEntity(s);
        }
    }

    /** свої не б'ють своїх */
    @SubscribeEvent
    public static void friendlyFire(LivingAttackEvent event) {
        if (event.getSource().getEntity() instanceof Player
                && (event.getEntity() instanceof Stickman own && own.team() == 0)) {
            event.setCanceled(true);
            return;
        }
        if (!(event.getSource().getEntity() instanceof Stickman by)) return;
        boolean ally = event.getEntity() instanceof Stickman s && s.team() == by.team()
            || event.getEntity() instanceof Statue t && t.team() == by.team()
            || event.getEntity() instanceof Player && by.team() == 0;
        if (ally) event.setCanceled(true);
    }

    private static final String GEAR = "coalclans";

    private static boolean isGear(ItemStack stack) {
        return stack.getTag() != null && stack.getTag().getBoolean(GEAR);
    }

    private static void arm(ServerPlayer player) {
        disarm(player);
        ItemStack[] kit = {new ItemStack(Items.IRON_SWORD), new ItemStack(Items.BOW), new ItemStack(Items.ARROW, 64),
            new ItemStack(Items.SHIELD), new ItemStack(Items.COOKED_BEEF, 16)};
        for (ItemStack stack : kit) {
            stack.getOrCreateTag().putBoolean(GEAR, true);
            player.getInventory().add(stack);
        }
    }

    private static void disarm(ServerPlayer player) {
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            if (isGear(inventory.getItem(i))) inventory.setItem(i, ItemStack.EMPTY);
        }
    }

    /** бойове спорядження не випадає після смерті */
    @SubscribeEvent
    public static void drops(LivingDropsEvent event) {
        if (event.getEntity() instanceof Player) event.getDrops().removeIf(item -> isGear(item.getItem()));
    }

    private static Merchant merchant(ServerLevel level, ServerPlayer player) {
        for (var e : level.getAllEntities()) {
            if (e instanceof Merchant m && player.getUUID().equals(m.owner)) return m;
        }
        return null;
    }

    private static void removeMerchants(ServerLevel level, ServerPlayer player) {
        List<Merchant> found = new ArrayList<>();
        for (var e : level.getAllEntities()) {
            if (e instanceof Merchant m && player.getUUID().equals(m.owner)) found.add(m);
        }
        found.forEach(Merchant::discard);
    }

    private static List<Statue> statues(ServerLevel level, ServerPlayer player) {
        List<Statue> out = new ArrayList<>();
        for (var e : level.getAllEntities()) {
            if (e instanceof Statue s && s.isAlive() && player.getUUID().equals(s.owner())) out.add(s);
        }
        return out;
    }

    /** прибрати уламки статуй від минулих битв */
    private static void rubble(ServerLevel level, ServerPlayer player) {
        Net.reset(player);
        List<Statue> found = new ArrayList<>();
        for (var e : level.getAllEntities()) {
            if (e instanceof Statue s && !s.isAlive() && player.getUUID().equals(s.owner())) found.add(s);
        }
        found.forEach(Statue::discard);
    }

    private static List<Stickman> units(ServerLevel level, Statue own) {
        List<Stickman> out = new ArrayList<>();
        for (var e : level.getAllEntities()) {
            if (e instanceof Stickman s && s.isAlive() && !s.guard() && own.getUUID().equals(s.home)) out.add(s);
        }
        return out;
    }

    private static void sweep(ServerLevel level, ServerPlayer player, boolean dead) {
        List<Stickman> found = new ArrayList<>();
        for (var e : level.getAllEntities()) {
            if (e instanceof Stickman s && player.getUUID().equals(s.owner) && (dead || s.isAlive())) found.add(s);
        }
        found.forEach(Stickman::discard);
    }

    /** щоб світ не гальмував, лишаємо не більше 100 найсвіжіших тіл */
    static void trim(ServerLevel level, UUID owner) {
        List<Stickman> bodies = new ArrayList<>();
        for (var e : level.getAllEntities()) {
            if (e instanceof Stickman s && !s.isAlive() && owner.equals(s.owner)) bodies.add(s);
        }
        bodies.sort(Comparator.comparingInt((Stickman s) -> s.deathTime).reversed());
        for (int i = 0; i < bodies.size() - Stickman.MAX_CORPSES; i++) bodies.get(i).discard();
    }

    static int army(ServerLevel level, Statue own) {
        int n = 0;
        for (Stickman s : units(level, own)) if (s.kind() != Kind.MINION) n++;
        return n;
    }

    static int count(ServerLevel level, Statue own, Kind kind) {
        int n = 0;
        for (Stickman s : units(level, own)) if (s.kind() == kind) n++;
        return n;
    }

    static void spawn(ServerLevel level, Kind kind, Statue own, Statue foe) {
        Stickman s = CoalClans.STICKMAN.get().create(level);
        if (s == null) return;
        s.setup(kind, own.team(), own, foe);
        Vec3 ahead = Vec3.directionFromRotation(0, own.getYRot());
        double side = (level.random.nextDouble() - 0.5) * 4;
        double x = own.getX() + ahead.x * 2 - ahead.z * side, z = own.getZ() + ahead.z * 2 + ahead.x * side;
        s.moveTo(x, ground(level, x, z), z, own.getYRot(), 0);
        level.addFreshEntity(s);
    }

    private static double ground(ServerLevel level, double x, double z) {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z));
    }

    private static Statue raise(ServerLevel level, ServerPlayer player, int team, double x, double z, float yaw, int battle) {
        Statue s = CoalClans.STATUE.get().create(level);
        if (s == null) return null;
        s.setup(team, player.getUUID(), battle, yaw);
        s.moveTo(x, ground(level, x, z), z, yaw, 0);
        level.addFreshEntity(s);
        return s;
    }

    private static int battleLevel(ServerPlayer player) {
        return Math.max(1, player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getInt("coalclansLevel"));
    }

    private static void say(ServerPlayer player, String text) {
        player.sendSystemMessage(Component.literal(text));
    }

    static void action(ServerPlayer player, int action, int value) {
        ServerLevel level = player.serverLevel();
        List<Statue> mine = statues(level, player);
        if (action == START) {
            clear(level, mine);
            sweep(level, player, true);
            rubble(level, player);
            removeMerchants(level, player);
            float yaw = Math.round(player.getYRot() / 90f) * 90f;
            Vec3 ahead = Vec3.directionFromRotation(0, yaw);
            double x = player.getX() + ahead.x * 3, z = player.getZ() + ahead.z * 3;
            int battle = battleLevel(player);
            Statue ours = raise(level, player, 0, x, z, yaw, battle);
            Statue theirs = raise(level, player, 1, x + ahead.x * LENGTH, z + ahead.z * LENGTH, yaw + 180, battle);
            if (ours == null || theirs == null) return;
            ours.style(value);
            int color = (value % 8 + 1 + level.random.nextInt(5)) % 6;
            theirs.style(level.random.nextInt(Statue.DESIGNS.length) * 64 + level.random.nextInt(6) * 8 + color);
            Merchant mage = CoalClans.MERCHANT.get().create(level);
            if (mage != null) {
                double mx = x + ahead.x - ahead.z * 4, mz = z + ahead.z + ahead.x * 4;
                mage.owner = player.getUUID();
                mage.moveTo(mx, ground(level, mx, mz), mz, yaw + 90, 0);
                level.addFreshEntity(mage);
            }
            arm(player);
            if (player.isCreative()) say(player, "§eУ творчому режимі вороги вас не чіпають: /gamemode survival");
            ours.enemy = theirs.getUUID();
            theirs.enemy = ours.getUUID();
            for (int i = 0; i < 2; i++) {
                spawn(level, Kind.MINER, ours, theirs);
                spawn(level, Kind.MINER, theirs, ours);
            }
            say(player, "§6Вугільні клани: рівень " + battle + ". Зруйнуй ворожу статую! §7Картки бійців — у мага-крамаря біля твоєї статуї (G).");
            return;
        }
        if (action == STOP) {
            clear(level, mine);
            sweep(level, player, true);
            rubble(level, player);
            removeMerchants(level, player);
            disarm(player);
            say(player, "§7Битву прибрано.");
            return;
        }
        Merchant mage = merchant(level, player);
        if ((action == HIRE || action == FOOD) && (mage == null || mage.distanceToSqr(player) > 8 * 8)) {
            say(player, "§cКартки та їжу продає маг-крамар біля твоєї статуї. Підійди до нього.");
            return;
        }
        Statue ours = null, theirs = null;
        for (Statue s : mine) {
            if (s.team() == 0) ours = s;
            else theirs = s;
        }
        if (ours == null || theirs == null) {
            say(player, "§cСпочатку почни битву: /clans start (або кнопка в меню G).");
            return;
        }
        if (action == ORDER) {
            if (value == Statue.CASTLE) ours.castle(level, theirs);
            else ours.setOrder(Math.max(0, Math.min(2, value)));
        } else if (action == FOOD) {
            if (ours.gold() < FOOD_COST) say(player, "§cБракує золота: їжа коштує " + FOOD_COST + ".");
            else {
                ours.setGold(ours.gold() - FOOD_COST);
                ItemStack food = new ItemStack(Items.COOKED_BEEF, 8);
                food.getOrCreateTag().putBoolean(GEAR, true);
                player.getInventory().add(food);
            }
        } else if (action == HIRE) {
            Kind k = Kind.of(value);
            if (k == Kind.MINION) return;
            if (army(level, ours) >= 20) say(player, "§cАрмія повна (20).");
            else if (ours.gold() < k.cost) say(player, "§cБракує золота: " + k.title + " коштує " + k.cost + ".");
            else {
                ours.setGold(ours.gold() - k.cost);
                spawn(level, k, ours, theirs);
            }
        }
    }

    private static void clear(ServerLevel level, List<Statue> mine) {
        for (Statue s : mine) {
            units(level, s).forEach(Stickman::discard);
            s.discard();
        }
    }

    static void finish(ServerLevel level, Statue fallen) {
        if (fallen.owner() == null || !(level.getPlayerByUUID(fallen.owner()) instanceof ServerPlayer player)) return;
        boolean win = fallen.team() == 1;
        if (win) {
            CompoundTag data = player.getPersistentData();
            CompoundTag kept = data.getCompound(Player.PERSISTED_NBT_TAG);
            kept.putInt("coalclansLevel", battleLevel(player) + 1);
            data.put(Player.PERSISTED_NBT_TAG, kept);
        }
        level.playSound(null, player.blockPosition(), win ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.WITHER_DEATH,
            SoundSource.PLAYERS, 1, 1);
        say(player, win ? "§a§lПеремога! §rДалі рівень " + battleLevel(player) + ": /clans start" : "§c§lПоразка. §rСпробуй ще раз: /clans start");
        sweep(level, player, false);
        for (Statue s : statues(level, player)) s.discard();
        removeMerchants(level, player);
        disarm(player);
    }

    private Battle() {}
}
