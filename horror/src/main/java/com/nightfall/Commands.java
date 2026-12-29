package com.nightfall;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import static net.minecraft.commands.Commands.literal;

/** /nightfall commands and the clickable buttons in chat that run them. */
@Mod.EventBusSubscriber(modid = Nightfall.ID)
public final class Commands {
    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(literal("nightfall")
            .then(literal("start").executes(c -> {
                Story.start(c.getSource().getPlayerOrException());
                return 1;
            }))
            .then(literal("night").executes(c -> {
                Night.start(c.getSource().getPlayerOrException());
                return 1;
            }))
            .then(literal("stop").executes(c -> {
                Story.stop(c.getSource().getPlayerOrException());
                return 1;
            }))
            .then(literal("menu").executes(c -> {
                Story.menu(c.getSource().getPlayerOrException());
                return 1;
            })));
    }

    private static MutableComponent button(String text, String command, ChatFormatting color) {
        return Component.literal("[" + text + "]").withStyle(style -> style.withColor(color).withBold(true)
            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command)));
    }

    static void buttons(ServerPlayer player) {
        player.sendSystemMessage(button("ПОЧАТИ СЮЖЕТ", "/nightfall start", ChatFormatting.AQUA)
            .append(" ").append(button("ПЕРЕЖИТИ НІЧ", "/nightfall night", ChatFormatting.RED))
            .append(" ").append(button("МЕНЮ", "/nightfall menu", ChatFormatting.YELLOW)));
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) buttons(player);
    }
}
