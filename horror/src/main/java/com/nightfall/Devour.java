package com.nightfall;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** The last thing the torn-off head sees: the monster eating what is left of the body. */
@Mod.EventBusSubscriber(modid = Nightfall.ID, value = Dist.CLIENT)
public final class Devour {
    private static final int LENGTH = 140, BITE = 28;
    private static final String[] ORGANS = {"heart", "liver", "gut"};
    private static int left, face;

    static void start(int monster) {
        face = monster;
        left = LENGTH;
    }

    static boolean playing() {
        return left > 0;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || left <= 0 || mc.isPaused()) return;
        if (mc.screen != null && !(mc.screen instanceof PauseScreen)) mc.setScreen(null);
        int time = LENGTH - left;
        if (ClientConfig.GORE.get() && time % BITE == BITE / 2)
            mc.getSoundManager().play(SimpleSoundInstance.forUI(Nightfall.CHEW.get(), 0.9f + (time % 3) * 0.08f, 0.9f));
        left--;
    }

    private static ResourceLocation gore(String name) {
        return new ResourceLocation(Nightfall.ID, "textures/gore/" + name + ".png");
    }

    @SubscribeEvent
    public static void overlay(RenderGuiEvent.Post event) {
        if (left <= 0) return;
        GuiGraphics g = event.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight();
        float time = LENGTH - left + event.getPartialTick();
        g.fill(0, 0, w, h, 0xFF050203);
        if (!ClientConfig.GORE.get()) return; // just darkness

        int bw = (int) (Math.min(w * 0.9f, h * 1.6f)), bh = bw / 2;
        int bx = (w - bw) / 2, by = h - bh - 6;
        g.blit(gore("body"), bx, by, bw, bh, 0, 0, 128, 64, 128, 64);

        // the head goes down into the wound and comes back up chewing
        float phase = (time % BITE) / BITE;
        float down = phase < 0.45f ? (float) Math.sin(phase / 0.45f * Math.PI) : 0;
        float chew = phase >= 0.45f ? (float) Math.sin(time * 1.9f) * 3 : 0;
        int size = (int) (h * 0.52f);
        int fx = bx + bw * 60 / 128 - size / 2 + (int) chew;
        int fy = (int) (h * 0.04f + down * (by + bh * 0.4f - size * 0.8f - h * 0.04f));
        g.blit(ClientStory.faceTexture(face), fx, fy, size, size, 0, 0, 64, 64, 64, 64);

        if (phase >= 0.22f && phase < 0.85f) {
            float lift = Math.min(1f, (phase - 0.22f) / 0.3f);
            String organ = ORGANS[(int) (time / BITE) % ORGANS.length];
            int os = h / 7;
            int ox = bx + bw * 60 / 128 - os / 2;
            int oy = (int) (by + bh * 0.45f + lift * (fy + size * 0.72f - by - bh * 0.45f));
            g.blit(gore(organ), ox, oy, os, os, 0, 0, 16, 16, 16, 16);
            for (int i = 1; i < 6; i++) {
                int dy = (int) (oy + os + ((time * 9 + i * 31) % (h / 4f)));
                g.fill(ox + i * os / 6, dy, ox + i * os / 6 + 2, dy + 7, 0xFF8A0610);
            }
        }

        // blood running down the eyes
        for (int i = 0; i < 28; i++) {
            int x = (i * 149 + 37) % Math.max(1, w);
            int length = (int) Math.max(0, (time - i * 4) * (0.5f + (i % 5) * 0.2f));
            g.fill(x, 0, x + 2 + i % 4, Math.min(h * 2 / 3, length), 0xC0700008);
        }
        int dark = (int) Math.max(0, (time - (LENGTH - 30)) / 30f * 255);
        if (dark > 0) g.fill(0, 0, w, h, Math.min(255, dark) << 24);
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        left = 0;
    }
}
