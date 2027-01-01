package com.breachline;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;

public final class SoldierRenderer extends HumanoidMobRenderer<Soldier, HumanoidModel<Soldier>> {
    private static final ResourceLocation SHADOW = new ResourceLocation(BreachLine.ID, "textures/entity/shadow.png");
    private static final ResourceLocation GUARD = new ResourceLocation(BreachLine.ID, "textures/entity/guard.png");

    public SoldierRenderer(EntityRendererProvider.Context context) {
        super(context, new Armed(context.bakeLayer(ModelLayers.PLAYER)), 0.5f);
    }

    @Override
    public ResourceLocation getTextureLocation(Soldier soldier) {
        return texture(soldier.team());
    }

    static ResourceLocation texture(int team) {
        return team == 0 ? SHADOW : GUARD;
    }

    /** Тримає зброю перед собою. */
    private static final class Armed extends HumanoidModel<Soldier> {
        Armed(net.minecraft.client.model.geom.ModelPart root) {
            super(root);
        }

        @Override
        public void setupAnim(Soldier s, float swing, float amount, float age, float yaw, float pitch) {
            rightArmPose = s.getMainHandItem().getItem() instanceof GunItem
                    ? HumanoidModel.ArmPose.BOW_AND_ARROW : HumanoidModel.ArmPose.EMPTY;
            super.setupAnim(s, swing, amount, age, yaw, pitch);
        }
    }
}
