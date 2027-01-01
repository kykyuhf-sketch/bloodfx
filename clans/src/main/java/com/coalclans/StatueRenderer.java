package com.coalclans;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.WeakHashMap;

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
        statue(b, e, kind, color, part, e.tickCount + partial);
        if (stage == 3) {
            flame(b, e, 6, 40, -16, 7);
            flame(b, e, -20, 24, 18, 5);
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

        if (!e.isAlive()) {
            super.render(e, yaw, partial, pose, buffers, light);
            return;
        }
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

    /** камінь статуї, що ще тримається, і уламки, які вже відкололися */
    private static final class Piece {
        /** центр, половина довжини, товщина */
        final float x, y, z, hx, hy, hz, w, breakAt;
        final int color;

        Piece(float x, float y, float z, float hx, float hy, float hz, float w, int color, float breakAt) {
            this.x = x; this.y = y; this.z = z;
            this.hx = hx; this.hy = hy; this.hz = hz;
            this.w = w; this.color = color; this.breakAt = breakAt;
        }
    }

    private static final int STONE = 0x8E8F96, DARK = 0x72737B, LIGHT = 0xA4A5AC;
    private static final float SCALE = 2.1f, BASE = 22;
    /** коли відколовся кожен уламок (у тіках) */
    private final Map<Statue, Map<Integer, Float>> broken = new WeakHashMap<>();

    /** кінцівка з кількох кам'яних шматків; координати як у бійця, до збільшення */
    private static void bone(List<Piece> out, float x0, float y0, float z0, float x1, float y1, float z1, float w, int parts, float breakAt) {
        for (int i = 0; i < parts; i++) {
            float a = (i + .5f) / parts, half = .5f / parts;
            int shade = i % 3 == 0 ? STONE : i % 3 == 1 ? DARK : LIGHT;
            out.add(new Piece((x0 + (x1 - x0) * a) * SCALE, BASE + (y0 + (y1 - y0) * a) * SCALE, (z0 + (z1 - z0) * a) * SCALE,
                (x1 - x0) * half * SCALE, (y1 - y0) * half * SCALE, (z1 - z0) * half * SCALE, w * SCALE, shade,
                breakAt - i * .015f));
        }
    }

    private static List<Piece> body(Kind kind, int design) {
        List<Piece> out = new ArrayList<>();
        boolean upright = kind == Kind.SPEAR || kind == Kind.MAGE;
        float ex = 11, ey = upright ? 33 : 44, hx = upright ? 14 : 9, hy = upright ? 34 : 57;
        // ноги тримаються до самого кінця
        bone(out, -9, 0, -4, -5, 11, -4, 6.5f, 2, .001f);
        bone(out, -5, 11, -4, 0, 22, -2, 6.5f, 2, .08f);
        bone(out, 9, 0, 4, 7, 11, 4, 6.5f, 2, .001f);
        bone(out, 7, 11, 4, 0, 22, 2, 6.5f, 2, .08f);
        bone(out, 0, 22, 0, .5f, 31, 0, 9, 2, .1f);
        bone(out, .5f, 31, 0, 1, 42, 0, 9, 2, .2f);
        // ліва рука
        bone(out, 1, 39, -4, -2, 31, -11, 5, 2, .7f);
        bone(out, -2, 31, -11, 3, 24, -7, 5, 2, .72f);
        // права, зі зброєю
        bone(out, 1, 39, 4, ex, ey, 9, 5, 2, .45f);
        bone(out, ex, ey, 9, hx, hy, 9, 5, 2, .5f);
        // шматки плеча й грудей відколюються першими
        bone(out, 2, 40, -5, 5, 36, -5, 4, 1, .92f);
        bone(out, 4, 33, 3, 5, 29, 4, 3.5f, 1, .82f);
        bone(out, 3, 24, -3, 4, 20, -4, 3.5f, 1, .62f);
        extras(out, design);
        return out;
    }

    private static final int CROWN = 0xD9B45B, GEM = 0xB3261E;

    /** деталь із власним кольором */
    private static void part(List<Piece> out, float x0, float y0, float z0, float x1, float y1, float z1, float w, int color, float breakAt) {
        out.add(new Piece((x0 + x1) / 2 * SCALE, BASE + (y0 + y1) / 2 * SCALE, (z0 + z1) / 2 * SCALE,
            (x1 - x0) / 2 * SCALE, (y1 - y0) / 2 * SCALE, (z1 - z0) / 2 * SCALE, w * SCALE, color, breakAt));
    }

    private static void extras(List<Piece> out, int design) {
        if (design == 1) {
            // корона: обруч і зубці
            for (int i = 0; i < 8; i++) {
                float a = i * Mth.HALF_PI / 2, b = a + Mth.HALF_PI / 2;
                float x0 = 1 + Mth.cos(a) * 7.5f, z0 = Mth.sin(a) * 7.5f, x1 = 1 + Mth.cos(b) * 7.5f, z1 = Mth.sin(b) * 7.5f;
                part(out, x0, 59, z0, x1, 59, z1, 3, CROWN, .3f + i * .03f);
                part(out, x0, 60, z0, x0, 65, z0, 1.8f, i % 2 == 0 ? CROWN : GEM, .32f + i * .03f);
            }
            // кам'яна королівська мантія
            for (int i = -2; i <= 2; i++) {
                part(out, -3, 40, i * 3.2f, -14, 5, i * 6f, 4, i % 2 == 0 ? DARK : STONE, .78f - Math.abs(i) * .18f);
            }
        } else if (design == 2) {
            for (int s = -1; s <= 1; s += 2) {
                part(out, -3, 38, s * 4, -10, 52, s * 18, 4.5f, STONE, .3f);
                part(out, -10, 52, s * 18, -12, 60, s * 32, 3.5f, LIGHT, .6f);
                for (int i = 0; i < 5; i++) {
                    float k = i / 4f, x = -6 - 6 * k, y = 45 + 15 * k, z = s * (11 + 21 * k);
                    part(out, x, y, z, x - 3, y - 20 + 5 * k, z + s * 4, 2.8f, i % 2 == 0 ? LIGHT : DARK, .9f - i * .09f);
                }
            }
        }
    }

    /** вісім шматків, на які розколюється голова */
    private static List<Piece> skull() {
        List<Piece> out = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            float dx = (i & 1) == 0 ? -4 : 4, dy = (i & 2) == 0 ? -4 : 4, dz = (i & 4) == 0 ? -4 : 4;
            out.add(new Piece((1 + dx) * SCALE, BASE + (52 + dy) * SCALE, dz * SCALE, 1.5f * SCALE, 0, 0, 7.5f * SCALE,
                i % 2 == 0 ? STONE : LIGHT, .25f));
        }
        return out;
    }

    private void statue(Brush b, Statue e, Kind kind, int color, float part, float now) {
        Map<Integer, Float> times = broken.get(e);
        // якщо статую вже побачили побитою, уламки одразу лежать
        boolean first = times == null;
        if (first) {
            times = new HashMap<>();
            broken.put(e, times);
        }
        List<Piece> pieces = body(kind, e.design());
        List<Piece> head = skull();
        int index = 0;
        for (Piece p : pieces) piece(b, e, p, index++, part, now, times, first, true);
        boolean headOn = part >= .25f;
        if (headOn) {
            b.push();
            b.move(SCALE, BASE + 52 * SCALE, 0);
            b.pose.scale(SCALE, SCALE, SCALE);
            b.head(kind, STONE);
            b.pop();
        }
        for (Piece p : head) piece(b, e, p, index++, part, now, times, first, !headOn);

        boolean upright = kind == Kind.SPEAR || kind == Kind.MAGE;
        loose(b, e, index++, part < .55f, now, times, first, (upright ? 14 : 9) * SCALE, BASE + (upright ? 34 : 57) * SCALE, 9 * SCALE,
            kind == Kind.BOW ? 0 : upright ? Mth.HALF_PI : 1.25f, kind, color);
        if (kind == Kind.SPEAR) {
            loose(b, e, index, part < .68f, now, times, first, 6 * SCALE, BASE + 28 * SCALE, -11 * SCALE, -Mth.HALF_PI, null, color);
        }
        // другий клинок у лівій руці (у списника там щит)
        if (e.design() == 3 && kind != Kind.SPEAR) {
            loose(b, e, index + 1, part < .68f, now, times, first, 3 * SCALE, BASE + 24 * SCALE, -7 * SCALE, 1.25f, Kind.SWORD, color);
        }
        // тріщини, поки торс цілий
        if (part < .75f && part >= .2f) {
            crack(b, BASE + 40 * SCALE, -2, BASE + 35 * SCALE, 4, BASE + 30 * SCALE, -2, BASE + 26 * SCALE, 2);
        }
    }

    private static float floor(float x, float z) {
        if (Math.abs(x) <= 24 && Math.abs(z) <= 28) return 22;
        return Math.abs(x) <= 30 && Math.abs(z) <= 34 ? 10 : 0;
    }

    private static void piece(Brush b, Statue e, Piece p, int index, float part, float now,
                              Map<Integer, Float> times, boolean first, boolean draw) {
        if (part >= p.breakAt) {
            times.remove(index);
            if (draw) b.bone(p.x - p.hx, p.y - p.hy, p.z - p.hz, p.x + p.hx, p.y + p.hy, p.z + p.hz, p.w, p.color);
            return;
        }
        float since = times.computeIfAbsent(index, i -> first ? now - 1000 : now);
        float t = (now - since) / 20f;
        Random r = new Random(e.getUUID().getLeastSignificantBits() + index * 7919L);
        float vx = r.nextFloat() * 90 - 25, vz = r.nextFloat() * 100 - 50, vy = r.nextFloat() * 40;
        // падіння: час до удару об землю там, куди шматок долетить
        float flight = .2f, x = p.x, z = p.z, rest = p.w / 2;
        for (int i = 0; i < 3; i++) {
            x = p.x + vx * flight;
            z = p.z + vz * flight;
            rest = floor(x, z) + p.w / 2;
            float height = Math.max(0, p.y - rest);
            flight = (vy + (float) Math.sqrt(vy * vy + 640 * height)) / 320;
        }
        float k = Math.min(1, t / Math.max(.05f, flight)), tt = Math.min(t, flight);
        x = p.x + vx * tt;
        z = p.z + vz * tt;
        float y = k >= 1 ? rest : p.y + vy * tt - 160 * tt * tt;
        // у польоті шматок перевертається й лягає плазом
        float length = (float) Math.sqrt(p.hx * p.hx + p.hy * p.hy + p.hz * p.hz);
        float yaw = r.nextFloat() * Mth.TWO_PI, tumble = k * (Mth.PI * (1 + r.nextInt(2)));
        float hx = Mth.lerp(k, p.hx, Mth.cos(yaw) * length);
        float hy = Mth.lerp(k, p.hy, 0) + Mth.sin(tumble) * length;
        float hz = Mth.lerp(k, p.hz, Mth.sin(yaw) * length);
        b.bone(x - hx, y - hy, z - hz, x + hx, y + hy, z + hz, p.w, p.color);
    }

    /** зброя та щит відламуються цілими */
    private static void loose(Brush b, Statue e, int index, boolean off, float now, Map<Integer, Float> times, boolean first,
                              float x, float y, float z, float angle, Kind weapon, int color) {
        float k = 0;
        if (off) {
            float since = times.computeIfAbsent(index, i -> first ? now - 1000 : now);
            float t = (now - since) / 20f;
            float fall = (float) Math.sqrt(Math.max(1, y - 24) / 160);
            k = Math.min(1, t / fall);
            x += 50 * k;
            z += Math.signum(z) * 24 * k;
            y = Mth.lerp(k * k, y, floor(x, z) + 6);
        } else {
            times.remove(index);
        }
        b.push();
        b.move(x, y, z);
        b.turn(Mth.lerp(k, angle, weapon == null ? 0 : Mth.PI));
        b.pose.scale(SCALE, SCALE, SCALE);
        if (weapon == null) {
            b.shield(color);
        } else {
            b.roll(Mth.HALF_PI * k);
            b.weapon(weapon);
        }
        b.pop();
    }

    private static void crack(Brush b, float... yz) {
        for (int i = 0; i + 3 < yz.length; i += 2) b.bone(11, yz[i], yz[i + 1], 11, yz[i + 2], yz[i + 3], 1.6f, 0x2A2A30);
    }

    private static void flame(Brush b, Statue e, float x, float y, float z, float r) {
        float wave = Mth.sin(e.tickCount * .6f + z);
        b.cube(x, y + r, z, r * 1.6f, r * 2, r * 1.6f, 0xFF8A1F);
        b.cube(x + wave * 2, y + r * 2.4f, z, r, r * 1.4f, r, 0xFFB02A);
        b.cube(x, y + r * .7f, z, r * 1.8f, r, r, 0xFFE08A);
    }
}
