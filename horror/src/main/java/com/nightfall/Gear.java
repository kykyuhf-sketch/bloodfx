package com.nightfall;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;

/** Equipment lent for the fights. It is marked, and taken back afterwards. */
final class Gear {
    static final String STORY = "nightfallStory", NIGHT = "nightfall";

    /** Level 1..4: each fight gets better armor and weapons. */
    static void give(ServerPlayer player, int level, String tag) {
        remove(player, tag);
        Item[] armor = switch (level) {
            case 1 -> new Item[] {Items.CHAINMAIL_HELMET, Items.CHAINMAIL_CHESTPLATE, Items.CHAINMAIL_LEGGINGS, Items.CHAINMAIL_BOOTS};
            case 2 -> new Item[] {Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS};
            case 3 -> new Item[] {Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS};
            default -> new Item[] {Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS};
        };
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        for (int i = 0; i < 4; i++) {
            ItemStack piece = mark(new ItemStack(armor[i]), tag);
            // never replaces the player's own armor
            if (player.getItemBySlot(slots[i]).isEmpty()) player.setItemSlot(slots[i], piece);
            else add(player, piece);
        }
        ItemStack sword = mark(new ItemStack(level == 1 ? Items.IRON_SWORD : level < 4 ? Items.DIAMOND_SWORD : Items.NETHERITE_SWORD), tag);
        sword.setHoverName(Component.literal("Клинок світанку").withStyle(ChatFormatting.GOLD));
        if (level >= 3) sword.enchant(Enchantments.SHARPNESS, level);
        add(player, sword);
        if (level >= 2) {
            ItemStack bow = mark(new ItemStack(Items.BOW), tag);
            bow.enchant(Enchantments.INFINITY_ARROWS, 1);
            add(player, bow);
            add(player, mark(new ItemStack(Items.ARROW, 1), tag));
        }
        add(player, mark(new ItemStack(Items.GOLDEN_APPLE, level * 2), tag));
    }

    private static ItemStack mark(ItemStack stack, String tag) {
        stack.getOrCreateTag().putBoolean(tag, true);
        return stack;
    }

    private static void add(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack)) player.drop(stack, false);
    }

    static void remove(ServerPlayer player, String tag) {
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.getTag() != null && stack.getTag().getBoolean(tag)) inventory.setItem(i, ItemStack.EMPTY);
        }
    }
}
