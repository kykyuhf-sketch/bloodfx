package com.bloodfx;

import org.joml.Matrix4f;
import org.joml.Quaternionf;

/** One body part made of 1x1x1 pixel cubes. Coordinates are model pixels, y up, front = +z. */
final class Part {
    static final int NONE = 0, FLESH = 1, BONE = 2, BRAIN = 3, HEART = 4, LUNG = 5, LIVER = 6, STOMACH = 7, GUT = 8;
    static final int HEAD = 0, BODY = 1, RIGHT_ARM = 2, LEFT_ARM = 3, RIGHT_LEG = 4, LEFT_LEG = 5;

    final int kind, w, h, d, u, v;
    final boolean mirror;
    final float px, py, pz, ox, oy, oz;
    final int[] mat, hp;
    final int total;
    int alive;
    float rx, ry;

    private Part(int kind, int w, int h, int d, int u, int v, boolean mirror,
                 float px, float py, float pz, float ox, float oy, float oz) {
        this.kind = kind; this.w = w; this.h = h; this.d = d; this.u = u; this.v = v; this.mirror = mirror;
        this.px = px; this.py = py; this.pz = pz; this.ox = ox; this.oy = oy; this.oz = oz;
        mat = new int[w * h * d];
        hp = new int[w * h * d];
        total = w * h * d;
        alive = total;
        for (int i = 0; i < w; i++)
            for (int j = 0; j < h; j++)
                for (int k = 0; k < d; k++) {
                    int m = material(i, j, k);
                    mat[index(i, j, k)] = m;
                    hp[index(i, j, k)] = m == BONE ? 2 : 1;
                }
    }

    static Part[] zombie() {
        return new Part[] {
            new Part(HEAD, 8, 8, 8, 0, 0, false, 0, 24, 0, -4, 0, -4),
            new Part(BODY, 8, 12, 4, 16, 16, false, 0, 12, 0, -4, 0, -2),
            new Part(RIGHT_ARM, 4, 12, 4, 40, 16, false, -6, 22, 0, -2, -10, -2),
            new Part(LEFT_ARM, 4, 12, 4, 40, 16, true, 6, 22, 0, -2, -10, -2),
            new Part(RIGHT_LEG, 4, 12, 4, 0, 16, false, -2, 12, 0, -2, -12, -2),
            new Part(LEFT_LEG, 4, 12, 4, 0, 16, true, 2, 12, 0, -2, -12, -2)
        };
    }

    private int material(int i, int j, int k) {
        boolean surface = i == 0 || j == 0 || k == 0 || i == w - 1 || j == h - 1 || k == d - 1;
        if (surface) return FLESH;
        if (kind == HEAD) {
            boolean skull = i == 1 || j == 1 || k == 1 || i == w - 2 || j == h - 2 || k == d - 2;
            return skull ? BONE : BRAIN;
        }
        if (kind == BODY) {
            if (k == 1 && (i == 3 || i == 4)) return BONE;          // spine
            if (k == 2 && (j == 6 || j == 8 || j == 10)) return BONE; // ribs
            if (j >= 7) return (i == 3 || i == 4) ? HEART : LUNG;
            if (j >= 4) return i <= 3 ? LIVER : STOMACH;
            return GUT;
        }
        return (i == 1 || i == 2) && (k == 1 || k == 2) ? BONE : FLESH;
    }

    int index(int i, int j, int k) {
        return (i * h + j) * d + k;
    }

    boolean solid(int i, int j, int k) {
        return i >= 0 && j >= 0 && k >= 0 && i < w && j < h && k < d && mat[index(i, j, k)] != NONE;
    }

    Quaternionf rotation() {
        return new Quaternionf().rotateY(ry).rotateX(rx);
    }

    /** Part voxel space to entity model space. */
    Matrix4f matrix() {
        return new Matrix4f().translate(px, py, pz).rotate(rotation()).translate(ox, oy, oz);
    }
}
