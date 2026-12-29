package com.nightfall;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** The Stalker holds a player: 15 presses of Enter set them free, otherwise a limb is torn off. */
@Mod.EventBusSubscriber(modid = Nightfall.ID)
public final class Grab {
    static final int PRESSES = 15;
    private static final int TIME = 160;

    private static final class Hold {
        final Stalker stalker;
        int presses, ticks, devour;
        long lastPress;

        Hold(Stalker stalker) {
            this.stalker = stalker;
        }
    }

    private static final Map<UUID, Hold> HOLDS = new HashMap<>();

    static boolean holds(ServerPlayer player) {
        return HOLDS.containsKey(player.getUUID());
    }

    static boolean start(Stalker stalker, ServerPlayer player) {
        if (player.isCreative() || player.isSpectator() || !player.isAlive() || holds(player) || stalker.stunned()
                || HOLDS.values().stream().anyMatch(h -> h.stalker == stalker)) return false;
        HOLDS.put(player.getUUID(), new Hold(stalker));
        player.stopRiding();
        stalker.setNoAi(true);
        Net.send(player, Net.SCARE, stalker instanceof Hybrid ? 3 : 2);
        Net.send(player, Net.GRAB, 0);
        return true;
    }

    static void press(ServerPlayer player) {
        Hold hold = HOLDS.get(player.getUUID());
        if (hold == null || hold.devour > 0 || hold.lastPress == player.level().getGameTime()) return;
        hold.lastPress = player.level().getGameTime();
        Net.send(player, Net.GRAB, ++hold.presses);
        player.playNotifySound(SoundEvents.PLAYER_ATTACK_WEAK, SoundSource.PLAYERS, 1f, 0.8f + hold.presses * 0.04f);
        if (hold.presses >= PRESSES) {
            release(player, hold);
            Vec3 away = hold.stalker.position().subtract(player.position()).normalize().scale(0.8);
            hold.stalker.stun(100);
            hold.stalker.setDeltaMovement(away.x, 0.3, away.z);
        }
    }

    private static void release(ServerPlayer player, Hold hold) {
        HOLDS.remove(player.getUUID());
        if (hold.devour > 0) player.setInvulnerable(false);
        if (!hold.stalker.stunned()) hold.stalker.setNoAi(false);
        Net.send(player, Net.GRAB, -1);
    }

    static void cancel(ServerPlayer player) {
        Hold hold = HOLDS.get(player.getUUID());
        if (hold != null) release(player, hold);
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        Hold hold = HOLDS.get(player.getUUID());
        if (hold == null) return;
        Stalker stalker = hold.stalker;
        if (!player.isAlive() || !stalker.isAlive() || stalker.level() != player.level() || stalker.distanceToSqr(player) > 64) {
            release(player, hold);
            return;
        }
        // the monster looms right in front of the face
        Vec3 look = Vec3.directionFromRotation(0, player.getYRot());
        Vec3 at = player.position().add(look.scale(1.1));
        float yaw = player.getYRot() + 180;
        stalker.moveTo(at.x, player.getY(), at.z, yaw, 20);
        stalker.setYHeadRot(yaw);
        stalker.setYBodyRot(yaw);
        player.setDeltaMovement(Vec3.ZERO);
        if (hold.devour > 0) {
            if (--hold.devour == 0) {
                hold.devour = 0;
                player.setInvulnerable(false);
                release(player, hold);
                player.hurt(player.damageSources().mobAttack(stalker), 1000f);
            }
            return;
        }
        if (++hold.ticks < TIME) return;
        player.serverLevel().sendParticles(new DustParticleOptions(new Vector3f(0.45f, 0.01f, 0.01f), 1.8f),
            player.getX(), player.getY() + 0.9, player.getZ(), 160, 0.35, 0.5, 0.35, 0.05);
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR,
            SoundSource.HOSTILE, 0.8f, 1.6f);
        // two limbs gone already: this time it takes the head
        if (Integer.bitCount(Limbs.mask(player)) >= 2) {
            hold.devour = 190;
            player.setInvulnerable(true);
            Net.send(player, Net.GRAB, -1);
            Net.send(player, Net.CUTSCENE, stalker instanceof Hybrid ? 3 : 2);
            Net.tracking(player, Net.GORE, player.getId() << 4 | 1);
            return;
        }
        release(player, hold);
        stalker.stun(60);
        int torn = Limbs.tear(player);
        // kinds 4..7 name the limb, so the right one falls to the floor
        Net.tracking(player, Net.GORE, player.getId() << 4 | 4 + Integer.numberOfTrailingZeros(torn));
        player.hurt(player.damageSources().mobAttack(stalker), 5f);
    }

    @SubscribeEvent
    public static void death(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) cancel(player);
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) cancel(player);
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) {
        HOLDS.clear();
    }
}
