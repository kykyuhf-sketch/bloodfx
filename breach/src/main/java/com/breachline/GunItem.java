package com.breachline;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class GunItem extends Item {
    final float damage;
    final int delay, mag, reload, pellets;
    final double spread;
    final boolean auto, scope;

    GunItem(float damage, int delay, int mag, int reload, double spread, int pellets, boolean auto, boolean scope) {
        super(new Item.Properties().stacksTo(1));
        this.damage = damage;
        this.delay = delay;
        this.mag = mag;
        this.reload = reload;
        this.spread = spread;
        this.pellets = pellets;
        this.auto = auto;
        this.scope = scope;
    }

    int ammo(ItemStack stack) {
        return stack.getTag() != null && stack.getTag().contains("ammo") ? stack.getTag().getInt("ammo") : mag;
    }

    void fire(ServerPlayer player, ItemStack stack, boolean scoped) {
        if (player.isSpectator() || player.getCooldowns().isOnCooldown(this)) return;
        int left = ammo(stack);
        if (left <= 0) {
            reload(player, stack);
            return;
        }
        stack.getOrCreateTag().putInt("ammo", left - 1);
        player.getCooldowns().addCooldown(this, delay);
        double s = scope && scoped ? 0.001 : spread;
        Shooting.shoot(player, player.getViewVector(1f), this, damage, s);
        player.displayClientMessage(Component.literal((left - 1) + " / " + mag), true);
    }

    void reload(Player player, ItemStack stack) {
        if (player.getCooldowns().isOnCooldown(this) || ammo(stack) >= mag) return;
        stack.getOrCreateTag().putInt("ammo", mag);
        player.getCooldowns().addCooldown(this, reload);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                BreachLine.RELOAD.get(), SoundSource.PLAYERS, 1f, 1f);
        stack.getOrCreateTag().putLong("reloadEnd", player.level().getGameTime() + reload);
        player.displayClientMessage(Component.literal("Перезарядка..."), true);
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return ammo(stack) < mag;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(13f * ammo(stack) / mag);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0xFFC040;
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || oldStack.getItem() != newStack.getItem();
    }
}
