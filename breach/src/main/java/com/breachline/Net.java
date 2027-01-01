package com.breachline;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

final class Net {
    static final int FIRE = 0, SCOPED_FIRE = 1, RELOAD = 2, BUY = 3, SKIN = 4, GLOVE = 5;

    record Action(int type, int arg) {
    }

    static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(BreachLine.ID, "main"), () -> "1", "1"::equals, "1"::equals);

    static void register() {
        CHANNEL.registerMessage(0, Action.class,
                (message, buffer) -> {
                    buffer.writeByte(message.type());
                    buffer.writeByte(message.arg());
                },
                buffer -> new Action(buffer.readByte(), buffer.readByte()),
                (message, context) -> {
                    context.get().enqueueWork(() -> {
                        ServerPlayer player = context.get().getSender();
                        if (player == null) return;
                        if (message.type() == BUY) {
                            Match.buy(player, message.arg());
                            return;
                        }
                        if (message.type() == SKIN || message.type() == GLOVE) {
                            if (message.arg() < 0 || message.arg() > 3) return;
                            player.getPersistentData().putInt(message.type() == SKIN ? "breach_skin" : "breach_glove", message.arg());
                            Match.style(player);
                            return;
                        }
                        ItemStack stack = player.getMainHandItem();
                        if (!(stack.getItem() instanceof GunItem gun)) return;
                        if (message.type() == RELOAD) gun.reload(player, stack);
                        else gun.fire(player, stack, message.type() == SCOPED_FIRE);
                    });
                    context.get().setPacketHandled(true);
                });
    }
}
