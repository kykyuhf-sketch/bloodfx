package com.nightfall;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Client side of the story: jump scares, notes and the menu. */
@Mod.EventBusSubscriber(modid = Nightfall.ID, value = Dist.CLIENT)
public final class ClientStory {
    static final String[] IDS = {"crawler", "wraith", "stalker", "hybrid"};
    private static final int SCARE_TICKS = 24;

    static int stage;
    private static int scare, face, note = -1;
    private static boolean menu;

    static void receive(int type, int value) {
        Minecraft mc = Minecraft.getInstance();
        if (type == Net.PROGRESS) stage = value;
        else if (type == Net.NOTE) note = value;
        else if (type == Net.MENU) menu = true;
        else if (type == Net.LIMBS) ClientBody.limbs(value);
        else if (type == Net.GRAB) ClientBody.presses = value;
        else if (type == Net.NIGHT) ClientBody.night = value;
        else if (type == Net.GORE) ClientGore.spawn(value >> 4, value & 15);
        else if (type == Net.CUTSCENE) Devour.start(value);
        else if (type == Net.SCARE && ClientConfig.SCREAMERS.get() && value >= 0 && value < IDS.length) {
            face = value;
            scare = SCARE_TICKS;
            mc.setScreen(null);
            mc.getSoundManager().play(SimpleSoundInstance.forUI(Nightfall.SCREAM.get(), 1f, 0.8f));
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.player == null) return;
        if (scare > 0) {
            scare--;
            return;
        }
        // screens wait until the scare and the chat box are gone
        if (mc.screen != null) return;
        if (note >= 0) {
            mc.setScreen(new NoteScreen(note));
            note = -1;
        } else if (menu || ClientSetup.MENU_KEY.consumeClick()) {
            menu = false;
            mc.setScreen(new MenuScreen());
        }
    }

    @SubscribeEvent
    public static void overlay(RenderGuiEvent.Post event) {
        if (scare <= 0) return;
        GuiGraphics g = event.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight();
        float time = SCARE_TICKS - scare + event.getPartialTick();
        int size = (int) (h * (0.9f + Math.min(time, 6) * 0.09f));
        int shakeX = (int) (Math.sin(time * 7.3) * 7), shakeY = (int) (Math.cos(time * 9.1) * 7);
        g.fill(0, 0, w, h, 0xF0000000);
        g.blit(faceTexture(face), (w - size) / 2 + shakeX, (h - size) / 2 + shakeY, size, size, 0, 0, 64, 64, 64, 64);
    }

    static ResourceLocation faceTexture(int index) {
        return new ResourceLocation(Nightfall.ID, "textures/gui/face_" + IDS[index] + ".png");
    }

    @SubscribeEvent
    public static void logout(net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
        stage = 0;
        scare = 0;
        note = -1;
        menu = false;
    }
}
