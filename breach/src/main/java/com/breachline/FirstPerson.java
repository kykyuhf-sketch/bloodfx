package com.breachline;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Вигляд від першої особи: руки зі скіна гравця + рукавички + зброя. */
@Mod.EventBusSubscriber(modid = BreachLine.ID, value = Dist.CLIENT)
public final class FirstPerson {
    private static final float GUN_SCALE = 0.7f;

    private static boolean ours(ItemStack stack) {
        var id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return !stack.isEmpty() && id != null && id.getNamespace().equals(BreachLine.ID);
    }

    @SubscribeEvent
    public static void render(RenderHandEvent event) {
        Minecraft mc = Minecraft.getInstance();
        AbstractClientPlayer player = mc.player;
        if (player == null || mc.level == null || !ours(player.getMainHandItem())) return;
        event.setCanceled(true);
        if (event.getHand() != InteractionHand.MAIN_HAND || Client.scoped() || player.isInvisible()) return;
        ItemStack stack = player.getMainHandItem();
        float partial = event.getPartialTick();
        float now = mc.level.getGameTime() + partial;

        GunItem gun = stack.getItem() instanceof GunItem g ? g : null;
        boolean knife = stack.is(BreachLine.KNIFE.get());
        boolean frag = stack.is(BreachLine.FRAG.get());
        boolean pistol = stack.is(BreachLine.P9.get());

        float reload = 0f;
        float kick = 0f;
        if (gun != null) {
            kick = Mth.clamp(1f - (now - Client.lastShot) / 4f, 0f, 1f);
            if (stack.getTag() != null) {
                float left = stack.getTag().getLong("reloadEnd") - now;
                if (left > 0 && left <= gun.reload) reload = 1f - left / gun.reload;
            }
        }
        float tilt = Mth.sin(Mth.PI * reload);
        float swing = Mth.sin(Mth.PI * Mth.sqrt(event.getSwingProgress()));
        float walk = Mth.lerp(partial, player.walkDistO, player.walkDist) * Mth.PI;
        float amount = Mth.lerp(partial, player.oBob, player.bob);

        // де стоїть зброя: у пістолета, ножа та гвинтівок різні положення
        Vector3f origin = pistol ? new Vector3f(0.22f, -0.27f, -0.75f)
                : knife || frag ? new Vector3f(0.36f, -0.3f, -0.72f) : new Vector3f(0.28f, -0.28f, -0.75f);

        PoseStack pose = event.getPoseStack();
        MultiBufferSource buffers = event.getMultiBufferSource();
        int light = event.getPackedLight();
        pose.pushPose();
        // хода, діставання, віддача
        pose.translate(Mth.sin(walk) * amount * 0.25f, -Math.abs(Mth.cos(walk)) * amount * 0.25f
                - event.getEquipProgress() * 0.6f - tilt * 0.08f, kick * 0.09f);

        pose.pushPose();
        pose.translate(origin.x, origin.y, origin.z);
        if (knife) {
            pose.translate(-0.35f * swing, 0.08f * swing, -0.2f * swing);
            pose.mulPose(Axis.YP.rotationDegrees(50f * swing));
            pose.mulPose(Axis.ZP.rotationDegrees(40f * swing));
        }
        pose.mulPose(Axis.XP.rotationDegrees(6f * kick - 20f * tilt));
        pose.mulPose(Axis.ZP.rotationDegrees(30f * tilt));

        pose.pushPose();
        pose.scale(GUN_SCALE, GUN_SCALE, GUN_SCALE);
        ItemStack model = stack.copy();
        model.getOrCreateTag().putBoolean("dropped", true); // модель без намальованих рук
        mc.getItemRenderer().renderStatic(model, ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY,
                pose, buffers, mc.level, player.getId());
        pose.popPose();

        int glove = stack.getTag() == null ? 0 : Mth.clamp(stack.getTag().getInt("glove"), 0, 3);
        Vector3f grip = new Vector3f(0, -0.125f, 0.094f).mul(GUN_SCALE);
        if (frag) grip.set(0, -0.1f, 0.05f);
        arm(pose, buffers, light, player, glove, true, grip, new Vector3f(0.3f, -0.55f, 0.65f));

        if (gun != null) {
            // ліва рука: на цівці, а під час перезарядки йде по магазин
            Vector3f support = pistol ? new Vector3f(-0.05f, -0.11f, 0.08f) : new Vector3f(-0.06f, -0.06f, -0.22f);
            if (reload > 0) {
                float down = Mth.sin(Mth.PI * Mth.clamp((reload - 0.15f) / 0.6f, 0f, 1f));
                support.lerp(new Vector3f(-0.05f, -0.4f, 0f), down);
            }
            arm(pose, buffers, light, player, glove, false, support, new Vector3f(-0.65f, -0.45f, 0.6f));
        }
        pose.popPose();
        pose.popPose();
    }

    /** Малює руку так, щоб кисть опинилася в точці hand, а лікоть - у напрямку back. */
    private static void arm(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                            int glove, boolean right, Vector3f hand, Vector3f back) {
        boolean slim = player.getModelName().equals("slim");
        ModelPart root = Minecraft.getInstance().getEntityModels()
                .bakeLayer(slim ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER);
        ModelPart arm = root.getChild(right ? "right_arm" : "left_arm");
        ModelPart sleeve = root.getChild(right ? "right_sleeve" : "left_sleeve");
        float scale = 0.8f;
        Vector3f dir = new Vector3f(back).normalize();
        Vector3f elbow = new Vector3f(dir).mul(0.75f * scale).add(hand);

        pose.pushPose();
        pose.translate(elbow.x, elbow.y, elbow.z);
        pose.mulPose(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), dir.negate(new Vector3f())));
        pose.scale(scale, scale, scale);
        float center = slim ? 0.5f : 1f;
        place(arm, right ? center : -center);
        place(sleeve, right ? center : -center);
        ResourceLocation skin = player.getSkinTextureLocation();
        arm.render(pose, buffers.getBuffer(RenderType.entitySolid(skin)), light, OverlayTexture.NO_OVERLAY);
        sleeve.render(pose, buffers.getBuffer(RenderType.entityTranslucent(skin)), light, OverlayTexture.NO_OVERLAY);
        pose.scale(1.07f, 1.01f, 1.07f);
        ResourceLocation gloves = new ResourceLocation(BreachLine.ID, "textures/entity/glove" + glove + ".png");
        arm.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(gloves)), light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }

    private static void place(ModelPart part, float x) {
        part.setPos(x, 2f, 0f);
        part.setRotation(0f, 0f, 0f);
    }
}
