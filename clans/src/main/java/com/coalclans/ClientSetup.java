package com.coalclans;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

final class ClientSetup {
    static final KeyMapping MENU = new KeyMapping("key.coalclans.menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, "key.categories.coalclans");

    @Mod.EventBusSubscriber(modid = CoalClans.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    static final class ModBus {
        @SubscribeEvent
        public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(CoalClans.STICKMAN.get(), StickmanRenderer::new);
            event.registerEntityRenderer(CoalClans.STATUE.get(), StatueRenderer::new);
        }

        @SubscribeEvent
        public static void keys(RegisterKeyMappingsEvent event) {
            event.register(MENU);
        }
    }

    @Mod.EventBusSubscriber(modid = CoalClans.ID, value = Dist.CLIENT)
    static final class ForgeBus {
        @SubscribeEvent
        public static void tick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.getInstance();
            while (MENU.consumeClick()) {
                if (mc.screen == null && mc.player != null) mc.setScreen(new WarScreen());
            }
        }
    }

    private ClientSetup() {}
}
