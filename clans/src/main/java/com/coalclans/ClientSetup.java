package com.coalclans;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.event.RenderHandEvent;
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

        /** від першої особи: рука стікмана з мечем, луком або порожня */
        @SubscribeEvent
        public static void hand(RenderHandEvent event) {
            Minecraft mc = Minecraft.getInstance();
            Player p = mc.player;
            if (p == null || !Blood.FIGHTERS.contains(p.getUUID()) || p.isInvisible()) return;
            ItemStack stack = event.getItemStack();
            if (stack.getItem() instanceof ShieldItem) {
                event.setCanceled(true);
                shieldHand(event, p);
                return;
            }
            if (event.getHand() != InteractionHand.MAIN_HAND) return;
            boolean bow = stack.getItem() instanceof BowItem, sword = stack.getItem() instanceof SwordItem;
            if (!bow && !sword && !stack.isEmpty()) return;
            event.setCanceled(true);
            float swing = Mth.sin(Mth.sqrt(event.getSwingProgress()) * Mth.PI);
            float pull = bow && p.isUsingItem() ? Math.min(1, (p.getTicksUsingItem() + event.getPartialTick()) / 20f) : 0;
            PoseStack pose = event.getPoseStack();
            pose.pushPose();
            pose.translate(0.46 - 0.3 * swing - 0.2 * pull, -0.46 - 0.6 * event.getEquipProgress() + 0.08 * swing + 0.1 * pull,
                -0.85 - 0.15 * swing);
            pose.mulPose(Axis.XP.rotationDegrees(-55 * swing));
            pose.mulPose(Axis.YP.rotationDegrees(bow ? 96 : 104));
            pose.scale(1 / 70f, 1 / 70f, 1 / 70f);
            Brush b = new Brush(pose, event.getMultiBufferSource(), event.getPackedLight());
            int skin = 0x15191D;
            b.bone(-30, -26, 14, -13, -15, 6, 6, skin);
            b.bone(-13, -15, 6, 2, -2, 0, 5.4f, skin);
            b.ball(2, -2, 0, 4.2f, skin);
            b.push();
            b.move(2, -2, 0);
            if (sword) {
                b.turn(1.15f);
                b.weapon(Kind.SWORD);
            } else if (bow) {
                b.weapon(Kind.BOW);
                float back = 1 - 22 * pull;
                b.bone(1, 18, 0, back, 0, 0, .7f, 0xEEEEEE);
                b.bone(back, 0, 0, 1, -18, 0, .7f, 0xEEEEEE);
                if (pull > 0) {
                    b.push();
                    b.move(back + 34, 0, 0);
                    b.spin(Mth.PI);
                    b.arrow(34);
                    b.pop();
                }
            }
            b.pop();
            pose.popPose();
        }

        /** щит мода в руці: під час блоку піднімається ближче до центру */
        private static void shieldHand(RenderHandEvent event, Player p) {
            HumanoidArm arm = event.getHand() == InteractionHand.MAIN_HAND ? p.getMainArm() : p.getMainArm().getOpposite();
            float side = arm == HumanoidArm.RIGHT ? 1 : -1;
            boolean block = p.isUsingItem() && p.getUsedItemHand() == event.getHand();
            PoseStack pose = event.getPoseStack();
            pose.pushPose();
            pose.translate(side * (block ? 0.3 : 0.62), (block ? -0.24 : -0.46) - 0.6 * event.getEquipProgress(), block ? -0.75 : -0.9);
            pose.scale(1 / 50f, 1 / 50f, 1 / 50f);
            Brush b = new Brush(pose, event.getMultiBufferSource(), event.getPackedLight());
            b.bone(side * 16, -30, 12, 0, -3, -3, 5.4f, 0x15191D);
            b.ball(0, -3, -3, 4.2f, 0x15191D);
            b.spin(-side * (block ? 0.15f : 0.5f));
            b.roll(Mth.HALF_PI);
            b.shield(0x2C4F70);
            pose.popPose();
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
