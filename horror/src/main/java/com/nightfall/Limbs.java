package com.nightfall;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerWakeUpEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Which limbs a player has lost, and what that does to them. */
@Mod.EventBusSubscriber(modid = Nightfall.ID)
public final class Limbs {
    static final int RIGHT_ARM = 1, LEFT_ARM = 2, RIGHT_LEG = 4, LEFT_LEG = 8;
    static final int LEGS = RIGHT_LEG | LEFT_LEG;
    private static final UUID SPEED = UUID.fromString("6b9a2f0e-4a53-4a53-9a5e-0d6f1b7c2a11");
    private static final UUID DAMAGE = UUID.fromString("6b9a2f0e-4a53-4a53-9a5e-0d6f1b7c2a12");

    static int mask(Player player) {
        return Story.data(player).getInt("nfLimbs");
    }

    /** Tears off a random remaining limb and returns it, or 0 when there was nothing left. */
    static int tear(ServerPlayer player) {
        int mask = mask(player);
        List<Integer> left = new ArrayList<>();
        for (int bit = 1; bit <= 8; bit <<= 1)
            if ((mask & bit) == 0) left.add(bit);
        if (left.isEmpty()) return 0;
        int bit = left.get(player.getRandom().nextInt(left.size()));
        set(player, mask | bit);
        if (bit == LEFT_ARM) {
            ItemStack held = player.getItemInHand(InteractionHand.OFF_HAND);
            if (!held.isEmpty()) {
                player.drop(held.copy(), false);
                player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            }
        }
        return bit;
    }

    static void set(ServerPlayer player, int mask) {
        CompoundTag data = Story.data(player);
        data.putInt("nfLimbs", mask);
        apply(player);
        Net.tracking(player, Net.LIMBS, player.getId() << 4 | mask);
    }

    private static void modifier(Player player, Attribute attribute, UUID id, double amount) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) return;
        AttributeModifier old = instance.getModifier(id);
        if (old != null && old.getAmount() == amount) return;
        instance.removeModifier(id);
        if (amount != 0)
            instance.addTransientModifier(new AttributeModifier(id, "nightfall", amount, AttributeModifier.Operation.MULTIPLY_TOTAL));
    }

    private static void apply(ServerPlayer player) {
        int mask = mask(player);
        int legs = Integer.bitCount(mask & LEGS), arms = Integer.bitCount(mask & ~LEGS);
        // without both legs the crawling pose slows the player down by itself
        modifier(player, Attributes.MOVEMENT_SPEED, SPEED, legs == 1 ? -0.4 : legs == 2 ? -0.15 : 0);
        modifier(player, Attributes.ATTACK_DAMAGE, DAMAGE, -0.3 * arms);
        if (legs == 2) player.setForcedPose(Pose.SWIMMING);
        else if (player.getForcedPose() == Pose.SWIMMING) player.setForcedPose(null);
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.START && event.player instanceof ServerPlayer player) apply(player);
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) set(player, mask(player));
    }

    @SubscribeEvent
    public static void tracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer target && event.getEntity() instanceof ServerPlayer watcher)
            Net.send(watcher, Net.LIMBS, target.getId() << 4 | mask(target));
    }

    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) set(player, 0);
    }

    @SubscribeEvent
    public static void wake(PlayerWakeUpEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && mask(player) != 0) set(player, 0);
    }
}
