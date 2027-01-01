package com.breachline;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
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
        super(context, new Ragdoll(context.bakeLayer(ModelLayers.PLAYER)), 0.5f);
    }

    @Override
    public ResourceLocation getTextureLocation(Soldier soldier) {
        return soldier.team() == 0 ? SHADOW : GUARD;
    }

    /** Vanilla фарбує мертвих у червоне, тому на час малювання ховаємо лічильник смерті. */
    @Override
    public void render(Soldier s, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        int death = s.deathTime, hurt = s.hurtTime;
        s.corpseTicks = death;
        if (s.isDeadOrDying()) {
            s.deathTime = 0;
            s.hurtTime = 0;
        }
        super.render(s, yaw, partial, pose, buffers, light);
        s.deathTime = death;
        s.hurtTime = hurt;
    }

    /** Тіло падає з прискоренням: назад, вперед або на бік. */
    @Override
    protected void setupRotations(Soldier s, PoseStack pose, float age, float yaw, float partial) {
        if (s.corpseTicks <= 0) {
            super.setupRotations(s, pose, age, yaw, partial);
            return;
        }
        float t = Math.min(1f, (s.corpseTicks + partial) / 14f);
        t *= t;
        pose.mulPose(Axis.YP.rotationDegrees(180f - yaw));
        pose.translate(0, 0.15f * t, 0);
        switch (Math.floorMod(s.getId(), 3)) {
            case 0 -> pose.mulPose(Axis.XP.rotationDegrees(90f * t));
            case 1 -> pose.mulPose(Axis.XP.rotationDegrees(-90f * t));
            default -> pose.mulPose(Axis.ZP.rotationDegrees(90f * t));
        }
    }

    /** Після смерті кінцівки розкидаються по-різному в кожного тіла. */
    private static final class Ragdoll extends HumanoidModel<Soldier> {
        Ragdoll(net.minecraft.client.model.geom.ModelPart root) {
            super(root);
        }

        @Override
        public void setupAnim(Soldier s, float swing, float amount, float age, float yaw, float pitch) {
            rightArmPose = !s.isDeadOrDying() && s.getMainHandItem().getItem() instanceof GunItem
                    ? HumanoidModel.ArmPose.BOW_AND_ARROW : HumanoidModel.ArmPose.EMPTY;
            super.setupAnim(s, swing, amount, age, yaw, pitch);
            if (!s.isDeadOrDying()) return;
            float t = Math.min(1f, s.corpseTicks / 12f);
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
