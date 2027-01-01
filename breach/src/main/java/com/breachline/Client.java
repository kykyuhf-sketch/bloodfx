package com.breachline;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.registries.RegistryObject;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ComputeFovModifierEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid = BreachLine.ID, value = Dist.CLIENT)
public final class Client {
    static final KeyMapping RELOAD = new KeyMapping("key.breachline.reload",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, "key.categories.breachline");
    static final KeyMapping SHOP = new KeyMapping("key.breachline.shop",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, "key.categories.breachline");
    private static boolean wasDown;
    private static long lastShot;

    private static GunItem held() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.player.getMainHandItem().getItem() instanceof GunItem gun ? gun : null;
    }

    private static boolean scoped() {
        GunItem gun = held();
        return gun != null && gun.scope && Minecraft.getInstance().options.keyUse.isDown();
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        GunItem gun = held();
        boolean down = mc.screen == null && mc.options.keyAttack.isDown();
        while (RELOAD.consumeClick())
            if (gun != null) Net.CHANNEL.sendToServer(new Net.Action(Net.RELOAD, 0));
        if (gun != null && down && (gun.auto || !wasDown) && !mc.player.getCooldowns().isOnCooldown(gun)) {
            Net.CHANNEL.sendToServer(new Net.Action(scoped() ? Net.SCOPED_FIRE : Net.FIRE, 0));
            if (mc.player.getMainHandItem().getOrCreateTag().getInt("ammo") > 0
                    || !mc.player.getMainHandItem().getOrCreateTag().contains("ammo")) lastShot = mc.level.getGameTime();
            // віддача
            mc.player.setXRot(mc.player.getXRot() - (gun.scope || gun.pellets > 1 ? 3.5f : 0.7f));
        }
        wasDown = down;
        while (SHOP.consumeClick())
            if (mc.screen == null && mc.player != null) mc.setScreen(new ShopScreen());
    }

    /** Ліва кнопка зі зброєю стріляє, а не б'є і не ламає блоки. */
    @SubscribeEvent
    public static void click(InputEvent.InteractionKeyMappingTriggered event) {
        if (event.isAttack() && held() != null) {
            event.setSwingHand(false);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void fov(ComputeFovModifierEvent event) {
        if (scoped()) event.setNewFovModifier(0.2f);
    }

    /** Віддача та анімація перезарядки від першої особи. */
    @SubscribeEvent
    public static void hand(RenderHandEvent event) {
        Minecraft mc = Minecraft.getInstance();
        ItemStack stack = event.getItemStack();
        if (event.getHand() != InteractionHand.MAIN_HAND || mc.level == null
                || !(stack.getItem() instanceof GunItem gun)) return;
        PoseStack pose = event.getPoseStack();
        float now = mc.level.getGameTime() + event.getPartialTick();
        float kick = Mth.clamp(1f - (now - lastShot) / 4f, 0f, 1f);
        pose.translate(0, 0, 0.14f * kick);
        pose.mulPose(Axis.XP.rotationDegrees(5f * kick));
        if (stack.getTag() == null) return;
        float left = stack.getTag().getLong("reloadEnd") - now;
        if (left > 0 && left <= gun.reload) {
            float s = Mth.sin(Mth.PI * (1f - left / gun.reload));
            pose.translate(-0.1f * s, -0.3f * s, 0);
            pose.mulPose(Axis.ZP.rotationDegrees(35f * s));
            pose.mulPose(Axis.XP.rotationDegrees(-25f * s));
        }
    }

    @Mod.EventBusSubscriber(modid = BreachLine.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        @SubscribeEvent
        public static void keys(RegisterKeyMappingsEvent event) {
            event.register(RELOAD);
            event.register(SHOP);
        }

        @SubscribeEvent
        public static void setup(FMLClientSetupEvent event) {
            // вигляд предмета: скін зброї * 4 + рукавички
            event.enqueueWork(() -> {
                for (RegistryObject<Item> item : BreachLine.items())
                    ItemProperties.register(item.get(), new ResourceLocation(BreachLine.ID, "look"), (stack, level, entity, seed) ->
                            stack.getTag() == null ? 0f
                                    : (stack.getTag().getBoolean("dropped") ? 16 + stack.getTag().getInt("skin")
                                    : stack.getTag().getInt("skin") * 4 + stack.getTag().getInt("glove")) / 100f);
            });
        }

        @SubscribeEvent
        public static void renderers(net.minecraftforge.client.event.EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(BreachLine.SOLDIER.get(), SoldierRenderer::new);
            event.registerEntityRenderer(net.minecraft.world.entity.EntityType.ITEM, DroppedRenderer::new);
            event.registerEntityRenderer(BreachLine.GRENADE.get(),
                    net.minecraft.client.renderer.entity.ThrownItemRenderer::new);
        }
    }
}
