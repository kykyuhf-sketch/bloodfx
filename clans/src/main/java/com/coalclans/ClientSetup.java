package com.coalclans;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.SwordItem;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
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
            event.registerEntityRenderer(CoalClans.MERCHANT.get(), MerchantRenderer::new);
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
            Blood.tick();
            while (MENU.consumeClick()) openMenu();
        }

        @SubscribeEvent
        public static void world(RenderLevelStageEvent event) {
            if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
                Blood.render(event.getPoseStack(), event.getCamera().getPosition(), event.getPartialTick());
            }
        }

        /** під час битви гравець виглядає як стікмен свого війська */
        @SubscribeEvent
        public static void player(RenderPlayerEvent.Pre event) {
            Player p = event.getEntity();
            if (!Blood.FIGHTERS.contains(p.getUUID()) || p.isSpectator() || p.isInvisible()) return;
            event.setCanceled(true);
            float partial = event.getPartialTick();
            var held = p.getMainHandItem().getItem();
            Kind weapon = held instanceof BowItem ? Kind.BOW : held instanceof SwordItem ? Kind.SWORD
                : held instanceof PickaxeItem || held instanceof AxeItem ? Kind.MINER : null;
            float swing = p.getAttackAnim(partial);
            if (weapon == Kind.BOW) swing = p.isUsingItem() ? Math.min(.5f, p.getTicksUsingItem() / 40f) : 0;
            PoseStack pose = event.getPoseStack();
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, p.yBodyRotO, p.yBodyRot) - 90));
            pose.scale(.85f / 30f, .85f / 30f, .85f / 30f);
            Brush b = new Brush(pose, event.getMultiBufferSource(), event.getPackedLight());
            if (p.hurtTime > 0) b.overlay = OverlayTexture.pack(OverlayTexture.u(0.8f), OverlayTexture.v(false));
            StickmanRenderer.figure(b, Kind.SWORD, weapon, 0x15191D, 0, p.tickCount + partial,
                p.walkAnimation.speed(partial) > 0.08f, p.walkAnimation.position(partial) * 1.3f, swing);
            // синя пов'язка, щоб вирізнятися серед своїх
            b.cube(2, 55, 0, 15.5f, 3.5f, 15.5f, 0x3A86D8);
            if (p.getOffhandItem().getItem() instanceof ShieldItem) {
                b.push();
                b.move(13, 34, -8);
                b.turn(-Mth.HALF_PI);
                b.shield(0x2C4F70);
                b.pop();
            }
            pose.popPose();
        }
    }

    static void openMenu() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen == null && mc.player != null) mc.setScreen(new WarScreen());
    }

    private ClientSetup() {}
}
