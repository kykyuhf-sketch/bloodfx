package com.nightfall;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import java.util.Optional;

/** Server to client messages: jump scare, note, story progress, open menu. */
final class Net {
    static final int SCARE = 0, NOTE = 1, PROGRESS = 2, MENU = 3;

    record Msg(int type, int value) {
    }

    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
        new ResourceLocation(Nightfall.ID, "main"), () -> "1", "1"::equals, "1"::equals);

    static void register() {
        CHANNEL.registerMessage(0, Msg.class,
            (Msg m, FriendlyByteBuf buf) -> {
                buf.writeVarInt(m.type());
                buf.writeVarInt(m.value());
            },
            buf -> new Msg(buf.readVarInt(), buf.readVarInt()),
            (msg, context) -> {
                context.get().enqueueWork(() ->
                    DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientStory.receive(msg.type(), msg.value())));
                context.get().setPacketHandled(true);
            },
            Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    static void send(ServerPlayer player, int type, int value) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Msg(type, value));
    }
}
