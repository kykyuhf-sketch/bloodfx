package com.nightfall;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RenderArmEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;
import java.util.HashMap;
import java.util.Map;

/** Missing limbs, the Enter struggle and the night HUD on the player's screen. */
@Mod.EventBusSubscriber(modid = Nightfall.ID, value = Dist.CLIENT)
public final class ClientBody {
    private static final Map<Integer, Integer> LIMBS = new HashMap<>();
    static int presses = -1, night = -1;

    static void limbs(int value) {
        LIMBS.put(value >> 4, value & 15);
    }

    private static int mask(Player player) {
        return player == null ? 0 : LIMBS.getOrDefault(player.getId(), 0);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        for (AbstractClientPlayer player : mc.level.players()) {
            if ((mask(player) & Limbs.LEGS) == Limbs.LEGS) player.setForcedPose(Pose.SWIMMING);
            else if (LIMBS.containsKey(player.getId()) && player.getForcedPose() == Pose.SWIMMING) player.setForcedPose(null);
        }
    }

    @SubscribeEvent
    public static void key(InputEvent.Key event) {
        if (presses < 0 || event.getAction() != InputConstants.PRESS || Minecraft.getInstance().screen != null) return;
        if (event.getKey() == GLFW.GLFW_KEY_ENTER || event.getKey() == GLFW.GLFW_KEY_KP_ENTER) Net.press();
    }

    @SubscribeEvent
    public static void movement(MovementInputUpdateEvent event) {
        var input = event.getInput();
        if (presses >= 0 || Devour.playing()) {
            input.forwardImpulse = 0;
            input.leftImpulse = 0;
            input.jumping = false;
        } else if ((mask(event.getEntity()) & Limbs.LEGS) != 0) {
            input.jumping = false;
        }
    }

    @SubscribeEvent
    public static void model(RenderLivingEvent.Pre<?, ?> event) {
        if (!(event.getEntity() instanceof Player player) || !(event.getRenderer().getModel() instanceof PlayerModel<?> model)) return;
        int mask = mask(player);
        if ((mask & Limbs.RIGHT_ARM) != 0) model.rightArm.visible = model.rightSleeve.visible = false;
        if ((mask & Limbs.LEFT_ARM) != 0) model.leftArm.visible = model.leftSleeve.visible = false;
        if ((mask & Limbs.RIGHT_LEG) != 0) model.rightLeg.visible = model.rightPants.visible = false;
        if ((mask & Limbs.LEFT_LEG) != 0) model.leftLeg.visible = model.leftPants.visible = false;
    }

    @SubscribeEvent
    public static void arm(RenderArmEvent event) {
        int bit = event.getArm() == HumanoidArm.RIGHT ? Limbs.RIGHT_ARM : Limbs.LEFT_ARM;
        if ((mask(event.getPlayer()) & bit) != 0) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void hand(RenderHandEvent event) {
        if (event.getHand() == InteractionHand.OFF_HAND && (mask(Minecraft.getInstance().player) & Limbs.LEFT_ARM) != 0)
            event.setCanceled(true);
    }

    @SubscribeEvent
    public static void hud(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        GuiGraphics g = event.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight();
        if (night >= 0) {
            int power = night & 255, hour = night >> 8 & 15;
            g.drawString(mc.font, "0" + hour + ":00", 8, 8, 0xFFFFFF);
            g.drawString(mc.font, "Енергія: " + power + "%", 8, 20, power > 25 ? 0x66FF66 : 0xFF5555);
            g.drawString(mc.font, "Ліві двері: " + ((night & 1 << 12) != 0 ? "зачинені" : "відчинені"), 8, 32, 0xCCCCCC);
            g.drawString(mc.font, "Праві двері: " + ((night & 1 << 13) != 0 ? "зачинені" : "відчинені"), 8, 44, 0xCCCCCC);
        }
        int mask = mask(mc.player);
        if (mask != 0) {
            StringBuilder lost = new StringBuilder("Відірвано:");
            if ((mask & Limbs.RIGHT_ARM) != 0) lost.append(" права рука");
            if ((mask & Limbs.LEFT_ARM) != 0) lost.append(" ліва рука");
            if ((mask & Limbs.RIGHT_LEG) != 0) lost.append(" права нога");
            if ((mask & Limbs.LEFT_LEG) != 0) lost.append(" ліва нога");
            g.drawString(mc.font, lost.toString(), 8, h - 14, 0xFF5555);
        }
        if (presses >= 0) {
            g.drawCenteredString(mc.font, "ТИСНИ ENTER!  " + presses + " / " + Grab.PRESSES, w / 2, h / 2 + 30, 0xFF3333);
            g.fill(w / 2 - 76, h / 2 + 44, w / 2 + 76, h / 2 + 54, 0xC0000000);
            g.fill(w / 2 - 75, h / 2 + 45, w / 2 - 75 + 150 * presses / Grab.PRESSES, h / 2 + 53, 0xFFCC2222);
        }
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        LIMBS.clear();
        presses = -1;
        night = -1;
    }
}
