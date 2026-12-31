package com.coalclans;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/** Малює кольорові бруски: з них зібрані тіла, зброя та тотеми. */
final class Brush {
    static final ResourceLocation WHITE = new ResourceLocation(CoalClans.ID, "textures/white.png");

    final PoseStack pose;
    private final VertexConsumer out;
    int light;
    int overlay = OverlayTexture.NO_OVERLAY;

    Brush(PoseStack pose, MultiBufferSource buffers, int light) {
        this.pose = pose;
        this.out = buffers.getBuffer(RenderType.entityCutoutNoCull(WHITE));
        this.light = light;
    }

    void push() { pose.pushPose(); }
    void pop() { pose.popPose(); }
    void move(float x, float y, float z) { pose.translate(x, y, z); }
    /** поворот у площині "вперед-вгору", радіани */
    void turn(float rad) { pose.mulPose(Axis.ZP.rotation(rad)); }
    void spin(float rad) { pose.mulPose(Axis.YP.rotation(rad)); }
    void roll(float rad) { pose.mulPose(Axis.XP.rotation(rad)); }

    private void vertex(Matrix4f m, Matrix3f n, float x, float y, float z, float nx, float ny, float nz, int color) {
        out.vertex(m, x, y, z).color((color >> 16) & 255, (color >> 8) & 255, color & 255, 255).uv(0.5f, 0.5f)
            .overlayCoords(overlay).uv2(light).normal(n, nx, ny, nz).endVertex();
    }

    private void quad(float[] a, float[] b, float[] c, float[] d, float nx, float ny, float nz, int color) {
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        for (float[] p : new float[][] {a, b, c, d}) vertex(m, n, p[0], p[1], p[2], nx, ny, nz, color);
    }

    void box(float x0, float y0, float z0, float x1, float y1, float z1, int color) {
        float[] a = {x0, y0, z0}, b = {x1, y0, z0}, c = {x1, y1, z0}, d = {x0, y1, z0};
        float[] e = {x0, y0, z1}, f = {x1, y0, z1}, g = {x1, y1, z1}, h = {x0, y1, z1};
        quad(a, d, c, b, 0, 0, -1, color);
        quad(e, f, g, h, 0, 0, 1, color);
        quad(a, b, f, e, 0, -1, 0, color);
        quad(d, h, g, c, 0, 1, 0, color);
        quad(a, e, h, d, -1, 0, 0, color);
        quad(b, c, g, f, 1, 0, 0, color);
    }

    /** брусок із центром */
    void cube(float x, float y, float z, float sx, float sy, float sz, int color) {
        box(x - sx / 2, y - sy / 2, z - sz / 2, x + sx / 2, y + sy / 2, z + sz / 2, color);
    }

    /** кістка від точки до точки */
    void bone(float x0, float y0, float z0, float x1, float y1, float z1, float w, int color) {
        float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 0.01f) return;
        push();
        move(x0, y0, z0);
        pose.mulPose(new org.joml.Quaternionf().rotationTo(1, 0, 0, dx / len, dy / len, dz / len));
        // два бруски під 45° дають майже круглий переріз
        float r = w * 0.47f;
        box(-w * 0.25f, -r, -r, len + w * 0.25f, r, r, color);
        roll((float) (Math.PI / 4));
        box(-w * 0.25f, -r, -r, len + w * 0.25f, r, r, color);
        pop();
    }

    /** плавна крива, як quadraticCurveTo у браузерній грі */
    void curve(float x0, float y0, float z0, float cx, float cy, float cz, float x1, float y1, float z1, float w, int color) {
        float px = x0, py = y0, pz = z0;
        for (int i = 1; i <= 4; i++) {
            float t = i / 4f, a = (1 - t) * (1 - t), b = 2 * (1 - t) * t, c = t * t;
            float x = a * x0 + b * cx + c * x1, y = a * y0 + b * cy + c * y1, z = a * z0 + b * cz + c * z1;
            bone(px, py, pz, x, y, z, w, color);
            px = x;
            py = y;
            pz = z;
        }
    }

    /** круглий диск (щит, калюжа) зі смужок у площині XZ */
    void disc(float r, float y0, float y1, int color) {
        for (int i = 0; i < 10; i++) {
            float z0 = -r + i * r / 5, z1 = z0 + r / 5, m = (z0 + z1) / 2;
            float half = (float) Math.sqrt(r * r - m * m);
            box(-half, y0, z0, half, y1, z1, color);
        }
    }

    /** куля з п'яти шарів */
    void ball(float x, float y, float z, float r, int color) {
        float[] levels = {-1f, -0.78f, -0.4f, 0.4f, 0.78f, 1f};
        float[] widths = {0.45f, 0.78f, 0.98f, 0.78f, 0.45f};
        for (int i = 0; i < widths.length; i++) {
            float w = r * widths[i], narrow = w * 0.6f;
            box(x - w, y + r * levels[i], z - narrow, x + w, y + r * levels[i + 1], z + narrow, color);
            box(x - narrow, y + r * levels[i], z - w, x + narrow, y + r * levels[i + 1], z + w, color);
        }
    }

    // ---------- голови ----------

    void head(Kind kind, int body) {
        ball(0, 0, 0, 8.2f, body);
        switch (kind) {
            case MINER -> {
                cube(0, 8, 0, 16, 6, 16, 0xD9A520);
                cube(2, 5.5f, 0, 18, 2, 17, 0xA97808);
                cube(8.5f, 8, 0, 2, 5, 5, 0xFFF3B0);
            }
            case SPEAR -> {
                cube(-1, 3, 0, 17, 13, 16, 0x8D949C);
                cube(7.6f, -1, 0, 1.2f, 4, 12, 0x0B0807);
                cube(7.6f, -4, 0, 1.2f, 6, 2.5f, 0x0B0807);
                cube(7.9f, 4, 0, 1.4f, 2, 17, 0xD9B45B);
                cube(-2, 12, 0, 18, 6, 3, 0xA8161B);
                cube(-10, 8, 0, 6, 8, 3, 0x7A0F14);
            }
            case MAGE -> {
                int hood = body == 0x7D1C16 ? 0x4A1018 : body == 0x15191D ? 0x241B36 : body;
                ball(-2.2f, 1.5f, 0, 10, hood);
                bone(-4, 7, 0, -14, 11, 0, 7, hood);
                bone(-13, 10.5f, 0, -19, 6, 0, 4, hood);
                cube(5.6f, -0.5f, 0, 4, 12, 11, 0x07060A);
                bone(7, 7, -7, 9, 7.5f, 0, 2.6f, hood);
                bone(9, 7.5f, 0, 7, 7, 7, 2.6f, hood);
                bone(7, 7, -7, 6, -7, -6.5f, 2.6f, hood);
                bone(7, 7, 7, 6, -7, 6.5f, 2.6f, hood);
                cube(8, 1.5f, 2.6f, 0.8f, 1.4f, 2.4f, 0x6FF3FF);
                cube(8, 1.5f, -2.6f, 0.8f, 1.4f, 2.4f, 0x6FF3FF);
                bone(7.5f, -5, 0, 8.5f, -11, 0, 4.5f, 0xB8B4AA);
                bone(8.5f, -11, 0, 7.5f, -17, 0, 2.6f, 0xB8B4AA);
                bone(7.5f, -4, 2.5f, 7.5f, -12, 3.5f, 2, 0xC9C5BB);
                bone(7.5f, -4, -2.5f, 7.5f, -12, -3.5f, 2, 0xC9C5BB);
            }
            case GIANT -> {
                // голова вже намальована кулею; додаємо обличчя
                cube(6.5f, 3, 0, 4, 3, 13, body);
                cube(5, -5, 0, 7, 6, 11, body);
                cube(8.4f, 0.8f, 3, 0.8f, 1.6f, 2.6f, 0xFFB347);
                cube(8.4f, 0.8f, -3, 0.8f, 1.6f, 2.6f, 0xFFB347);
                cube(8.8f, -4.5f, 0, 0.8f, 1.2f, 7, 0x2A1410);
                cube(9, -3.6f, 2.5f, 0.8f, 2.2f, 1.2f, 0xD8CFB8);
                cube(9, -3.6f, -2.5f, 0.8f, 2.2f, 1.2f, 0xD8CFB8);
                bone(2, 8, -3, -6, 6, -4, 2.2f, 0x3A2A20);
                bone(2, 8, 3, -6, 6, 4, 2.2f, 0x3A2A20);
            }
            case MINION -> {
                cube(5, -1, 0, 6, 13, 12, 0xB9A98A);
                cube(8.3f, 1, 3, 1, 3, 3, 0x111111);
                cube(8.3f, 1, -3, 1, 3, 3, 0x111111);
                cube(8.3f, -4, 0, 1, 1.4f, 8, 0x111111);
            }
            default -> {}
        }
    }

    // ---------- зброя: руків'я в нулі, вістря вздовж +x ----------

    void weapon(Kind kind) {
        switch (kind) {
            case SWORD -> {
                bone(-7, 0, 0, 3, 0, 0, 3.2f, 0x3A2014);
                bone(-6, 0, 0, -5.1f, 0, 0, 3.9f, 0x6A3A22);
                bone(-4.2f, 0, 0, -3.3f, 0, 0, 3.9f, 0x6A3A22);
                bone(-2.4f, 0, 0, -1.5f, 0, 0, 3.9f, 0x6A3A22);
                bone(-0.6f, 0, 0, 0.3f, 0, 0, 3.9f, 0x6A3A22);
                bone(1.2f, 0, 0, 2.1f, 0, 0, 3.9f, 0x6A3A22);
                box(-11, -2.5f, -2, -8, 2.5f, 2, 0xD9B45B);
                box(-10, -1.5f, -2.4f, -9, 1.5f, 2.4f, 0xC0392B);
                box(2.5f, -4, -2, 6, 4, 2, 0x9C7A2E);
                bone(4, 3, 0, 3, 8, 0, 2.6f, 0xD9B45B);
                bone(3, 8, 0, 7, 9.5f, 0, 2, 0xF6DC8C);
                bone(4, -3, 0, 3, -8, 0, 2.6f, 0xD9B45B);
                bone(3, -8, 0, 7, -9.5f, 0, 2, 0xF6DC8C);
                box(3, -1.6f, -2.5f, 5.5f, 1.6f, 2.5f, 0x3A86D8);
                box(6, -3.4f, -0.8f, 27, 3.4f, 0.8f, 0xC9D3DA);
                box(6, -3.9f, -0.4f, 27, -3.4f, 0.4f, 0xF4F8FA);
                box(6, 3.4f, -0.4f, 27, 3.9f, 0.4f, 0xF4F8FA);
                box(27, -2.8f, -0.75f, 31, 2.8f, 0.75f, 0xC9D3DA);
                box(31, -2.1f, -0.7f, 34.5f, 2.1f, 0.7f, 0xC9D3DA);
                box(34.5f, -1.3f, -0.6f, 37, 1.3f, 0.6f, 0xF4F8FA);
                box(37, -0.6f, -0.5f, 38.5f, 0.6f, 0.5f, 0xF4F8FA);
                box(7, -0.9f, -1.05f, 29, 0.9f, 1.05f, 0x6E7C87);
                box(9, -0.3f, -1.2f, 26, 0.3f, 1.2f, 0xD9B45B);
            }
            case SPEAR -> {
                bone(-22, 0, 0, 36, 0, 0, 2.6f, 0x6B4A2A);
                bone(-23, 0, 0, -19, 0, 0, 3.6f, 0x9C7A2E);
                bone(-26, 0, 0, -23, 0, 0, 1.8f, 0xC9D3DA);
                bone(-6, 0, 0, -5.1f, 0, 0, 3.4f, 0x3A2014);
                bone(-4, 0, 0, -3.1f, 0, 0, 3.4f, 0x3A2014);
                bone(-2, 0, 0, -1.1f, 0, 0, 3.4f, 0x3A2014);
                bone(0, 0, 0, 0.9f, 0, 0, 3.4f, 0x3A2014);
                bone(2, 0, 0, 2.9f, 0, 0, 3.4f, 0x3A2014);
                bone(4, 0, 0, 4.9f, 0, 0, 3.4f, 0x3A2014);
                bone(33, 0, 0, 39, 0, 0, 4.6f, 0xD9B45B);
                bone(35, 0, 0, 36, 0, 0, 5.6f, 0xF6DC8C);
                bone(39, 2, 0, 44, 7, 0, 1.8f, 0xD9B45B);
                bone(39, -2, 0, 44, -7, 0, 1.8f, 0xD9B45B);
                box(39, -2.6f, -0.9f, 42, 2.6f, 0.9f, 0xC9D3DA);
                box(42, -4.6f, -0.8f, 46, 4.6f, 0.8f, 0xC9D3DA);
                box(46, -3.6f, -0.75f, 50, 3.6f, 0.75f, 0xC9D3DA);
                box(50, -2.4f, -0.65f, 54, 2.4f, 0.65f, 0xC9D3DA);
                box(54, -1.2f, -0.55f, 57, 1.2f, 0.55f, 0xF4F8FA);
                box(40, -0.45f, -1.15f, 54, 0.45f, 1.15f, 0x6E7C87);
                bone(35, -2, 0, 33, -8, 1, 2.4f, 0xB3261E);
                bone(33, -8, 1, 28, -13, 0, 1.8f, 0xB3261E);
                bone(35, -2, 0, 30, -7, -1, 1.6f, 0x7A0F14);
                bone(30, -7, -1, 27, -9, -1, 1.2f, 0x7A0F14);
            }
            case MINER -> {
                bone(-4, 0, 0, 23, 0, 0, 3.4f, 0x6B4A2A);
                bone(-6, 0, 0, -3, 0, 0, 4.4f, 0x9C7A2E);
                bone(-2, 0, 0, -1.1f, 0, 0, 4.1f, 0x6A3A22);
                bone(0.25f, 0, 0, 1.15f, 0, 0, 4.1f, 0x6A3A22);
                bone(2.5f, 0, 0, 3.4f, 0, 0, 4.1f, 0x6A3A22);
                bone(4.75f, 0, 0, 5.65f, 0, 0, 4.1f, 0x6A3A22);
                box(17, -4.5f, -3, 24.5f, 4.5f, 3, 0x59626B);
                box(18, -5, -2.4f, 19.5f, 5, 2.4f, 0xD9B45B);
                box(22, -5, -2.4f, 23.5f, 5, 2.4f, 0xD9B45B);
                bone(21, 3, 0, 22, 9, 0, 3.6f, 0xC9D3DA);
                bone(22, 9, 0, 19, 14, 0, 2.6f, 0xC9D3DA);
                bone(19, 14, 0, 15.5f, 17, 0, 1.4f, 0xF4F8FA);
                bone(21, -3, 0, 22, -9, 0, 3.6f, 0xC9D3DA);
                bone(22, -9, 0, 19, -14, 0, 2.6f, 0xC9D3DA);
                bone(19, -14, 0, 15.5f, -17, 0, 1.4f, 0xF4F8FA);
                box(24.5f, -1.6f, -1.6f, 27, 1.6f, 1.6f, 0xF6DC8C);
                box(19.5f, -1.6f, -3.3f, 22, 1.6f, 3.3f, 0x35D0A0);
            }
            case BOW -> {
                bone(12, 0, 0, 11, 6, 0, 3.6f, 0x6B4A2A);
                bone(11, 6, 0, 8, 12, 0, 3, 0x8A6236);
                bone(8, 12, 0, 3, 15.5f, 0, 2.4f, 0x8A6236);
                bone(3, 15.5f, 0, 1, 18, 0, 1.8f, 0xD9B45B);
                bone(1, 18, 0, 3.5f, 20.5f, 0, 1.4f, 0xF6DC8C);
                bone(10.6f, 7, 0, 9.8f, 8.6f, 0, 4, 0xD9B45B);
                bone(8.2f, 11.6f, 0, 7, 13, 0, 3.4f, 0xB3261E);
                bone(12, 0, 0, 11, -6, 0, 3.6f, 0x6B4A2A);
                bone(11, -6, 0, 8, -12, 0, 3, 0x8A6236);
                bone(8, -12, 0, 3, -15.5f, 0, 2.4f, 0x8A6236);
                bone(3, -15.5f, 0, 1, -18, 0, 1.8f, 0xD9B45B);
                bone(1, -18, 0, 3.5f, -20.5f, 0, 1.4f, 0xF6DC8C);
                bone(10.6f, -7, 0, 9.8f, -8.6f, 0, 4, 0xD9B45B);
                bone(8.2f, -11.6f, 0, 7, -13, 0, 3.4f, 0xB3261E);
                box(9.8f, -3.6f, -2.3f, 14, 3.6f, 2.3f, 0x3A2014);
                box(9.6f, -4.4f, -2.5f, 14.2f, -3.4f, 2.5f, 0xD9B45B);
                box(9.6f, 3.4f, -2.5f, 14.2f, 4.4f, 2.5f, 0xD9B45B);
                box(13.8f, -1.2f, -1.2f, 15.2f, 1.2f, 1.2f, 0x35D0A0);
            }
            case MAGE -> {
                bone(-16, 0, 0, 0, 1.2f, 0, 3, 0x4A3222);
                bone(0, 1.2f, 0, 16, -0.8f, 0, 3.4f, 0x3D2A1C);
                bone(16, -0.8f, 0, 30, 0, 0, 3.6f, 0x4A3222);
                bone(-19, 0, 0, -16, 0, 0, 3.8f, 0x9C7A2E);
                bone(10, 0, 0, 12, 0, 0, 4.6f, 0xD9B45B);
                bone(27, 0, 0, 30, 0, 0, 5, 0xD9B45B);
                bone(-6, 0, 0, -5.1f, 0, 0, 4, 0x3A2014);
                bone(-4, 0, 0, -3.1f, 0, 0, 4, 0x3A2014);
                bone(-2, 0, 0, -1.1f, 0, 0, 4, 0x3A2014);
                bone(0, 0, 0, 0.9f, 0, 0, 4, 0x3A2014);
                bone(2, 0, 0, 2.9f, 0, 0, 4, 0x3A2014);
                bone(29, 0, 0, 36, -6, 0, 2, 0x2E2016);
                bone(36, -6, 0, 43, -2, 0, 1.5f, 0x9C7A2E);
                bone(29, 0, 0, 36, 0, -6, 2, 0x2E2016);
                bone(29, 0, 0, 36, 6, 0, 2, 0x2E2016);
                bone(36, 6, 0, 43, 2, 0, 1.5f, 0x9C7A2E);
                bone(29, 0, 0, 36, 0, 6, 2, 0x2E2016);
                box(32.5f, -2.3f, -2.3f, 41.5f, 2.3f, 2.3f, 0x3FD8F0);
                box(34, -3.3f, -3.3f, 40, 3.3f, 3.3f, 0x8CF2FF);
                box(31, -1.1f, -1.1f, 43.5f, 1.1f, 1.1f, 0xE4FDFF);
            }
            case GIANT -> {
                bone(-4, 0, 0, 18, 0, 0, 5.5f, 0x4E331D);
                bone(-7, 0, 0, -3, 0, 0, 7, 0x59626B);
                bone(-1, 0, 0, -0.1f, 0, 0, 6.6f, 0x6A3A22);
                bone(1.333f, 0, 0, 2.233f, 0, 0, 6.6f, 0x6A3A22);
                bone(3.667f, 0, 0, 4.567f, 0, 0, 6.6f, 0x6A3A22);
                bone(6, 0, 0, 6.9f, 0, 0, 6.6f, 0x6A3A22);
                bone(8.333f, 0, 0, 9.233f, 0, 0, 6.6f, 0x6A3A22);
                bone(10.667f, 0, 0, 11.567f, 0, 0, 6.6f, 0x6A3A22);
                bone(16, 0, 0, 30, 0, 0, 9, 0x5E3F24);
                bone(28, 0, 0, 44, 0, 0, 13, 0x6B492A);
                bone(30.5f, 0, 0, 33.5f, 0, 0, 14.6f, 0x59626B);
                bone(40, 0, 0, 43, 0, 0, 14.6f, 0x59626B);
                bone(31.7f, 0, 0, 32.3f, 0, 0, 14.9f, 0x6E7C87);
                bone(41.2f, 0, 0, 41.8f, 0, 0, 14.9f, 0x6E7C87);
                bone(35.5f, 6, 0, 35.5f, 10, 0, 2.6f, 0xC9D3DA);
                bone(35.5f, 10, 0, 35.5f, 12, 0, 1.1f, 0xF4F8FA);
                bone(35.5f, -6, 0, 35.5f, -10, 0, 2.6f, 0xC9D3DA);
                bone(35.5f, -10, 0, 35.5f, -12, 0, 1.1f, 0xF4F8FA);
                bone(35.5f, 0, 6, 35.5f, 0, 10, 2.6f, 0xC9D3DA);
                bone(35.5f, 0, 10, 35.5f, 0, 12, 1.1f, 0xF4F8FA);
                bone(35.5f, 0, -6, 35.5f, 0, -10, 2.6f, 0xC9D3DA);
                bone(35.5f, 0, -10, 35.5f, 0, -12, 1.1f, 0xF4F8FA);
                bone(38.5f, 6, 0, 38.5f, 10, 0, 2.6f, 0xC9D3DA);
                bone(38.5f, 10, 0, 38.5f, 12, 0, 1.1f, 0xF4F8FA);
                bone(38.5f, -6, 0, 38.5f, -10, 0, 2.6f, 0xC9D3DA);
                bone(38.5f, -10, 0, 38.5f, -12, 0, 1.1f, 0xF4F8FA);
                bone(38.5f, 0, 6, 38.5f, 0, 10, 2.6f, 0xC9D3DA);
                bone(38.5f, 0, 10, 38.5f, 0, 12, 1.1f, 0xF4F8FA);
                bone(38.5f, 0, -6, 38.5f, 0, -10, 2.6f, 0xC9D3DA);
                bone(38.5f, 0, -10, 38.5f, 0, -12, 1.1f, 0xF4F8FA);
                box(44.5f, -4, -4, 46.5f, 4, 4, 0xC39A68);
                box(46, -2, -2, 47, 2, 2, 0x8A6236);
                bone(36, 4, 3, 41, 11, 8, 3, 0x4E331D);
                bone(44, 1, -3, 50, 3, -7, 2.6f, 0x4E331D);
            }
            case MINION -> {
                bone(-4, 0, 0, 3, 0, 0, 2.8f, 0x3A2014);
                bone(-3, 0, 0, -2.1f, 0, 0, 3.4f, 0x6A3A22);
                bone(-1.333f, 0, 0, -0.433f, 0, 0, 3.4f, 0x6A3A22);
                bone(0.333f, 0, 0, 1.233f, 0, 0, 3.4f, 0x6A3A22);
                box(-6, -1.6f, -1.4f, -4, 1.6f, 1.4f, 0x9C7A2E);
                box(2.5f, -4, -1.3f, 4.5f, 4, 1.3f, 0x59626B);
                box(4.5f, -2.8f, -0.7f, 14, 2.8f, 0.7f, 0x9AA5A0);
                box(14, -1.6f, -0.6f, 19, 3.4f, 0.6f, 0x9AA5A0);
                box(19, 0.6f, -0.5f, 22, 2.6f, 0.5f, 0xF4F8FA);
                box(5, -0.4f, -0.9f, 15, 0.4f, 0.9f, 0x6BFF8A);
            }
        }
    }

    /** круглий щит, лежить плазом у площині XZ */
    void shield(int color) {
        disc(13, -2.6f, -1.6f, 0x432C18);
        disc(12.2f, -1.6f, 0, 0xC9D3DA);
        disc(10.6f, 0, 1.2f, color);
        disc(6.2f, 1.2f, 1.5f, 0xD9B45B);
        disc(5, 1.5f, 1.7f, color);
        for (int i = 0; i < 8; i++) {
            float a = i * (float) Math.PI / 4;
            cube((float) Math.cos(a) * 11.4f, 0.7f, (float) Math.sin(a) * 11.4f, 1.6f, 1.4f, 1.6f, 0xF6DC8C);
        }
        for (int i = 0; i < 4; i++) {
            float a = i * (float) Math.PI / 2 + (float) Math.PI / 4;
            bone(0, 1.5f, 0, (float) Math.cos(a) * 9, 1.5f, (float) Math.sin(a) * 9, 1.2f, 0xD9B45B);
        }
        disc(3.6f, 1.2f, 2.4f, 0xD9B45B);
        disc(2.2f, 2.4f, 3, 0xF6DC8C);
    }

    /** стріла: вістря в нулі, хвіст у напрямку +x */
    void arrow(float len) {
        bone(3, 0, 0, len, 0, 0, 1.3f, 0x8A6236);
        box(0, -0.7f, -0.7f, 2, 0.7f, 0.7f, 0xF4F8FA);
        box(2, -1.6f, -0.6f, 3.6f, 1.6f, 0.6f, 0xC9D3DA);
        box(3.6f, -2.2f, -0.5f, 4.6f, 2.2f, 0.5f, 0xC9D3DA);
        box(len - 7, -2, -0.3f, len - 3, 2, 0.3f, 0xB3261E);
        box(len - 5, -2.8f, -0.3f, len - 1, 2.8f, 0.3f, 0xB3261E);
        box(len - 7, -0.3f, -2, len - 3, 0.3f, 2, 0xF2F2F2);
        box(len - 5, -0.3f, -2.8f, len - 1, 0.3f, 2.8f, 0xF2F2F2);
        bone(len - 1, 0, 0, len, 0, 0, 2, 0xD9B45B);
    }
}
