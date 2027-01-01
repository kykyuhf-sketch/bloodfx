package com.breachline;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/** Раунди з бомбою: гравець і 4 боти "Варти" проти 5 ботів "Тіні". Тік матчу - 0.5 с. */
@Mod.EventBusSubscriber(modid = BreachLine.ID)
public final class Match {
    private static final int SHADOW = 0, GUARD = 1;
    private static final List<Soldier> bots = new ArrayList<>();
    private static final int[] score = new int[2];
    private static ServerLevel level;
    private static BlockPos center, site, bomb;
    private static ServerPlayer owner;
    private static GameType previous;
    private static boolean down;
    private static int pause, ticks, money, time, fuse, planting, defusing, botDefusing, oldXp;

    static BlockPos center() {
        return center;
    }

    private static int team(LivingEntity e) {
        if (e instanceof Soldier s) return s.team();
        if (e instanceof Player) return GUARD;
        return -1;
    }

    static boolean friends(LivingEntity a, LivingEntity b) {
        int team = team(a);
        return team >= 0 && team == team(b);
    }

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent event) {
        LiteralArgumentBuilder<CommandSourceStack> start = Commands.literal("start");
        for (String map : new String[] {"port", "factory", "village"})
            start.then(Commands.literal(map).executes(c -> start(c.getSource(), map)));
        event.getDispatcher().register(Commands.literal("breach")
                .requires(s -> s.hasPermission(2))
                .then(start)
                .then(Commands.literal("stop").executes(c -> {
                    stop();
                    return 1;
                })));
    }

    private static int start(CommandSourceStack source, String map) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        stop();
        owner = player;
        level = player.serverLevel();
        center = player.blockPosition().below();
        previous = player.gameMode.getGameModeForPlayer();
        oldXp = player.experienceLevel;
        score[0] = 0;
        score[1] = 0;
        money = 1500;
        Arena.build(level, center, map);
        for (int x : new int[] {-14, 14})
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++)
                    level.setBlock(center.offset(x + dx, 0, 14 + dz), Blocks.RED_WOOL.defaultBlockState(), 2);
        down = true;
        round();
        return 1;
    }

    private static void give(ItemStack stack) {
        owner.getInventory().add(stack);
    }

    private static AABB bounds() {
        return new AABB(center).inflate(Arena.HALF + 4, 20, Arena.HALF + 4);
    }

    private static void cleanup() {
        if (level == null || center == null) return;
        for (Soldier s : level.getEntitiesOfClass(Soldier.class, bounds())) s.discard();
        for (ItemEntity i : level.getEntitiesOfClass(ItemEntity.class, bounds())) i.discard();
        if (bomb != null) level.setBlock(bomb, Blocks.AIR.defaultBlockState(), 3);
        bomb = null;
        bots.clear();
        Splats.clear(level);
    }

    private static void round() {
        cleanup();
        pause = 0;
        time = 0;
        planting = 0;
        defusing = 0;
        botDefusing = 0;
        site = center.offset(level.random.nextBoolean() ? -14 : 14, 1, 14);
        owner.setGameMode(GameType.ADVENTURE);
        owner.setHealth(owner.getMaxHealth());
        owner.getFoodData().setFoodLevel(20);
        // хто вижив, той зберігає зброю
        if (down) {
            owner.getInventory().clearContent();
            give(new ItemStack(BreachLine.KNIFE.get()));
        }
        down = false;
        for (ItemStack stack : owner.getInventory().items)
            if (stack.getItem() instanceof GunItem) stack.getOrCreateTag().remove("ammo");
        style(owner);
        owner.teleportTo(level, center.getX() + 0.5, center.getY() + 1, center.getZ() + 20.5, 180f, 0f);
        for (int i = 0; i < 4; i++) spawn(GUARD, -8 + i * 5, 20);
        for (int i = 0; i < 5; i++) spawn(SHADOW, -10 + i * 5, -20);
        owner.setExperienceLevels(money);
        say("Раунд! Варта " + score[GUARD] + " : " + score[SHADOW] + " Тінь. B - купуй зброю, у тебе 8 секунд! Захищай червоні точки.");
    }

    private static void spawn(int team, int x, int z) {
        Soldier soldier = BreachLine.SOLDIER.get().create(level);
        if (soldier == null) return;
        soldier.moveTo(center.getX() + x + 0.5, center.getY() + 1, center.getZ() + z + 0.5, team == GUARD ? 180f : 0f, 0f);
        int pick = level.random.nextInt(3);
        ItemStack weapon = new ItemStack(pick == 0 ? BreachLine.FALCON.get() : pick == 1 ? BreachLine.HORNET.get() : BreachLine.P9.get());
        weapon.getOrCreateTag().putInt("skin", level.random.nextInt(4));
        soldier.equip(team, weapon);
        if (team == SHADOW) soldier.goal = site;
        soldier.setNoAi(true);
        level.addFreshEntity(soldier);
        bots.add(soldier);
    }

    /** Ставить обраний скін і рукавички на всі предмети моду. */
    static void style(ServerPlayer player) {
        int skin = player.getPersistentData().getInt("breach_skin");
        int glove = player.getPersistentData().getInt("breach_glove");
        for (ItemStack stack : player.getInventory().items) {
            if (stack.isEmpty()) continue;
            var id = ForgeRegistries.ITEMS.getKey(stack.getItem());
            if (id == null || !id.getNamespace().equals(BreachLine.ID)) continue;
            stack.getOrCreateTag().putInt("skin", skin);
            stack.getOrCreateTag().putInt("glove", glove);
            stack.getOrCreateTag().remove("dropped");
        }
    }

    static void buy(ServerPlayer player, int index) {
        if (player != owner || down || pause > 0 || time > 40) {
            player.displayClientMessage(Component.literal("Магазин працює лише перші 20 с раунду матчу"), true);
            return;
        }
        Item[] goods = {BreachLine.HORNET.get(), BreachLine.RAM.get(), BreachLine.FALCON.get(),
            BreachLine.NEEDLE.get(), BreachLine.FRAG.get(), BreachLine.P9.get()};
        int[] prices = {1200, 1800, 2700, 4750, 300, 200};
        if (index < 0 || index >= goods.length) return;
        if (money < prices[index]) {
            player.displayClientMessage(Component.literal("Не вистачає грошей"), true);
            return;
        }
        money -= prices[index];
        if (index < 4) {
            // лише одна основна зброя: стара падає на землю
            var items = player.getInventory().items;
            for (int i = 0; i < items.size(); i++) {
                Item item = items.get(i).getItem();
                for (int g = 0; g < 4; g++) {
                    if (item != goods[g]) continue;
                    player.spawnAtLocation(items.get(i).copy());
                    items.set(i, ItemStack.EMPTY);
                    break;
                }
            }
        }
        give(new ItemStack(goods[index]));
        style(player);
        player.setExperienceLevels(money);
    }

    static void killed(Soldier soldier, Entity killer) {
        if (owner == null || killer != owner || soldier.team() != SHADOW) return;
        money = Math.min(16000, money + 300);
        owner.setExperienceLevels(money);
    }

    private static void say(String text) {
        if (owner != null) owner.sendSystemMessage(Component.literal(text));
    }

    private static void sound(BlockPos pos, SoundEvent sound, float volume) {
        level.playSound(null, pos, sound, SoundSource.PLAYERS, volume, 1f);
    }

    private static void stop() {
        if (owner == null) return;
        cleanup();
        if (previous != null) owner.setGameMode(previous);
        owner.setExperienceLevels(oldXp);
        say("Матч зупинено");
        owner = null;
        level = null;
        center = null;
    }

    @SubscribeEvent
    public static void death(LivingDeathEvent event) {
        if (owner == null || event.getEntity() != owner) return;
        event.setCanceled(true);
        // зброя випадає
        for (ItemStack stack : owner.getInventory().items)
            if (stack.getItem() instanceof GunItem) owner.spawnAtLocation(stack.copy());
        owner.getInventory().clearContent();
        owner.setHealth(owner.getMaxHealth());
        owner.setGameMode(GameType.SPECTATOR);
        down = true;
        say("Тебе вбили. Чекай кінця раунду.");
    }

    private static void win(int winner, String reason) {
        score[winner]++;
        money = Math.min(16000, money + (winner == GUARD ? 3000 : 1900));
        owner.setExperienceLevels(money);
        say(reason + " Перемогла " + (winner == GUARD ? "Варта" : "Тінь") + ".");
        pause = 10;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || owner == null || ++ticks % 10 != 0) return;
        if (owner.hasDisconnected() || owner.level() != level) {
            stop();
            return;
        }
        if (pause > 0) {
            if (--pause > 0) return;
            if (score[0] >= 5 || score[1] >= 5) {
                say(score[GUARD] >= 5 ? "Перемога в матчі!" : "Поразка. Ще раз?");
                stop();
            } else {
                round();
            }
            return;
        }
        time++;
        style(owner);
        if (time == 16) {
            for (Soldier s : bots) s.setNoAi(false);
            say("Вперед!");
        }
        int guards = down ? 0 : 1, shadows = 0;
        Soldier carrier = null;
        for (Soldier s : bots) {
            if (!s.isAlive()) continue;
            if (s.team() == GUARD) {
                guards++;
            } else {
                shadows++;
                if (carrier == null) carrier = s;
            }
        }
        if (bomb == null) {
            if (time > 16) plant(carrier);
            if (shadows == 0) win(GUARD, "Тінь знищено.");
            else if (guards == 0) win(SHADOW, "Варту знищено.");
            else if (time >= 240) win(GUARD, "Час вийшов.");
        } else {
            bombTick(guards);
        }
    }

    private static void plant(Soldier carrier) {
        if (carrier == null || carrier.blockPosition().distSqr(site) > 6) {
            planting = 0;
            return;
        }
        if (++planting < 6) return;
        bomb = site;
        fuse = 80;
        level.setBlock(bomb, BreachLine.CHARGE.get().defaultBlockState(), 3);
        sound(bomb, BreachLine.PLANTED.get(), 4f);
        for (Soldier s : bots) s.goal = bomb;
        say("Бомбу закладено! Підійди і тримай Shift 5 секунд.");
    }

    private static void bombTick(int guards) {
        fuse--;
        if (fuse % (fuse > 20 ? 2 : 1) == 0) sound(bomb, BreachLine.BEEP.get(), 3f);
        if (!down && owner.isShiftKeyDown() && owner.blockPosition().distSqr(bomb) <= 6) {
            defusing++;
            owner.displayClientMessage(Component.literal("Знешкодження " + defusing * 10 + "%"), true);
        } else {
            defusing = 0;
        }
        boolean botNear = false;
        for (Soldier s : bots)
            if (s.isAlive() && s.team() == GUARD && s.getTarget() == null && s.blockPosition().distSqr(bomb) <= 6) botNear = true;
        botDefusing = botNear ? botDefusing + 1 : 0;

        if (defusing >= 10 || botDefusing >= 14) {
            sound(bomb, BreachLine.DEFUSED.get(), 4f);
            level.setBlock(bomb, Blocks.AIR.defaultBlockState(), 3);
            bomb = null;
            win(GUARD, "Бомбу знешкоджено.");
        } else if (fuse <= 0) {
            BlockPos at = bomb;
            level.setBlock(at, Blocks.AIR.defaultBlockState(), 3);
            bomb = null;
            level.explode(null, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 6f, Level.ExplosionInteraction.NONE);
            win(SHADOW, "Бомба вибухнула.");
        } else if (guards == 0) {
            win(SHADOW, "Варту знищено.");
        }
    }

    @SubscribeEvent
    public static void stopping(ServerStoppingEvent event) {
        stop();
    }
}
