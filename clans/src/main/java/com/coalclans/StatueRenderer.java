package com.coalclans;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Тотем тріскається і горить, коли його ламають. Перед ним лежать золоті жили. */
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
        int color = e.team() == 0 ? 0x2C4F70 : 0x7D1C16;
        float part = Math.max(0, e.getHealth() / e.getMaxHealth());
        int stage = part <= 0 ? 4 : part < .25f ? 3 : part < .5f ? 2 : part < .75f ? 1 : 0;

        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-e.getYRot() - 90));
        pose.scale(1 / 32f, 1 / 32f, 1 / 32f);
        Brush b = new Brush(pose, buffers, light);

        b.box(-30, 0, -34, 30, 10, 34, 0x3B3D45);
        b.box(-24, 10, -28, 24, 22, 28, 0x4B4D55);
        if (stage < 4) {
            b.box(-12, 22, -18, 12, 110, 18, 0x6B4A2A);
            for (int s = -1; s <= 1; s += 2) {
                b.bone(0, 92, s * 16, 0, 114, s * 50, 7, color);
                b.bone(0, 80, s * 16, 0, 100, s * 42, 6, color);
                b.bone(0, 68, s * 16, 0, 86, s * 34, 5, color);
            }
            b.box(12, 60, -10, 14, 96, 10, color);
            b.push();
            b.move(0, 128, 0);
            b.pose.scale(2.4f, 2.4f, 2.4f);
            b.head(Kind.GIANT, color);
            b.pop();
            if (stage > 0) crack(b, 100, -4, 86, 5, 74, -3, 60, 4);
            if (stage > 1) crack(b, 108, 10, 94, 3, 80, 12, 70, 6);
            if (stage > 2) {
                flame(b, e, 14, 55, -10, 7);
                flame(b, e, 14, 92, 10, 5);
            }
        } else {
            b.box(-12, 22, -18, 12, 46, 18, 0x6B4A2A);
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

        // смуга міцності
        pose.pushPose();
        pose.translate(0, 5.6f, 0);
        pose.mulPose(entityRenderDispatcher.cameraOrientation());
        pose.scale(1 / 32f, 1 / 32f, 1 / 32f);
        Brush bar = new Brush(pose, buffers, LightTexture.FULL_BRIGHT);
        bar.box(-33, -5, -.2f, 33, 5, .2f, 0x000000);
        float right = -31 + 62 * part;
        bar.box(-31, -3, -.6f, right, 3, .6f, e.team() == 0 ? 0x6EDE5C : 0xFF5A4A);
        pose.popPose();
        super.render(e, yaw, partial, pose, buffers, light);
    }

    private static void crack(Brush b, float... yz) {
        for (int i = 0; i + 3 < yz.length; i += 2) b.bone(12.4f, yz[i], yz[i + 1], 12.4f, yz[i + 2], yz[i + 3], 2, 0x140C08);
    }

    private static void flame(Brush b, Statue e, float x, float y, float z, float r) {
        float wave = Mth.sin(e.tickCount * .6f + z);
        b.cube(x, y + r, z, r * 1.6f, r * 2, r * 1.6f, 0xFF8A1F);
        b.cube(x + wave * 2, y + r * 2.4f, z, r, r * 1.4f, r, 0xFFB02A);
        b.cube(x, y + r * .7f, z, r * 1.8f, r, r, 0xFFE08A);
    }
}
