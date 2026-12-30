package com.coalclans;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class MerchantRenderer extends EntityRenderer<Merchant> {
    MerchantRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(Merchant entity) {
        return Brush.WHITE;
    }

    @Override
    public void render(Merchant e, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        float age = e.tickCount + partial;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, e.yHeadRotO, e.yHeadRot) - 90));
        pose.scale(1 / 34f, 1 / 34f, 1 / 34f);
        Brush b = new Brush(pose, buffers, light);
        StickmanRenderer.figure(b, Kind.MAGE, Kind.MAGE, 0x15191D, 0, age, false, 0, 0);
        // мішок золота та монета, що крутиться над головою
        b.cube(-2, 8, -16, 14, 16, 14, 0x8A6A3C);
        b.cube(-2, 18, -16, 7, 5, 7, 0x6B4A2A);
        b.cube(0, 22, -16, 5, 5, 5, 0xF2C230);
        b.push();
        b.move(0, 82 + Mth.sin(age * .12f) * 3, 0);
        b.spin(age * .1f);
        b.box(-5, -7, -1.5f, 5, 7, 1.5f, 0xF2C230);
        b.box(-7, -5, -1.4f, 7, 5, 1.4f, 0xF2C230);
        b.box(-2, -4, -1.8f, 2, 4, 1.8f, 0xC9930F);
        b.pop();
        pose.popPose();
        super.render(e, yaw, partial, pose, buffers, light);
    }
}
