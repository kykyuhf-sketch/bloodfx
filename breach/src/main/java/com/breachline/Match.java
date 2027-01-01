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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Раунди: гравець і 4 боти "Варти" проти 5 ботів "Тіні". */
@Mod.EventBusSubscriber(modid = BreachLine.ID)
public final class Match {
    private static final int SHADOW = 0, GUARD = 1;
    private static final List<Soldier> bots = new ArrayList<>();
    private static final int[] score = new int[2];
    private static ServerLevel level;
    private static BlockPos center;
    private static ServerPlayer owner;
    private static GameType previous;
    private static boolean down;
    private static int pause, ticks;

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
        score[0] = 0;
        score[1] = 0;
        Arena.build(level, center, map);
        player.getInventory().clearContent();
        round();
        return 1;
    }

    private static void give(ItemStack stack) {
        owner.getInventory().add(stack);
    }

    private static void removeBots() {
        if (level != null && center != null)
            for (Soldier s : level.getEntitiesOfClass(Soldier.class, new AABB(center).inflate(Arena.HALF + 4, 20, Arena.HALF + 4)))
                s.discard();
        bots.clear();
    }

    private static void round() {
        removeBots();
        down = false;
        pause = 0;
        owner.setGameMode(GameType.ADVENTURE);
        owner.setHealth(owner.getMaxHealth());
        owner.getFoodData().setFoodLevel(20);
        owner.getInventory().clearContent();
        give(new ItemStack(BreachLine.FALCON.get()));
        give(new ItemStack(BreachLine.HORNET.get()));
        give(new ItemStack(BreachLine.P9.get()));
        give(new ItemStack(BreachLine.KNIFE.get()));
        give(new ItemStack(BreachLine.FRAG.get(), 2));
        give(new ItemStack(BreachLine.RAM.get()));
        give(new ItemStack(BreachLine.NEEDLE.get()));
        owner.teleportTo(level, center.getX() + 0.5, center.getY() + 1, center.getZ() + 20.5, 180f, 0f);
        for (int i = 0; i < 4; i++) spawn(GUARD, -8 + i * 5, 20);
        for (int i = 0; i < 5; i++) spawn(SHADOW, -10 + i * 5, -20);
        say("Раунд! Варта " + score[GUARD] + " : " + score[SHADOW] + " Тінь");
    }

    private static void spawn(int team, int x, int z) {
        Soldier soldier = BreachLine.SOLDIER.get().create(level);
        if (soldier == null) return;
        soldier.moveTo(center.getX() + x + 0.5, center.getY() + 1, center.getZ() + z + 0.5, team == GUARD ? 180f : 0f, 0f);
        int pick = level.random.nextInt(3);
        soldier.equip(team, new ItemStack(pick == 0 ? BreachLine.FALCON.get() : pick == 1 ? BreachLine.HORNET.get() : BreachLine.P9.get()));
        level.addFreshEntity(soldier);
        bots.add(soldier);
    }

    private static void say(String text) {
        if (owner != null) owner.sendSystemMessage(Component.literal(text));
    }

    private static void stop() {
        if (owner == null) return;
        removeBots();
        if (previous != null) owner.setGameMode(previous);
        say("Матч зупинено");
        owner = null;
        level = null;
        center = null;
    }

    @SubscribeEvent
    public static void death(LivingDeathEvent event) {
        if (owner == null || event.getEntity() != owner) return;
        event.setCanceled(true);
        owner.setHealth(owner.getMaxHealth());
        owner.setGameMode(GameType.SPECTATOR);
        down = true;
        say("Тебе вбили. Чекай кінця раунду.");
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || owner == null || ++ticks % 10 != 0) return;
        if (owner.hasDisconnected()) {
            stop();
            return;
        }
        if (pause > 0) {
            if (--pause > 0) return;
            if (score[0] >= 5 || score[1] >= 5) {
                say(score[GUARD] >= 5 ? "Перемога!" : "Поразка. Ще раз?");
                stop();
            } else {
                round();
            }
            return;
        }
        int guards = down ? 0 : 1, shadows = 0;
        for (Soldier s : bots) {
            if (!s.isAlive()) continue;
            if (s.team() == GUARD) guards++;
            else shadows++;
        }
        if (guards > 0 && shadows > 0) return;
        int winner = guards > 0 ? GUARD : SHADOW;
        score[winner]++;
        say((winner == GUARD ? "Варта" : "Тінь") + " виграла раунд");
        pause = 8;
    }

    @SubscribeEvent
    public static void stopping(ServerStoppingEvent event) {
        stop();
    }
}
