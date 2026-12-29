package com.nightfall;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Heartbeat that gets faster the closer a monster is. */
@Mod.EventBusSubscriber(modid = Nightfall.ID, value = Dist.CLIENT)
public final class Fear {
    private static int wait;

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.level == null || mc.player == null || mc.isPaused()) return;
        if (--wait > 0) return;
        double nearest = 20;
        for (Horror h : mc.level.getEntitiesOfClass(Horror.class, mc.player.getBoundingBox().inflate(20)))
            if (h.isAlive()) nearest = Math.min(nearest, h.distanceTo(mc.player));
        if (nearest >= 20) {
            wait = 10;
            return;
        }
        wait = 10 + (int) (nearest * 1.5);
        mc.getSoundManager().play(SimpleSoundInstance.forUI(Nightfall.HEARTBEAT.get(), 1f, (float) (1.0 - nearest / 30)));
    }
}
