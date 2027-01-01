package com.coalclans;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;

final class Net {
    static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
        new ResourceLocation(CoalClans.ID, "main"), () -> "1", "1"::equals, "1"::equals);

    record Press(int action, int value) {}

    static void register() {
        CHANNEL.registerMessage(0, Press.class,
            (Press m, FriendlyByteBuf buf) -> { buf.writeByte(m.action()); buf.writeByte(m.value()); },
            buf -> new Press(buf.readByte(), buf.readUnsignedByte()),
            (m, context) -> {
                ServerPlayer player = context.get().getSender();
                context.get().enqueueWork(() -> {
                    if (player != null) Battle.action(player, m.action(), m.value());
                });
                context.get().setPacketHandled(true);
            },
            Optional.of(NetworkDirection.PLAY_TO_SERVER));
    }

    private Net() {}
}
