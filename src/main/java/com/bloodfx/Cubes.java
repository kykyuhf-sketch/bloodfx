package com.bloodfx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

final class Cubes {
    static final ResourceLocation WHITE = new ResourceLocation("bloodfx", "textures/white.png");
    // faces: -x, +x, -y, +y, -z, +z
    static final int[][] NORMAL = {{-1, 0, 0}, {1, 0, 0}, {0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}};
    private static final int[][][] CORNERS = {
        {{0, 0, 0}, {0, 0, 1}, {0, 1, 1}, {0, 1, 0}},
        {{1, 0, 1}, {1, 0, 0}, {1, 1, 0}, {1, 1, 1}},
        {{0, 0, 0}, {1, 0, 0}, {1, 0, 1}, {0, 0, 1}},
        {{0, 1, 1}, {1, 1, 1}, {1, 1, 0}, {0, 1, 0}},
        {{1, 0, 0}, {0, 0, 0}, {0, 1, 0}, {1, 1, 0}},
        {{0, 0, 1}, {1, 0, 1}, {1, 1, 1}, {0, 1, 1}}
    };

    static int color(int material, int seed) {
        int base = switch (material) {
            case Part.BONE -> 0xE6DFC8;
            case Part.BRAIN -> 0xD98C9C;
            case Part.HEART -> 0x8E0A14;
            case Part.LUNG -> 0xC9707A;
            case Part.LIVER -> 0x5E2018;
            case Part.STOMACH -> 0xC78A6E;
            case Part.GUT -> 0xD4747E;
            default -> 0x7A1010;
        };
        float shade = 0.82f + 0.18f * (Math.floorMod(seed * 7919, 11) / 10f);
        int r = (int) ((base >> 16 & 255) * shade);
        int g = (int) ((base >> 8 & 255) * shade);
        int b = (int) ((base & 255) * shade);
        return r << 16 | g << 8 | b;
    }

    /** Draws the visible faces of a part: original skin outside, colored insides where cubes are gone. */
    static void part(Part p, ResourceLocation skin, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        for (int pass = 0; pass < 2; pass++) {
            VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(pass == 0 ? skin : WHITE));
            for (int i = 0; i < p.w; i++)
                for (int j = 0; j < p.h; j++)
                    for (int k = 0; k < p.d; k++) {
                        if (!p.solid(i, j, k)) continue;
                        for (int f = 0; f < 6; f++) {
                            int ni = i + NORMAL[f][0], nj = j + NORMAL[f][1], nk = k + NORMAL[f][2];
                            if (p.solid(ni, nj, nk)) continue;
                            boolean outer = ni < 0 || nj < 0 || nk < 0 || ni >= p.w || nj >= p.h || nk >= p.d;
                            if (outer != (pass == 0)) continue;
                            if (outer) {
                                float[] uv = uv(p, i, j, k, f);
                                face(out, pose, i, j, k, 1, f, 0xFFFFFF, uv[0], uv[1], light, overlay);
                            } else {
                                int index = p.index(i, j, k);
                                face(out, pose, i, j, k, 1, f, color(p.mat[index], index), 0.5f, 0.5f, light, overlay);
                            }
                        }
                    }
        }
    }

    /** Center of the skin pixel that belongs to one outer face of one cube. */
    static float[] uv(Part p, int i, int j, int k, int f) {
        if (p.mirror) {
            i = p.w - 1 - i;
            if (f < 2) f = 1 - f;
        }
        int row = p.h - 1 - j;
        int x, y;
        switch (f) {
            case 0 -> { x = p.u + k; y = p.v + p.d + row; }
            case 1 -> { x = p.u + p.d + p.w + (p.d - 1 - k); y = p.v + p.d + row; }
            case 2 -> { x = p.u + p.d + p.w + i; y = p.v + k; }
            case 3 -> { x = p.u + p.d + i; y = p.v + k; }
            case 4 -> { x = p.u + 2 * p.d + p.w + (p.w - 1 - i); y = p.v + p.d + row; }
            default -> { x = p.u + p.d + i; y = p.v + p.d + row; }
        }
        return new float[] {(x + 0.5f) / 64f, (y + 0.5f) / 64f};
    }

    static void face(VertexConsumer out, PoseStack pose, float x, float y, float z, float size, int f,
                     int color, float u, float v, int light, int overlay) {
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        for (int[] c : CORNERS[f]) {
            out.vertex(m, x + c[0] * size, y + c[1] * size, z + c[2] * size)
               .color(color >> 16 & 255, color >> 8 & 255, color & 255, 255)
               .uv(u, v)
               .overlayCoords(overlay)
               .uv2(light)
               .normal(n, NORMAL[f][0], NORMAL[f][1], NORMAL[f][2])
               .endVertex();
        }
    }
}
