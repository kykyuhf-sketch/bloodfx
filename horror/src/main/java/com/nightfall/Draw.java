package com.nightfall;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/** 3D pieces used both in the world and in the death scene. Sizes are model pixels, like ModelPart boxes. */
final class Draw {
    static final ResourceLocation WHITE = new ResourceLocation(Nightfall.ID, "textures/white.png");

    // organs as little cubes: x, y, z, size, color
    static final float[][] HEART = {{0, 0, 0, 3, 0x8E0A14}, {-1.5f, -1, 0, 2, 0xA81420}, {1.5f, -1, 0, 2, 0x9A101C},
        {0, 1.8f, 0, 1.6f, 0x70060E}, {0.5f, -2.5f, 0, 1, 0xC05058}, {-0.8f, -2.2f, 0.4f, 0.8f, 0x8090B0}};
    static final float[][] LUNG = {{0, -2, 0, 2.6f, 0xC9707A}, {0, 0, 0, 3.2f, 0xBC626E}, {0.3f, 2.4f, 0, 2.8f, 0xC9707A},
        {-1.4f, 1, 0.6f, 1.6f, 0xD8868E}, {1.2f, -1, -0.8f, 1.2f, 0x9A4854}};
    static final float[][] LIVER = {{-1.5f, 0, 0, 3.4f, 0x5E2018}, {1.2f, 0.3f, 0, 2.8f, 0x6C281C}, {3, 0.6f, 0, 1.6f, 0x501810},
        {-2.4f, -1, 0.5f, 1.4f, 0x74301F}};
    static final float[][] BONE = {{-2.5f, 0, 0, 1.6f, 0xE6DFC8}, {-1, 0, 0, 1.1f, 0xD8D0B6}, {0, 0, 0, 1.1f, 0xE6DFC8},
        {1, 0, 0, 1.1f, 0xD8D0B6}, {2.5f, 0, 0, 1.6f, 0xE6DFC8}};
    static final float[][][] ORGANS = {HEART, LUNG, LIVER};

    static void vertex(VertexConsumer out, PoseStack pose, float x, float y, float z, float u, float v,
                       int color, int alpha, int light, float nx, float ny, float nz) {
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        out.vertex(m, x / 16f, y / 16f, z / 16f)
           .color(color >> 16 & 255, color >> 8 & 255, color & 255, alpha)
           .uv(u, v)
           .overlayCoords(OverlayTexture.NO_OVERLAY)
           .uv2(light)
           .normal(n, nx, ny, nz)
           .endVertex();
    }

    /** Translation given in model pixels. */
    static void move(PoseStack pose, float x, float y, float z) {
        pose.translate(x / 16f, y / 16f, z / 16f);
    }

    static void box(VertexConsumer out, PoseStack pose, float x, float y, float z, float w, float h, float d, int color, int light) {
        float[] lo = {x - w / 2, y - h / 2, z - d / 2}, hi = {x + w / 2, y + h / 2, z + d / 2};
        for (int axis = 0; axis < 3; axis++)
            for (int side = 0; side < 2; side++) {
                int a = (axis + 1) % 3, b = (axis + 2) % 3;
                float[] normal = new float[3];
                normal[axis] = side == 0 ? -1 : 1;
                for (int[] k : new int[][] {{0, 0}, {1, 0}, {1, 1}, {0, 1}}) {
                    float[] p = new float[3];
                    p[axis] = side == 0 ? lo[axis] : hi[axis];
                    p[a] = k[0] == 0 ? lo[a] : hi[a];
                    p[b] = k[1] == 0 ? lo[b] : hi[b];
                    vertex(out, pose, p[0], p[1], p[2], 0.5f, 0.5f, color, 255, light, normal[0], normal[1], normal[2]);
                }
            }
    }

    static void shape(VertexConsumer out, PoseStack pose, float[][] shape, float scale, int light) {
        for (float[] c : shape)
            box(out, pose, c[0] * scale, c[1] * scale, c[2] * scale, c[3] * scale, c[3] * scale, c[3] * scale, (int) c[4], light);
    }

    /** A torn-off limb, centered on the origin, long side along y, with the bone sticking out of the stump. */
    static void limb(ModelPart part, boolean arm, VertexConsumer skin, PoseStack pose, int light) {
        part.resetPose();
        part.visible = true;
        part.x = 0;
        part.y = arm ? -4 : -6;
        part.z = 0;
        part.render(pose, skin, light, OverlayTexture.NO_OVERLAY);
    }

    static void stump(VertexConsumer white, PoseStack pose, int light) {
        box(white, pose, 0, -6.3f, 0, 3.8f, 0.8f, 3.8f, 0x6E060C, light);
        box(white, pose, 0, -7.6f, 0, 1.5f, 2.6f, 1.5f, 0xE6DFC8, light);
        box(white, pose, 1.1f, -7, 0.8f, 0.8f, 1.8f, 0.8f, 0xA81420, light);
        box(white, pose, -1, -6.9f, -1, 0.8f, 1.4f, 0.8f, 0x8E0A14, light);
    }
}
