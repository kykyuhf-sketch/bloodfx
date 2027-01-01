package com.coalclans;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;

final class Net {
    static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
        new ResourceLocation(CoalClans.ID, "main"), () -> "1", "1"::equals, "1"::equals);

    record Press(int action, int value) {}

    /** нова битва або /clans stop: клієнт прибирає кров і уламки */
    record Reset() {}

    static void reset(ServerPlayer player) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Reset());
    }

    static void register() {
        CHANNEL.registerMessage(1, Reset.class,
            (Reset m, FriendlyByteBuf buf) -> {},
            buf -> new Reset(),
            (m, context) -> {
                context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> Blood::reset));
                context.get().setPacketHandled(true);
            },
            Optional.of(NetworkDirection.PLAY_TO_CLIENT));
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
