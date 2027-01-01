package com.breachline;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

/** Зброя мода лежить плазом і не крутиться в повітрі. Інші предмети - як завжди. */
public final class DroppedRenderer extends ItemEntityRenderer {
    public DroppedRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(ItemEntity entity, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        var id = ForgeRegistries.ITEMS.getKey(entity.getItem().getItem());
        if (id == null || !id.getNamespace().equals(BreachLine.ID)) {
            super.render(entity, yaw, partial, pose, buffers, light);
            return;
        }
        ItemStack stack = entity.getItem().copy();
        stack.getOrCreateTag().putBoolean("dropped", true);
        pose.pushPose();
        pose.translate(0, 0.06, 0);
        pose.mulPose(Axis.YP.rotationDegrees(entity.getId() * 73f));
        // перекидається, поки летить
        if (!entity.onGround()) pose.mulPose(Axis.XP.rotationDegrees((entity.getAge() + partial) * 25f));
        pose.mulPose(Axis.ZP.rotationDegrees(90f));
        pose.scale(0.75f, 0.75f, 0.75f);
        Minecraft.getInstance().getItemRenderer().renderStatic(stack, ItemDisplayContext.FIXED, light,
                OverlayTexture.NO_OVERLAY, pose, buffers, entity.level(), entity.getId());
        pose.popPose();
    }
}
