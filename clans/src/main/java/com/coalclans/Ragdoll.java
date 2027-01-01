package com.coalclans;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.WeakHashMap;

/** Тіло або зброя як точки, з'єднані жорсткими зв'язками: падають і лягають на блоки самі. Тільки клієнт. */
final class Ragdoll {
    static final int HEAD = 0, NECK = 1, PELVIS = 2, ELBOW_B = 3, HAND_B = 4, ELBOW_F = 5, HAND_F = 6,
        KNEE_L = 7, FOOT_L = 8, KNEE_R = 9, FOOT_R = 10;
    private static final float DT = 1 / 60f, GRAVITY = 900;

    record Body(Ragdoll body, Ragdoll weapon) {}

    static final Map<Stickman, Body> BODIES = new WeakHashMap<>();

    final double ox, oy, oz;
    final float yaw, unit;
    private final float[][] p, prev, older;
    private final float[] radius;
    private final List<float[]> links = new ArrayList<>();
    private int steps;
    private float alpha = 1;

    private Ragdoll(double ox, double oy, double oz, float yaw, float unit, float[][] points, float[] radius) {
        this.ox = ox;
        this.oy = oy;
        this.oz = oz;
        this.yaw = yaw;
        this.unit = unit;
        this.radius = radius;
        p = points;
        prev = new float[p.length][];
        older = new float[p.length][];
        for (int i = 0; i < p.length; i++) {
            prev[i] = p[i].clone();
            older[i] = p[i].clone();
        }
    }

    private void link(int a, int b) { links.add(new float[] {a, b, distance(a, b), 0}); }
    /** не дає двом точкам зійтися ближче: тіло не складається в клубок */
    private void apart(int a, int b, float min) { links.add(new float[] {a, b, min, 1}); }

    private float distance(int a, int b) {
        float x = p[b][0] - p[a][0], y = p[b][1] - p[a][1], z = p[b][2] - p[a][2];
        return (float) Math.sqrt(x * x + y * y + z * z);
    }

    private void push(int i, float vx, float vy, float vz) {
        prev[i][0] -= vx * DT;
        prev[i][1] -= vy * DT;
        prev[i][2] -= vz * DT;
    }

    float[] at(int i) {
        return new float[] {older[i][0] + (p[i][0] - older[i][0]) * alpha, older[i][1] + (p[i][1] - older[i][1]) * alpha,
            older[i][2] + (p[i][2] - older[i][2]) * alpha};
    }

    /** точка у світі: {x, y, z} */
    double[] world(int i) {
        double a = Math.toRadians(yaw);
        float[] q = p[i];
        return new double[] {ox + (-Math.sin(a) * q[0] - Math.cos(a) * q[2]) * unit, oy + q[1] * unit,
            oz + (Math.cos(a) * q[0] - Math.sin(a) * q[2]) * unit};
    }

    /** рахує фізику до заданої секунди після смерті */
    void advance(Level level, float seconds) {
        float exact = Math.min(seconds, 6) / DT;
        int want = (int) Math.ceil(exact);
        while (steps < want) step(level);
        alpha = steps >= 360 ? 1 : Math.max(0, Math.min(1, exact - (steps - 1)));
    }

    private void step(Level level) {
        steps++;
        for (int i = 0; i < p.length; i++) {
            float[] q = p[i], o = prev[i];
            for (int k = 0; k < 3; k++) {
                older[i][k] = q[k];
                float v = (q[k] - o[k]) * .995f;
                o[k] = q[k];
                q[k] += v;
            }
            q[1] -= GRAVITY * DT * DT;
        }
        for (int n = 0; n < 8; n++) {
            for (float[] l : links) {
                float[] a = p[(int) l[0]], b = p[(int) l[1]];
                float x = b[0] - a[0], y = b[1] - a[1], z = b[2] - a[2];
                float d = (float) Math.sqrt(x * x + y * y + z * z);
                if (d < .001f || l[3] == 1 && d >= l[2]) continue;
                float f = (d - l[2]) / d * .5f;
                a[0] += x * f;
                a[1] += y * f;
                a[2] += z * f;
                b[0] -= x * f;
                b[1] -= y * f;
                b[2] -= z * f;
            }
        }
        for (int i = 0; i < p.length; i++) collide(level, i);
    }

    private void collide(Level level, int i) {
        float[] q = p[i], o = prev[i];
        double[] w = world(i);
        // стіна: точка зайшла в блок, на який не можна "стати"
        BlockPos at = BlockPos.containing(w[0], w[1], w[2]);
        VoxelShape shape = level.getBlockState(at).getCollisionShape(level, at);
        if (!shape.isEmpty() && at.getY() + shape.max(Direction.Axis.Y) - w[1] > .6) {
            q[0] = o[0];
            q[2] = o[2];
            w = world(i);
        }
        float ground = (float) ((Ground.top(level, w[0], w[1], w[2]) - oy) / unit) + radius[i];
        if (q[1] >= ground) return;
        float vy = q[1] - o[1];
        q[1] = ground;
        o[1] = ground + Math.min(0, vy) * .28f;
        // тертя об землю
        o[0] = q[0] - (q[0] - o[0]) * .82f;
        o[2] = q[2] - (q[2] - o[2]) * .82f;
    }

    private static float spread(Random r, float s) { return (r.nextFloat() * 2 - 1) * s; }

    static Body create(Stickman e) {
        Kind kind = e.kind();
        boolean giant = kind == Kind.GIANT;
        Random r = new Random(e.seed() * 31L + 7);
        float unit = kind.scale / 32f, yaw = e.corpseYaw();
        float w = giant ? 9 : 3, limb = giant ? 5 : 2.6f;
        float[][] points = {
            {2, 52, 0}, {2, 42, 0}, {0, 22, 0},
            {-8, 34, -w - 4}, {-10, 24, -w - 5},
            {9, 32, w + 4}, {14, 30, 6},
            {2, 11, -3.5f}, {-6, limb, -3.5f},
            {6, 11, 3.5f}, {8, limb, 3.5f}};
        float[] radius = {giant ? 9 : 8, giant ? 8 : 2.8f, giant ? 8 : 2.8f, limb, limb, limb, limb, limb, limb, limb, limb};
        Ragdoll body = new Ragdoll(e.getX(), e.getY(), e.getZ(), yaw, unit, points, radius);
        boolean headOff = e.headOff();
        body.link(NECK, PELVIS);
        body.link(NECK, ELBOW_B);
        body.link(ELBOW_B, HAND_B);
        body.link(NECK, ELBOW_F);
        body.link(ELBOW_F, HAND_F);
        body.link(PELVIS, KNEE_L);
        body.link(KNEE_L, FOOT_L);
        body.link(PELVIS, KNEE_R);
        body.link(KNEE_R, FOOT_R);
        if (!headOff) {
            body.link(HEAD, NECK);
            body.apart(HEAD, PELVIS, 27);
        }
        body.apart(NECK, KNEE_L, 18);
        body.apart(NECK, KNEE_R, 18);
        body.apart(PELVIS, FOOT_L, 12);
        body.apart(PELVIS, FOOT_R, 12);
        body.apart(KNEE_L, KNEE_R, 5);
        body.apart(PELVIS, HAND_B, 6);
        body.apart(PELVIS, HAND_F, 6);

        // поштовх залежить від того, чим убили; -x означає "від убивці"
        int cause = e.deathCause();
        float big = giant ? .45f : 1;
        float all = 0, up = 0, chest = -30 - r.nextFloat() * 70, knees = 50;
        if (r.nextInt(3) == 0) chest = -chest;
        if (cause == Stickman.ARROW) { all = -50; up = 40; chest = -190; knees = 20; }
        if (cause == Stickman.SMASH) { all = -190 - r.nextFloat() * 90; up = 220 + r.nextFloat() * 90; chest = -110; knees = 0; }
        if (cause == Stickman.BURN) { chest = 40; knees = 70; }
        for (int i = 0; i < points.length; i++) body.push(i, all * big + spread(r, 20), up * big + spread(r, 15), spread(r, 22));
        body.push(NECK, chest * big, 0, spread(r, 40) * big);
        body.push(HEAD, chest * 1.4f * big, 0, spread(r, 40) * big);
        body.push(KNEE_L, knees, 0, -15);
        body.push(KNEE_R, knees, 0, 15);
        if (headOff) body.push(HEAD, spread(r, 110), 190 + r.nextFloat() * 90, spread(r, 90));

        // зброя: дві точки на кінцях, тому перевертається й лягає природно
        float thick = switch (kind) { case GIANT -> 10; case MAGE -> 4; case SPEAR -> 2.5f; default -> 2; };
        float from = switch (kind) { case SPEAR -> -24; case MAGE -> -17; case SWORD -> -10; case BOW -> -3; default -> -6; };
        float to = switch (kind) { case SPEAR -> 55; case GIANT -> 46; case MAGE -> 42; case SWORD -> 37; case BOW -> 14; default -> 22; };
        float[][] ends = {{14 + from, 32, 9}, {14 + to, 32, 9}};
        Ragdoll weapon = new Ragdoll(e.getX(), e.getY(), e.getZ(), yaw, unit, ends, new float[] {thick, thick});
        weapon.link(0, 1);
        float vx = (-40 - r.nextFloat() * 90) * big, vy = (110 + r.nextFloat() * 110) * big, vz = 20 + r.nextFloat() * 60;
        weapon.push(0, vx + spread(r, 40), vy - 60 * big, vz);
        weapon.push(1, vx + spread(r, 120) * big, vy + 150 * big, vz + spread(r, 90) * big);
        return new Body(body, weapon);
    }

    /** відстань від руків'я до нульової точки зброї */
    static float grip(Kind kind) {
        return switch (kind) { case SPEAR -> 24; case MAGE -> 17; case SWORD -> 10; case BOW -> 3; default -> 6; };
    }
}
