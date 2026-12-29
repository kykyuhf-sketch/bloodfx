package com.nightfall;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** The quest: stage 0 = not started, 1..3 = chapters, 4 = finished. */
@Mod.EventBusSubscriber(modid = Nightfall.ID)
public final class Story {
    static final String OWNER = "nightfallOwner";

    private record Boss(Horror entity, ServerBossEvent bar) {
    }

    private static final Map<UUID, Boss> BOSSES = new HashMap<>();

    static CompoundTag data(Player player) {
        CompoundTag root = player.getPersistentData();
        CompoundTag saved = root.getCompound(Player.PERSISTED_NBT_TAG);
        root.put(Player.PERSISTED_NBT_TAG, saved);
        return saved;
    }

    private static void say(ServerPlayer player, String text, ChatFormatting color) {
        player.sendSystemMessage(Component.literal(text).withStyle(color));
    }

    @SubscribeEvent
    public static void chat(ServerChatEvent event) {
        ServerPlayer player = event.getPlayer();
        String text = event.getRawText().trim().toLowerCase();
        int stage = data(player).getInt("nfStage");
        if (text.equals("ад")) {
            event.setCanceled(true);
            start(player);
        } else if (text.equals("меню")) {
            event.setCanceled(true);
            menu(player);
        } else if (text.equals("ніч")) {
            event.setCanceled(true);
            Night.start(player);
        } else if (text.equals("стоп") && (Night.active(player) || stage >= 1 && stage <= 5)) {
            event.setCanceled(true);
            stop(player);
        }
    }

    static void menu(ServerPlayer player) {
        Net.send(player, Net.PROGRESS, data(player).getInt("nfStage"));
        Net.send(player, Net.MENU, 0);
    }

    static void stop(ServerPlayer player) {
        if (Night.active(player)) {
            Night.end(player, false);
            return;
        }
        int stage = data(player).getInt("nfStage");
        if (stage < 1 || stage > 5) return;
        Gear.remove(player, Gear.STORY);
        removeBoss(player.getUUID());
        data(player).putInt("nfStage", 0);
        Net.send(player, Net.PROGRESS, 0);
        say(player, "Сюжет зупинено. Напишіть «ад», щоб почати знову.", ChatFormatting.GRAY);
    }

    static void start(ServerPlayer player) {
        if (Night.active(player)) return;
        int stage = data(player).getInt("nfStage");
        if (stage >= 1 && stage <= 5) {
            say(player, "Сюжет уже триває: " + Lore.PLACES[index(stage)] + ". Щоб перервати, напишіть «стоп».", ChatFormatting.GRAY);
        } else if (player.level().dimension() != Level.OVERWORLD) {
            say(player, "Сюжет починається тільки у звичайному світі.", ChatFormatting.RED);
        } else if (player.level().getDifficulty() == Difficulty.PEACEFUL) {
            say(player, "Увімкніть складність, вищу за мирну, інакше монстри не з'являться.", ChatFormatting.RED);
        } else {
            chapter(player, 1);
            Net.send(player, Net.NOTE, 0);
            player.serverLevel().setDayTime(18000);
            sound(player, SoundEvents.AMBIENT_CAVE.value(), 1f);
        }
    }

    /** Stage 1..3 are the chapters, 4 is the calm after them, 5 the Hybrid. */
    private static int index(int stage) {
        return stage >= 4 ? 3 : stage - 1;
    }

    private static void peace(ServerPlayer player, CompoundTag tag) {
        ServerLevel level = player.serverLevel();
        int left = tag.getInt("nfPeace") - 1;
        tag.putInt("nfPeace", left);
        if (left % 30 == 0 && left > 60) {
            sound(player, SoundEvents.BELL_BLOCK, 1f + (left % 90) / 180f);
            level.sendParticles(player, ParticleTypes.FIREWORK, true, player.getX(), player.getY() + 4, player.getZ(), 60, 3, 1.5, 3, 0.1);
            level.sendParticles(player, ParticleTypes.HAPPY_VILLAGER, true, player.getX(), player.getY() + 1, player.getZ(), 25, 2.5, 1, 2.5, 0);
        }
        if (left == 60) {
            say(player, "Стривай... чому сонце гасне?", ChatFormatting.DARK_RED);
            level.setDayTime(18000);
            player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 200, 0));
            sound(player, SoundEvents.AMBIENT_CAVE.value(), 0.5f);
        }
        if (left > 0) return;
        Vec3 ahead = player.position().add(Vec3.directionFromRotation(0, player.getYRot()).scale(10));
        tag.putInt("nfStage", 5);
        tag.putInt("nfX", (int) Math.floor(ahead.x));
        tag.putInt("nfZ", (int) Math.floor(ahead.z));
        tag.putBoolean("nfBuilt", true);
        tag.putBoolean("nfRead", true);
        Net.send(player, Net.PROGRESS, 5);
        player.playNotifySound(Nightfall.ROAR.get(), SoundSource.HOSTILE, 1f, 1f);
        Net.send(player, Net.SCARE, 3);
        say(player, "Ліс зшив їх в одне. ГІБРИД іде по тебе!", ChatFormatting.DARK_RED);
        spawnBoss(player, 5, tag.getInt("nfX"), tag.getInt("nfZ"));
    }

    private static void chapter(ServerPlayer player, int stage) {
        double angle = player.getRandom().nextDouble() * Math.PI * 2;
        double distance = 60 + player.getRandom().nextInt(30);
        CompoundTag tag = data(player);
        tag.putInt("nfStage", stage);
        tag.putInt("nfX", player.getBlockX() + (int) (Math.cos(angle) * distance));
        tag.putInt("nfZ", player.getBlockZ() + (int) (Math.sin(angle) * distance));
        tag.putBoolean("nfBuilt", false);
        tag.putBoolean("nfRead", false);
        Net.send(player, Net.PROGRESS, stage);
        say(player, "Розділ " + stage + ": " + Lore.PLACES[stage - 1] + ". Ідіть за синім вогником.", ChatFormatting.AQUA);
    }

    private static void sound(ServerPlayer player, net.minecraft.sounds.SoundEvent sound, float pitch) {
        player.playNotifySound(sound, SoundSource.AMBIENT, 1f, pitch);
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        CompoundTag tag = data(player);
        int stage = tag.getInt("nfStage");
        if (stage < 1 || stage > 5 || Night.active(player) || !player.isAlive() || player.level().dimension() != Level.OVERWORLD) {
            Boss boss = BOSSES.get(player.getUUID());
            if (boss != null) removeBoss(player.getUUID());
            return;
        }
        if (stage == 4) {
            peace(player, tag);
            return;
        }
        ServerLevel level = player.serverLevel();
        int x = tag.getInt("nfX"), z = tag.getInt("nfZ");
        double dx = x + 0.5 - player.getX(), dz = z + 0.5 - player.getZ();
        double far = Math.sqrt(dx * dx + dz * dz);

        if (!tag.getBoolean("nfBuilt") && far < 48 && level.hasChunk(x - 8 >> 4, z - 8 >> 4)
                && level.hasChunk(x + 8 >> 4, z + 8 >> 4) && level.hasChunk(x >> 4, z >> 4)) {
            build(level, stage, x, z);
            lair(level, x, z);
            tag.putBoolean("nfBuilt", true);
        }

        Boss boss = BOSSES.get(player.getUUID());
        if (boss != null) {
            if (far > 64 || boss.entity().isRemoved()) {
                removeBoss(player.getUUID());
            } else {
                boss.bar().setProgress(boss.entity().getHealth() / boss.entity().getMaxHealth());
                if (player.tickCount % 20 == 0 && boss.entity().getTarget() == null) boss.entity().setTarget(player);
            }
            return;
        }

        if (far < 6 && tag.getBoolean("nfBuilt")) {
            if (!tag.getBoolean("nfRead")) {
                tag.putBoolean("nfRead", true);
                Net.send(player, Net.NOTE, stage);
            }
            Net.send(player, Net.SCARE, index(stage));
            spawnBoss(player, stage, x, z);
            return;
        }

        if (player.tickCount % 2 == 0) wisp(player, level, dx, dz, far);
        if (player.tickCount % 20 == 0)
            player.displayClientMessage(Component.literal(Lore.PLACES[index(stage)] + ": " + (int) far + " блоків")
                .withStyle(ChatFormatting.AQUA), true);
        // a sudden face on the way, on average once in two minutes
        if (player.tickCount % 100 == 0 && far > 12 && player.getRandom().nextInt(24) == 0)
            Net.send(player, Net.SCARE, player.getRandom().nextInt(Math.min(stage, 3)));
    }

    private static void wisp(ServerPlayer player, ServerLevel level, double dx, double dz, double far) {
        double ahead = Math.min(5, far);
        double sway = Math.sin(player.tickCount * 0.12) * 0.6;
        double x = player.getX() + (dx * ahead - dz * sway) / Math.max(far, 0.1);
        double z = player.getZ() + (dz * ahead + dx * sway) / Math.max(far, 0.1);
        double y = player.getY() + 1.4 + Math.sin(player.tickCount * 0.2) * 0.25;
        level.sendParticles(player, ParticleTypes.SOUL_FIRE_FLAME, true, x, y, z, 6, 0.08, 0.08, 0.08, 0.004);
        level.sendParticles(player, ParticleTypes.SOUL, true, x, y - 0.1, z, 1, 0.1, 0.1, 0.1, 0.01);
    }

    private static int ground(ServerLevel level, int x, int z) {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
    }

    /** Never overwrites solid blocks, so it cannot destroy anybody's house. */
    private static void set(ServerLevel level, int x, int y, int z, BlockState state) {
        BlockPos at = new BlockPos(x, y, z);
        if (level.getBlockState(at).canBeReplaced()) level.setBlockAndUpdate(at, state);
    }

    private static void build(ServerLevel level, int stage, int cx, int cz) {
        int base = ground(level, cx, cz);
        for (int x = -4; x <= 4; x++)
            for (int z = -4; z <= 4; z++)
                if (x * x + z * z <= 18) set(level, cx + x, base - 1, cz + z, Blocks.MOSSY_COBBLESTONE.defaultBlockState());
        for (int x = -5; x <= 5; x++)
            for (int z = -5; z <= 5; z++) {
                int ax = Math.abs(x), az = Math.abs(z);
                int y = ground(level, cx + x, cz + z);
                if (stage == 1) {
                    if (Math.max(ax, az) == 1) set(level, cx + x, y, cz + z, Blocks.COBBLESTONE.defaultBlockState());
                    if (ax == 1 && az == 1) {
                        set(level, cx + x, y + 1, cz + z, Blocks.DARK_OAK_FENCE.defaultBlockState());
                        set(level, cx + x, y + 2, cz + z, Blocks.DARK_OAK_FENCE.defaultBlockState());
                        set(level, cx + x, y + 3, cz + z, Blocks.DARK_OAK_SLAB.defaultBlockState());
                    }
                    if (ax == 4 && az == 4) post(level, cx + x, y, cz + z, 2);
                } else if (stage == 2) {
                    if (Math.max(ax, az) == 5 && !(z == 5 && ax <= 1)) {
                        int height = 1 + Math.floorMod(x * 7 + z * 13, 4);
                        for (int h = 0; h < height; h++)
                            set(level, cx + x, y + h, cz + z, (h + x + z) % 3 == 0
                                ? Blocks.CRACKED_STONE_BRICKS.defaultBlockState() : Blocks.MOSSY_STONE_BRICKS.defaultBlockState());
                    }
                    if (ax == 4 && az == 4) post(level, cx + x, y, cz + z, 1);
                    if (ax == 3 && z % 2 == 0 && az <= 2) set(level, cx + x, y, cz + z, Blocks.DARK_OAK_STAIRS.defaultBlockState());
                } else {
                    boolean stone = ax == 5 && az <= 1 || az == 5 && ax <= 1 || ax == 4 && az == 4;
                    if (stone) post(level, cx + x, y, cz + z, ax == 4 ? 4 : 2);
                    if (ax == 2 && az == 2) set(level, cx + x, y, cz + z, Blocks.SKELETON_SKULL.defaultBlockState());
                }
            }
    }

    /** Dead trees, webs and bones around every lair. */
    private static void lair(ServerLevel level, int cx, int cz) {
        int[][] trees = {{-9, -4}, {8, -7}, {9, 6}, {-7, 8}, {0, -10}};
        for (int[] t : trees) {
            int x = cx + t[0], z = cz + t[1];
            if (!level.hasChunk(x >> 4, z >> 4)) continue;
            int y = ground(level, x, z);
            for (int h = 0; h < 5; h++) set(level, x, y + h, z, Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState());
            set(level, x + 1, y + 3, z, Blocks.DARK_OAK_FENCE.defaultBlockState());
            set(level, x - 1, y + 4, z, Blocks.DARK_OAK_FENCE.defaultBlockState());
            set(level, x, y + 5, z, Blocks.COBWEB.defaultBlockState());
        }
        int[][] bones = {{-6, -2}, {3, 7}, {7, 1}};
        for (int[] b : bones) {
            int x = cx + b[0], z = cz + b[1];
            if (level.hasChunk(x >> 4, z >> 4)) set(level, x, ground(level, x, z), z, Blocks.BONE_BLOCK.defaultBlockState());
        }
    }

    /** A pillar with a blue lantern on top. */
    private static void post(ServerLevel level, int x, int y, int z, int height) {
        for (int h = 0; h < height; h++) set(level, x, y + h, z, Blocks.POLISHED_BLACKSTONE.defaultBlockState());
        set(level, x, y + height, z, Blocks.SOUL_LANTERN.defaultBlockState());
    }

    private static void spawnBoss(ServerPlayer player, int stage, int x, int z) {
        ServerLevel level = player.serverLevel();
        EntityType<? extends Horror> type = switch (stage) {
            case 1 -> Nightfall.CRAWLER.get();
            case 2 -> Nightfall.WRAITH.get();
            case 3 -> Nightfall.STALKER.get();
            default -> Nightfall.HYBRID.get();
        };
        Horror boss = type.create(level);
        if (boss == null) return;
        boss.moveTo(x + 3.5, ground(level, x + 3, z - 3), z - 2.5, 0, 0);
        double health = stage == 5 ? 350 : 40 + stage * 40;
        boss.getAttribute(Attributes.MAX_HEALTH).setBaseValue(health);
        boss.setHealth((float) health);
        boss.setCustomName(Component.literal(Lore.NAMES[index(stage)]).withStyle(ChatFormatting.DARK_RED));
        boss.setPersistenceRequired();
        boss.getPersistentData().putUUID(OWNER, player.getUUID());
        ServerBossEvent bar = new ServerBossEvent(boss.getCustomName(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_10);
        bar.setDarkenScreen(true);
        bar.addPlayer(player);
        BOSSES.put(player.getUUID(), new Boss(boss, bar));
        level.addFreshEntity(boss);
        boss.setTarget(player);
        Gear.give(player, stage == 5 ? 4 : stage, Gear.STORY);
    }

    private static void removeBoss(UUID owner) {
        Boss boss = BOSSES.remove(owner);
        if (boss == null) return;
        boss.bar().removeAllPlayers();
        if (boss.entity().isAlive()) boss.entity().discard();
    }

    @SubscribeEvent
    public static void death(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Horror horror) || horror.level().isClientSide
                || !horror.getPersistentData().hasUUID(OWNER)) return;
        UUID owner = horror.getPersistentData().getUUID(OWNER);
        Boss boss = BOSSES.get(owner);
        if (boss == null || boss.entity() != horror) return;
        BOSSES.remove(owner);
        boss.bar().removeAllPlayers();
        ServerPlayer player = horror.getServer().getPlayerList().getPlayer(owner);
        if (player == null) return;
        Limbs.set(player, 0);
        int stage = data(player).getInt("nfStage");
        sound(player, SoundEvents.BEACON_DEACTIVATE, 0.6f);
        Net.tracking(player, Net.GORE, horror.getId() << 4 | 2);
        if (stage < 3) {
            chapter(player, stage + 1);
        } else if (stage == 3) {
            data(player).putInt("nfStage", 4);
            data(player).putInt("nfPeace", 400);
            Net.send(player, Net.PROGRESS, 4);
            Net.send(player, Net.NOTE, 4);
            player.serverLevel().setDayTime(500);
            say(player, "Світає. Вересівка вільна... Святкуй!", ChatFormatting.GOLD);
            sound(player, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1f);
        } else {
            data(player).putInt("nfStage", 6);
            Gear.remove(player, Gear.STORY);
            Net.send(player, Net.PROGRESS, 6);
            Net.send(player, Net.NOTE, 5);
            player.serverLevel().setDayTime(500);
            say(player, "Гібрида знищено. Ти переміг!", ChatFormatting.GOLD);
            sound(player, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.8f);
        }
    }

    /** A boss saved to disk after a crash would be an orphan, so it is not loaded again. */
    @SubscribeEvent
    public static void join(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && event.getEntity().getPersistentData().hasUUID(OWNER)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Net.send(player, Net.PROGRESS, data(player).getInt("nfStage"));
            say(player, "Nightfall: напишіть у чат «ад», щоб почати сюжет, або «меню» (клавіша H).", ChatFormatting.DARK_AQUA);
        }
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        removeBoss(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) {
        BOSSES.clear();
    }
}
