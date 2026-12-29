package com.nightfall;

import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/** Adds movement on top of the resting pose stored in the generated meshes. */
class HorrorModel<T extends Horror> extends HierarchicalModel<T> {
    private final ModelPart root, body, head;

    HorrorModel(ModelPart root) {
        this.root = root;
        this.body = root.getChild("body");
        this.head = body.getChild("head");
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(T entity, float swing, float amount, float age, float yaw, float pitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        head.yRot += yaw * Mth.DEG_TO_RAD;
        head.xRot += pitch * Mth.DEG_TO_RAD;
        // sudden head twitch every few seconds
        float t = (age + entity.getId() * 17) % 90;
        if (t < 8) head.zRot += Mth.sin(t * 2.4f) * 0.35f;
        float attack = Mth.sin(attackTime * Mth.PI);
        float step = swing * 0.66f;
        // the jaws chatter, and gape when attacking
        float gape = Math.max(0, Mth.sin(age * 0.23f + entity.getId())) * 0.22f + attack * 0.8f;
        ModelPart jaw = head.getChild("jaw");
        jaw.xRot += entity instanceof Crawler ? -gape : gape;
        if (entity instanceof Stalker) {
            body.xRot += Mth.sin(age * 0.05f) * 0.04f + amount * 0.25f;
            for (int side = -1; side <= 1; side += 2) {
                String s = side < 0 ? "r" : "l";
                float walk = Mth.cos(step + (side < 0 ? 0 : Mth.PI)) * amount;
                root.getChild("leg_" + s).xRot += walk * 0.9f;
                ModelPart arm = body.getChild("arm_" + s);
                arm.xRot += -walk * 0.6f - attack * 1.9f;
                arm.zRot += Mth.sin(age * 0.07f + side) * 0.05f * side;
                if (entity instanceof Hybrid)
                    for (int n = 0; n <= 2; n += 2) {
                        ModelPart limb = body.getChild("limb_" + s + n);
                        limb.yRot += Mth.sin(age * 0.17f + n + side) * 0.35f;
                        limb.zRot += Mth.cos(age * 0.11f + n) * 0.2f * side - attack * 0.5f * side;
                    }
            }
            if (entity instanceof Hybrid)
                for (int i = 0; i < 3; i++) body.getChild("rag" + i).xRot += Mth.sin(age * 0.09f + i) * 0.15f + amount * 0.5f;
        } else if (entity instanceof Crawler) {
            for (int side = -1; side <= 1; side += 2)
                for (int n = 0; n < 3; n++) {
                    ModelPart limb = body.getChild("limb_" + (side < 0 ? "r" : "l") + n);
                    float phase = step * 1.8f + n * 2.1f + (side < 0 ? 0 : Mth.PI);
                    limb.yRot += Mth.cos(phase) * amount * 0.6f;
                    limb.zRot += Math.max(0, Mth.sin(phase)) * amount * 0.5f * side;
                }
            body.y += Mth.sin(age * 0.2f) * 0.3f;
            head.xRot -= attack * 0.8f;
        } else {
            body.y += Mth.sin(age * 0.08f) * 1.5f - 2f;
            body.xRot += amount * 0.35f;
            for (int i = 0; i < 5; i++) body.getChild("rag" + i).xRot += Mth.sin(age * 0.1f + i) * 0.15f + amount * 0.6f;
            body.getChild("arm_r").xRot += Mth.sin(age * 0.06f) * 0.12f - attack;
            body.getChild("arm_l").xRot += Mth.cos(age * 0.06f) * 0.12f - attack;
        }
    }
}
