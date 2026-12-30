package com.coalclans;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Велика статуя стікмена на постаменті. Тріскається, горить і розвалюється. */
final class StatueRenderer extends EntityRenderer<Statue> {
    StatueRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(Statue entity) {
        return Brush.WHITE;
    }

    @Override
    public void render(Statue e, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        int color = e.color();
        Kind kind = e.statueKind();
        float part = Math.max(0, e.getHealth() / e.getMaxHealth());
        int stage = part <= 0 ? 4 : part < .25f ? 3 : part < .5f ? 2 : part < .75f ? 1 : 0;

        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-e.getYRot() - 90));
        pose.scale(1 / 32f, 1 / 32f, 1 / 32f);
        Brush b = new Brush(pose, buffers, light);

        castle(b, color);
        b.box(-30, 0, -34, 30, 10, 34, 0x3B3D45);
        b.box(-24, 10, -28, 24, 22, 28, 0x4B4D55);
        b.box(24, 12, -18, 25.5f, 20, 18, color);
        if (stage < 4) {
            b.push();
            b.move(0, 22, 0);
            b.pose.scale(2.1f, 2.1f, 2.1f);
            stand(b, kind, color);
            if (stage > 0) crack(b, 40, -1, 35, 2, 30, -1, 26, 1);
            if (stage > 1) crack(b, 54, 3, 49, -1, 45, 2);
            b.pop();
            if (stage > 2) {
                flame(b, e, 6, 72, -10, 7);
                flame(b, e, 6, 118, 9, 5);
            }
        } else {
            // залишилися лише ноги та голова на землі
            b.push();
            b.move(0, 22, 0);
            b.pose.scale(2.1f, 2.1f, 2.1f);
            b.bone(-9, 0, -4, -5, 11, -4, 6, color);
            b.bone(9, 0, 4, 7, 11, 4, 6, color);
            b.pop();
            b.push();
            b.move(52, 18, 14);
            b.turn(1.9f);
            b.pose.scale(2.1f, 2.1f, 2.1f);
            b.head(kind, color);
            b.pop();
            flame(b, e, 0, 46, 0, 10);
        }
        // дві золоті жили за 4 блоки попереду
        for (int s = -1; s <= 1; s += 2) {
            float x = 128, z = s * 40;
            b.box(x - 14, 0, z - 14, x + 14, 10, z + 14, 0x575B66);
            b.box(x - 9, 10, z - 9, x + 8, 18, z + 9, 0x666A76);
            b.cube(x - 6, 16, z + 7, 8, 8, 8, 0xF2C230);
            b.cube(x + 7, 12, z - 8, 7, 7, 7, 0xF2C230);
            b.cube(x, 21, z, 6, 6, 6, 0xFFD94A);
        }
        pose.popPose();

        pose.pushPose();
        pose.translate(0, 5.8f, 0);
        pose.mulPose(entityRenderDispatcher.cameraOrientation());
        pose.scale(1 / 32f, 1 / 32f, 1 / 32f);
        Brush bar = new Brush(pose, buffers, LightTexture.FULL_BRIGHT);
        bar.box(-33, -5, -.2f, 33, 5, .2f, 0x000000);
        float right = -31 + 62 * part;
        bar.box(-31, -3, -.6f, right, 3, .6f, e.team() == 0 ? 0x6EDE5C : 0xFF5A4A);
        pose.popPose();
        super.render(e, yaw, partial, pose, buffers, light);
    }

    /** замок позаду статуї: стіна з воротами, зубцями, вежами та прапорами */
    private static void castle(Brush b, int color) {
        float back = -(float) Statue.GATE * 32;
        float front = back + 16, rear = back - 24;
        for (int s = -1; s <= 1; s += 2) {
            b.box(rear, 0, s * 22, front, 100, s * 120, 0x6A6D7C);
            for (int row = 1; row < 6; row++) b.box(front, row * 16, s * 22, front + .5f, row * 16 + 1.2f, s * 120, 0x575A68);
            b.box(rear - 6, 0, s * 120, front + 6, 140, s * 156, 0x7B7E8E);
            for (int n = 0; n < 2; n++) b.box(rear - 6, 140, s * (120 + n * 22), front + 6, 154, s * (134 + n * 22), 0x8B8E9E);
            b.box(front + 6, 96, s * 134, front + 7, 112, s * 142, 0xFFCF6B);
            b.bone(back, 154, s * 138, back, 200, s * 138, 3, 0x3A2618);
            b.box(back - 1, 178, s * 138, back + 1, 198, s * 166, color);
        }
        b.box(rear, 62, -22, front, 100, 22, 0x6A6D7C);
        b.box(back - 2, 0, -22, back + 2, 62, 22, 0x2A2421);
        for (int n = -3; n <= 3; n++) {
            if (Math.abs(n) > 1) b.box(front - 6, 100, n * 34 - 8, front, 112, n * 34 + 8, 0x8B8E9E);
        }
    }

    /** переможна поза: зброя піднята вгору */
    private static void stand(Brush b, Kind kind, int color) {
        b.bone(-9, 0, -4, -5, 11, -4, 6, color);
        b.bone(-5, 11, -4, 0, 22, -2, 6, color);
        b.bone(9, 0, 4, 7, 11, 4, 6, color);
        b.bone(7, 11, 4, 0, 22, 2, 6, color);
        b.bone(0, 22, 0, 1, 42, 0, 7, color);
        b.push();
        b.move(1, 52, 0);
        b.head(kind, color);
        b.pop();
        // ліва рука біля пояса
        b.bone(1, 39, -3, -2, 31, -11, 5, color);
        b.bone(-2, 31, -11, 3, 24, -7, 5, color);
        // права піднята
        boolean upright = kind == Kind.SPEAR || kind == Kind.MAGE;
        float hx = upright ? 14 : 9, hy = upright ? 34 : 57;
        b.bone(1, 39, 3, 11, upright ? 33 : 44, 9, 5, color);
        b.bone(11, upright ? 33 : 44, 9, hx, hy, 9, 5, color);
        b.push();
        b.move(hx, hy, 9);
        b.turn(kind == Kind.BOW ? 0 : upright ? Mth.HALF_PI : 1.25f);
        b.weapon(kind);
        b.pop();
        if (kind == Kind.SPEAR) {
            b.push();
            b.move(6, 28, -11);
            b.turn(-Mth.HALF_PI);
            b.shield(color);
            b.pop();
        }
        // плащ
        b.bone(-3, 40, 0, -11, 16, 0, 3, color);
        b.box(-13, 8, -7, -9, 24, 7, color);
    }

    private static void crack(Brush b, float... yz) {
        for (int i = 0; i + 3 < yz.length; i += 2) b.bone(4.2f, yz[i], yz[i + 1], 4.2f, yz[i + 2], yz[i + 3], .9f, 0xE8E4DC);
    }

    private static void flame(Brush b, Statue e, float x, float y, float z, float r) {
        float wave = Mth.sin(e.tickCount * .6f + z);
        b.cube(x, y + r, z, r * 1.6f, r * 2, r * 1.6f, 0xFF8A1F);
        b.cube(x + wave * 2, y + r * 2.4f, z, r, r * 1.4f, r, 0xFFB02A);
        b.cube(x, y + r * .7f, z, r * 1.8f, r, r, 0xFFE08A);
    }
}
