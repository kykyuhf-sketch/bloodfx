package com.nightfall;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * One night in the forester's cabin: close the doors in time, do not run out of power,
 * and kill the Stalker when the morning weakens it. The arena floats high in the sky,
 * so nothing in the world gets damaged.
 */
@Mod.EventBusSubscriber(modid = Nightfall.ID)
public final class Night {
    private static final int RADIUS = 10, HOUR = 1000, DAWN = 6 * HOUR;

    private static final class Run {
        BlockPos origin;
        Stalker stalker;
        ServerBossEvent bar;
        int time, timer = 160, side;
        float power = 100;
        final boolean[] closed = new boolean[2];
        boolean atDoor, morning;
    }

    private static final Map<UUID, Run> RUNS = new HashMap<>();

    static boolean active(ServerPlayer player) {
        return RUNS.containsKey(player.getUUID());
    }

    private static void say(ServerPlayer player, String text, ChatFormatting color) {
        player.sendSystemMessage(Component.literal(text).withStyle(color));
    }

    private static boolean empty(ServerLevel level, BlockPos o) {
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-RADIUS, -1, -RADIUS), o.offset(RADIUS, 7, RADIUS)))
            if (!level.getBlockState(p).isAir()) return false;
        return true;
    }

    static void start(ServerPlayer player) {
        if (active(player)) return;
        if (player.level().dimension() != Level.OVERWORLD || player.level().getDifficulty() == Difficulty.PEACEFUL) {
            say(player, "Ніч можна почати тільки у звичайному світі на складності, вищій за мирну.", ChatFormatting.RED);
            return;
        }
        ServerLevel level = player.serverLevel();
        BlockPos origin = null;
        for (int n = 0; n < 8 && origin == null; n++) {
            BlockPos p = new BlockPos(player.getBlockX() + n * 24, level.getMaxBuildHeight() - 30, player.getBlockZ());
            level.getChunk(p);
            if (empty(level, p)) origin = p;
        }
        if (origin == null) {
            say(player, "Не знайшлося вільного місця в небі.", ChatFormatting.RED);
            return;
        }
        Grab.cancel(player);
        Limbs.set(player, 0);
        CompoundTag data = Story.data(player);
        data.putBoolean("nfNight", true);
        data.putDouble("nfRx", player.getX());
        data.putDouble("nfRy", player.getY());
        data.putDouble("nfRz", player.getZ());
        data.putLong("nfArena", origin.asLong());

        Run run = new Run();
        run.origin = origin;
        build(level, origin);
        player.stopRiding();
        player.teleportTo(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5);
        level.setDayTime(18000);
        run.stalker = Nightfall.STALKER.get().create(level);
        if (run.stalker == null) return;
        run.stalker.getPersistentData().putUUID(Story.OWNER, player.getUUID());
        run.stalker.setPersistenceRequired();
        run.stalker.setInvulnerable(true);
        run.stalker.setNoAi(true);
        lurk(run);
        RUNS.put(player.getUUID(), run);
        level.addFreshEntity(run.stalker);
        say(player, "Ніч у хатині лісника. Дотягни до 06:00, а потім убий його.", ChatFormatting.AQUA);
        say(player, "Стукіт ліворуч або праворуч означає: закрий ті двері важелем (ПКМ). Коли піде, відчини, бо енергія тане.",
            ChatFormatting.GRAY);
        say(player, "Схопив — швидко тисни ENTER 15 разів.", ChatFormatting.GRAY);
    }

    private static void set(ServerLevel level, BlockPos o, int x, int y, int z, BlockState state) {
        level.setBlock(o.offset(x, y, z), state, Block.UPDATE_CLIENTS);
    }

    private static void build(ServerLevel level, BlockPos o) {
        for (int x = -RADIUS; x <= RADIUS; x++)
            for (int z = -RADIUS; z <= RADIUS; z++) {
                boolean cabin = Math.abs(x) <= 3 && Math.abs(z) <= 3;
                int noise = Math.floorMod(x * 31 + z * 17, 7);
                set(level, o, x, -1, z, (cabin ? Blocks.DARK_OAK_PLANKS : noise < 3 ? Blocks.PODZOL : Blocks.COARSE_DIRT)
                    .defaultBlockState());
                if (Math.abs(x) == RADIUS || Math.abs(z) == RADIUS)
                    for (int y = 0; y < 2; y++) set(level, o, x, y, z, Blocks.DARK_OAK_FENCE.defaultBlockState());
            }
        // cabin: walls, windows, roof; doorways on the left and right
        for (int x = -3; x <= 3; x++)
            for (int z = -3; z <= 3; z++) {
                set(level, o, x, 3, z, Blocks.SPRUCE_PLANKS.defaultBlockState());
                if (Math.abs(x) != 3 && Math.abs(z) != 3) continue;
                for (int y = 0; y < 3; y++) {
                    boolean door = Math.abs(x) == 3 && z == 0 && y < 2;
                    boolean window = y == 1 && x == 0;
                    if (!door)
                        set(level, o, x, y, z, window ? Blocks.IRON_BARS.defaultBlockState()
                            : Math.abs(x) == 3 && Math.abs(z) == 3 ? Blocks.DARK_OAK_LOG.defaultBlockState()
                            : Blocks.SPRUCE_PLANKS.defaultBlockState());
                }
            }
        BlockState lever = Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR);
        set(level, o, -2, 0, 1, lever);
        set(level, o, 2, 0, 1, lever);
        set(level, o, 0, 2, 0, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        set(level, o, -2, 0, -2, Blocks.BARREL.defaultBlockState());
        set(level, o, 2, 0, -2, Blocks.CRAFTING_TABLE.defaultBlockState());
        // the yard: dead trees, graves, blue lanterns by the doors
        int[][] trees = {{-7, -6}, {6, -8}, {8, 5}, {-6, 7}, {1, 8}, {-8, 1}};
        for (int[] t : trees) {
            for (int y = 0; y < 5; y++) set(level, o, t[0], y, t[1], Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState());
            set(level, o, t[0] + 1, 3, t[1], Blocks.DARK_OAK_FENCE.defaultBlockState());
            set(level, o, t[0] - 1, 4, t[1], Blocks.DARK_OAK_FENCE.defaultBlockState());
            set(level, o, t[0], 5, t[1], Blocks.COBWEB.defaultBlockState());
        }
        for (int x = -6; x <= 6; x += 3) set(level, o, x, 0, -7, Blocks.MOSSY_COBBLESTONE_WALL.defaultBlockState());
        set(level, o, 4, 0, -6, Blocks.SKELETON_SKULL.defaultBlockState());
        set(level, o, -5, 0, 4, Blocks.BONE_BLOCK.defaultBlockState());
        for (int s = -1; s <= 1; s += 2) {
            set(level, o, s * 6, 0, 2, Blocks.DARK_OAK_FENCE.defaultBlockState());
            set(level, o, s * 6, 1, 2, Blocks.SOUL_LANTERN.defaultBlockState());
        }
    }

    private static void door(ServerLevel level, Run run, int side, boolean closed) {
        run.closed[side] = closed;
        int sign = side == 0 ? -1 : 1;
        for (int y = 0; y < 2; y++)
            set(level, run.origin, sign * 3, y, 0, closed ? Blocks.IRON_BLOCK.defaultBlockState() : Blocks.AIR.defaultBlockState());
        BlockPos lever = run.origin.offset(sign * 2, 0, 1);
        BlockState state = level.getBlockState(lever);
        if (state.is(Blocks.LEVER)) level.setBlock(lever, state.setValue(LeverBlock.POWERED, closed), Block.UPDATE_CLIENTS);
        level.playSound(null, run.origin.offset(sign * 3, 0, 0), closed ? SoundEvents.IRON_DOOR_CLOSE : SoundEvents.IRON_DOOR_OPEN,
            SoundSource.BLOCKS, 1f, 0.7f);
    }

    /** Somewhere between the trees. */
    private static void lurk(Run run) {
        var random = run.stalker.getRandom();
        double x = (random.nextBoolean() ? 1 : -1) * (6 + random.nextInt(3));
        double z = random.nextInt(11) - 5;
        run.stalker.moveTo(run.origin.getX() + 0.5 + x, run.origin.getY(), run.origin.getZ() + 0.5 + z, x > 0 ? 90 : -90, 0);
    }

    private static void sound(ServerPlayer player, BlockPos at, SoundEvent sound, float pitch) {
        player.serverLevel().playSound(null, at, sound, SoundSource.HOSTILE, 1.5f, pitch);
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        Run run = RUNS.get(player.getUUID());
        if (run == null) return;
        if (!player.isAlive()) return;
        if (player.level().dimension() != Level.OVERWORLD || player.getY() < run.origin.getY() - 6
                || player.blockPosition().distSqr(run.origin) > 30 * 30) {
            end(player, false);
            return;
        }
        ServerLevel level = player.serverLevel();
        if (run.morning) {
            if (run.stalker.isRemoved()) {
                end(player, false);
                return;
            }
            run.bar.setProgress(run.stalker.getHealth() / run.stalker.getMaxHealth());
            if (player.tickCount % 20 == 0) run.stalker.setTarget(player);
            return;
        }
        run.time++;
        if (run.time >= DAWN) {
            morning(player, level, run);
            return;
        }
        int doors = (run.closed[0] ? 1 : 0) + (run.closed[1] ? 1 : 0);
        run.power = Math.max(0, run.power - (0.08f + 0.6f * doors) / 20f);
        if (run.power == 0 && doors > 0) {
            door(level, run, 0, false);
            door(level, run, 1, false);
        }
        if (player.tickCount % 5 == 0)
            Net.send(player, Net.NIGHT, (int) Math.ceil(run.power) | (run.time / HOUR) << 8
                | (run.closed[0] ? 1 << 12 : 0) | (run.closed[1] ? 1 << 13 : 0));

        if (Grab.holds(player) || --run.timer > 0) return;
        float late = run.time / (float) DAWN;
        BlockPos door = run.origin.offset(run.side == 0 ? -3 : 3, 0, 0);
        if (!run.atDoor) {
            run.side = player.getRandom().nextInt(2);
            run.atDoor = true;
            run.timer = (int) (110 - 45 * late);
            int sign = run.side == 0 ? -1 : 1;
            run.stalker.moveTo(run.origin.getX() + 0.5 + sign * 4.2, run.origin.getY(), run.origin.getZ() + 0.5, sign * 90, 0);
            run.stalker.setYHeadRot(sign * 90);
            run.stalker.setYBodyRot(sign * 90);
            door = run.origin.offset(sign * 3, 0, 0);
            sound(player, door, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, 0.6f);
            sound(player, door, Nightfall.STALKER_AMBIENT.get(), 1f);
            player.displayClientMessage(Component.literal(run.side == 0 ? "Стукіт ЛІВОРУЧ" : "Стукіт ПРАВОРУЧ")
                .withStyle(ChatFormatting.RED), true);
        } else {
            run.atDoor = false;
            run.timer = (int) (220 - 130 * late) + player.getRandom().nextInt(60);
            if (run.closed[run.side]) {
                sound(player, door, SoundEvents.ZOMBIE_ATTACK_IRON_DOOR, 0.6f);
                lurk(run);
            } else {
                // it got in
                run.stalker.wake();
                run.stalker.moveTo(player.getX(), player.getY(), player.getZ(), player.getYRot() + 180, 0);
                if (!Grab.start(run.stalker, player)) lurk(run);
            }
            return;
        }
    }

    /** Sends the Stalker back to the trees once it lets go. Called every tick. */
    @SubscribeEvent
    public static void retreat(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.START || !(event.player instanceof ServerPlayer player)) return;
        Run run = RUNS.get(player.getUUID());
        if (run == null || run.morning || run.atDoor || Grab.holds(player)) return;
        if (run.stalker.distanceToSqr(player) < 9) lurk(run);
        run.stalker.setNoAi(true);
    }

    private static void morning(ServerPlayer player, ServerLevel level, Run run) {
        run.morning = true;
        level.setDayTime(23600);
        Grab.cancel(player);
        door(level, run, 0, false);
        door(level, run, 1, false);
        Net.send(player, Net.NIGHT, -1);
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        sword.getOrCreateTag().putBoolean("nightfall", true);
        sword.setHoverName(Component.literal("Клинок світанку").withStyle(ChatFormatting.GOLD));
        if (player.getMainHandItem().isEmpty()) player.setItemInHand(InteractionHand.MAIN_HAND, sword);
        else if (!player.getInventory().add(sword)) player.drop(sword, false);
        run.stalker.wake();
        run.stalker.setInvulnerable(false);
        run.stalker.setHealth(run.stalker.getMaxHealth());
        run.stalker.setCustomName(Component.literal(Lore.NAMES[2]).withStyle(ChatFormatting.DARK_RED));
        run.stalker.setNoAi(false);
        run.stalker.setTarget(player);
        run.bar = new ServerBossEvent(run.stalker.getCustomName(), BossEvent.BossBarColor.YELLOW,
            BossEvent.BossBarOverlay.NOTCHED_10);
        run.bar.addPlayer(player);
        say(player, "06:00. Світло зробило його смертним. Убий його!", ChatFormatting.GOLD);
        sound(player, run.origin, SoundEvents.BELL_BLOCK, 0.8f);
    }

    static void end(ServerPlayer player, boolean won) {
        Run run = RUNS.remove(player.getUUID());
        CompoundTag data = Story.data(player);
        if (!data.getBoolean("nfNight")) return;
        data.putBoolean("nfNight", false);
        Grab.cancel(player);
        ServerLevel level = player.server.overworld();
        BlockPos o = BlockPos.of(data.getLong("nfArena"));
        level.getChunk(o);
        if (run != null) {
            if (run.bar != null) run.bar.removeAllPlayers();
            if (run.stalker.isAlive()) run.stalker.discard();
        }
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-RADIUS, 7, -RADIUS), o.offset(RADIUS, -1, RADIUS)))
            if (!level.getBlockState(p).isAir()) level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.getTag() != null && stack.getTag().getBoolean("nightfall")) inventory.setItem(i, ItemStack.EMPTY);
        }
        Net.send(player, Net.NIGHT, -1);
        if (player.isAlive()) {
            player.teleportTo(level, data.getDouble("nfRx"), data.getDouble("nfRy"), data.getDouble("nfRz"),
                player.getYRot(), player.getXRot());
            player.fallDistance = 0;
            Limbs.set(player, 0);
        }
        if (won) {
            level.setDayTime(500);
            say(player, "Ти пережив ніч і вбив Сталкера!", ChatFormatting.GOLD);
            player.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.MASTER, 1f, 1f);
        }
    }

    @SubscribeEvent
    public static void death(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && active(player)) {
            // losing the night does not kill for real, so the inventory is never scattered from the sky
            event.setCanceled(true);
            player.setHealth(player.getMaxHealth());
            end(player, false);
            Net.send(player, Net.SCARE, 2);
            say(player, "Ніч забрала тебе. Напиши «ніч», щоб спробувати ще.", ChatFormatting.DARK_RED);
        } else if (event.getEntity() instanceof Stalker stalker && !stalker.level().isClientSide) {
            for (var entry : RUNS.entrySet())
                if (entry.getValue().stalker == stalker) {
                    ServerPlayer player = stalker.getServer().getPlayerList().getPlayer(entry.getKey());
                    if (player != null) end(player, true);
                    return;
                }
        }
    }

    @SubscribeEvent
    public static void interact(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Run run = RUNS.get(player.getUUID());
        if (run == null) return;
        event.setCanceled(true);
        if (event.getHand() != InteractionHand.MAIN_HAND || run.morning) return;
        for (int side = 0; side < 2; side++)
            if (event.getPos().equals(run.origin.offset(side == 0 ? -2 : 2, 0, 1))) {
                if (!run.closed[side] && run.power <= 0) return;
                door(player.serverLevel(), run, side, !run.closed[side]);
            }
    }

    @SubscribeEvent
    public static void breaking(BlockEvent.BreakEvent event) {
        if (event.getPlayer() instanceof ServerPlayer player && active(player)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void placing(BlockEvent.EntityPlaceEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && active(player)) event.setCanceled(true);
    }

    /** No random mobs on the dark platform. */
    @SubscribeEvent
    public static void spawn(EntityJoinLevelEvent event) {
        if (!(event.getEntity() instanceof Mob mob) || mob.getPersistentData().hasUUID(Story.OWNER) || event.getLevel().isClientSide)
            return;
        for (Run run : RUNS.values())
            if (new AABB(run.origin).inflate(RADIUS + 1, 8, RADIUS + 1).contains(mob.position())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) end(player, false);
    }

    /** Cleans up after a crash in the middle of a night. */
    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !active(player)) end(player, false);
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) {
        RUNS.clear();
    }
}
