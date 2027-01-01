package com.breachline;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;

public final class SoldierRenderer extends HumanoidMobRenderer<Soldier, HumanoidModel<Soldier>> {
    private static final ResourceLocation SHADOW = new ResourceLocation(BreachLine.ID, "textures/entity/shadow.png");
    private static final ResourceLocation GUARD = new ResourceLocation(BreachLine.ID, "textures/entity/guard.png");

    public SoldierRenderer(EntityRendererProvider.Context context) {
        super(context, new Ragdoll(context.bakeLayer(ModelLayers.PLAYER)), 0.5f);
    }

    @Override
    public ResourceLocation getTextureLocation(Soldier soldier) {
        return soldier.team() == 0 ? SHADOW : GUARD;
    }

    /** Після смерті кінцівки розкидаються по-різному в кожного тіла. */
    private static final class Ragdoll extends HumanoidModel<Soldier> {
        Ragdoll(net.minecraft.client.model.geom.ModelPart root) {
            super(root);
        }

        @Override
        public void setupAnim(Soldier s, float swing, float amount, float age, float yaw, float pitch) {
            super.setupAnim(s, swing, amount, age, yaw, pitch);
            if (!s.isDeadOrDying()) return;
            float t = Math.min(1f, s.deathTime / 12f);
            java.util.Random r = new java.util.Random(s.getId());
            rightArm.xRot = (r.nextFloat() * 3f - 2f) * t;
            rightArm.zRot = (0.3f + r.nextFloat() * 1.4f) * t;
            leftArm.xRot = (r.nextFloat() * 3f - 2f) * t;
            leftArm.zRot = -(0.3f + r.nextFloat() * 1.4f) * t;
            rightLeg.xRot = (r.nextFloat() - 0.5f) * t;
            rightLeg.zRot = r.nextFloat() * 0.5f * t;
            leftLeg.xRot = (r.nextFloat() - 0.5f) * t;
            leftLeg.zRot = -r.nextFloat() * 0.5f * t;
            head.zRot = (r.nextFloat() - 0.5f) * t;
            hat.copyFrom(head);
        }
    }
}
