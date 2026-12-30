package com.bloodfx;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

final class Gore {
    static final Map<Integer, Body> LIVING = new HashMap<>();
    static final List<Body> CORPSES = new ArrayList<>();
    static final List<Debris> DEBRIS = new ArrayList<>();
    private static final RandomSource RANDOM = RandomSource.create();
    private static final int MAX_DEBRIS = 700;

    static void clear() {
        LIVING.clear();
        CORPSES.clear();
        Mobs.clear();
        Sever.clear();
        DEBRIS.clear();
        Blood.clear();
        Guts.clear();
    }

    private record Hit(Part part, int i, int j, int k, double distance) {
    }

    /** First cube crossed by the view ray. Distance is in blocks. */
    private static Hit trace(Body body, Vec3 eye, Vec3 look) {
        Hit best = null;
        Matrix4f world = body.toWorld(eye);
        for (Part part : body.parts) {
            if (part.alive == 0) continue;
            Matrix4f inverse = new Matrix4f(world).mul(part.matrix()).invert();
            Vector3f start = inverse.transformPosition(new Vector3f());
            Vector3f dir = inverse.transformDirection(new Vector3f((float) look.x, (float) look.y, (float) look.z));
            for (double t = 0; t < 4.5; t += 0.01) {
                if (best != null && t >= best.distance) break;
                int i = (int) Math.floor(start.x + dir.x * t);
                int j = (int) Math.floor(start.y + dir.y * t);
                int k = (int) Math.floor(start.z + dir.z * t);
                if (part.solid(i, j, k)) {
                    best = new Hit(part, i, j, k, t);
                    break;
                }
            }
        }
        return best;
    }

    static double distance(Body body, Vec3 eye, Vec3 look) {
        Hit hit = trace(body, eye, look);
        return hit == null ? Double.MAX_VALUE : hit.distance;
    }

    /** Knocks cubes out around the point the player is looking at. */
    static void strike(ClientLevel level, Body body, Vec3 eye, Vec3 look, float radius) {
        Hit hit = trace(body, eye, look);
        if (hit == null) return;
        Part part = hit.part;
        Matrix4f matrix = body.toWorld(eye).mul(part.matrix());
        Vec3 at = Body.point(matrix, hit.i + 0.5f, hit.j + 0.5f, hit.k + 0.5f, eye);
        for (int i = 0; i < part.w; i++)
            for (int j = 0; j < part.h; j++)
                for (int k = 0; k < part.d; k++) {
                    if (!part.solid(i, j, k)) continue;
                    double dx = i - hit.i, dy = j - hit.j, dz = k - hit.k;
                    if (dx * dx + dy * dy + dz * dz > radius * radius) continue;
                    int index = part.index(i, j, k);
                    // organs are not chipped away: they fall out whole once the wound is open
                    if (part.mat[index] >= Part.BRAIN) continue;
                    if (--part.hp[index] > 0) continue;
                    int color = Cubes.color(part.mat[index], index);
                    part.mat[index] = Part.NONE;
                    part.alive--;
                    Vec3 from = Body.point(matrix, i + 0.5f, j + 0.5f, k + 0.5f, eye);
                    Vec3 vel = new Vec3(random(0.08) - look.x * 0.08, 0.08 + random(0.08), random(0.08) - look.z * 0.08);
                    add(new Debris(List.of(new Debris.Cube(0, 0, 0, color)), body.scale / 16f, Cubes.WHITE,
                        from, vel, (float) random(0.5)));
                }
        blood(level, at, 14);
        Blood.splash(at, look.scale(0.14), 22, 0.09);
        Blood.splash(at, look.scale(-0.08), 12, 0.07);
        sound(level, at, "hit");
        organs(level, body, part, eye, look);
        cutOff(level, body, part, eye, look);
    }

    /** Every organ that is visible through a big enough hole drops out of the body. */
    private static void organs(ClientLevel level, Body body, Part part, Vec3 eye, Vec3 look) {
        for (int material = Part.BRAIN; material <= Part.GUT; material++) {
            int exposed = 0;
            List<int[]> cells = new ArrayList<>();
            for (int i = 0; i < part.w; i++)
                for (int j = 0; j < part.h; j++)
                    for (int k = 0; k < part.d; k++) {
                        if (!part.solid(i, j, k) || part.mat[part.index(i, j, k)] != material) continue;
                        cells.add(new int[] {i, j, k});
                        for (int[] n : Cubes.NORMAL)
                            if (!part.solid(i + n[0], j + n[1], k + n[2])) exposed++;
                    }
            if (cells.isEmpty() || exposed < Math.min(5, cells.size())) continue;
            Matrix4f matrix = body.toWorld(eye).mul(part.matrix());
            List<Vec3> points = new ArrayList<>();
            Vec3 center = Vec3.ZERO;
            float x = 0, y = 0, z = 0;
            for (int[] c : cells) {
                Vec3 p = Body.point(matrix, c[0] + 0.5f, c[1] + 0.5f, c[2] + 0.5f, eye);
                points.add(p);
                center = center.add(p);
                x += c[0] + 0.5f;
                y += c[1] + 0.5f;
                z += c[2] + 0.5f;
                part.mat[part.index(c[0], c[1], c[2])] = Part.NONE;
                part.alive--;
            }
            int count = cells.size();
            center = center.scale(1.0 / count);
            Vec3 push = look.scale(-0.07);
            if (material == Part.GUT) {
                Guts.spill(body, part, x / count, y / count, z / count, look.scale(-1));
            } else {
                List<Debris.Cube> cubes = new ArrayList<>();
                for (int n = 0; n < count; n++) {
                    Vec3 o = points.get(n).subtract(center);
                    cubes.add(new Debris.Cube((float) o.x, (float) o.y, (float) o.z, Cubes.color(material, n)));
                }
                Debris organ = new Debris(cubes, body.scale / 16f, Cubes.WHITE, center,
                    new Vec3(push.x + random(0.03), 0.08, push.z + random(0.03)), (float) random(0.15));
                organ.wet = true;
                add(organ);
            }
            Blood.splash(center, push, 30, 0.08);
            sound(level, center, "sever");
        }
    }

    /** Anything no longer connected to the joint falls off as one piece. */
    private static void cutOff(ClientLevel level, Body body, Part part, Vec3 eye, Vec3 look) {
        if (part.kind == Part.BODY || part.alive == 0) return;
        boolean[] held = new boolean[part.mat.length];
        ArrayDeque<int[]> queue = new ArrayDeque<>();
        int joint = part.kind == Part.HEAD ? 0 : part.h - 1;
        // a badly damaged limb on a corpse comes off completely
        boolean tear = body.corpse && part.alive < part.total * 0.75f;
        if (!tear)
            for (int i = 0; i < part.w; i++)
                for (int k = 0; k < part.d; k++)
                    if (part.solid(i, joint, k)) {
                        held[part.index(i, joint, k)] = true;
                        queue.add(new int[] {i, joint, k});
                    }
        while (!queue.isEmpty()) {
            int[] c = queue.poll();
            for (int[] n : Cubes.NORMAL) {
                int i = c[0] + n[0], j = c[1] + n[1], k = c[2] + n[2];
                if (part.solid(i, j, k) && !held[part.index(i, j, k)]) {
                    held[part.index(i, j, k)] = true;
                    queue.add(new int[] {i, j, k});
                }
            }
        }
        Matrix4f matrix = body.toWorld(eye).mul(part.matrix());
        List<Vec3> points = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        for (int i = 0; i < part.w; i++)
            for (int j = 0; j < part.h; j++)
                for (int k = 0; k < part.d; k++) {
                    if (!part.solid(i, j, k) || held[part.index(i, j, k)]) continue;
                    int index = part.index(i, j, k);
                    points.add(Body.point(matrix, i + 0.5f, j + 0.5f, k + 0.5f, eye));
                    boolean skin = part.mat[index] == Part.FLESH;
                    // the cut-off piece keeps the zombie's green skin outside
                    colors.add(skin ? (index % 3 == 0 ? 0x4E7A3A : 0x5C8C45) : Cubes.color(part.mat[index], index));
                    part.mat[index] = Part.NONE;
                    part.alive--;
                }
        if (points.isEmpty()) return;
        Vec3 center = Vec3.ZERO;
        for (Vec3 p : points) center = center.add(p);
        center = center.scale(1.0 / points.size());
        List<Debris.Cube> cubes = new ArrayList<>();
        for (int n = 0; n < points.size(); n++) {
            Vec3 o = points.get(n).subtract(center);
            cubes.add(new Debris.Cube((float) o.x, (float) o.y, (float) o.z, colors.get(n)));
        }
        add(new Debris(cubes, body.scale / 16f, Cubes.WHITE, center,
            new Vec3(look.x * 0.1 + random(0.05), 0.15, look.z * 0.1 + random(0.05)), (float) random(0.2)));
        blood(level, center, 30);
        Blood.splash(center, look.scale(0.1), 50, 0.12);
        int top = part.kind == Part.HEAD ? 0 : part.h - 1;
        Blood.spurt(body, part, part.w / 2f, top + 0.5f, part.d / 2f);
        sound(level, center, "sever");
    }

    static Body create(ResourceLocation skin) {
        return new Body(skin);
    }

    static void tick(ClientLevel level) {
        for (Body body : CORPSES) {
            body.age++;
            float before = body.fall;
            body.fall = Math.min(1f, body.fall + 0.03f + body.fall * 0.15f);
            for (Part part : body.parts) {
                if (part.kind == Part.RIGHT_ARM || part.kind == Part.LEFT_ARM) part.rx = (float) (-Math.PI / 2) * (1 - body.fall);
                else part.rx = 0;
                part.ry = 0;
            }
            if (before < 1f && body.fall >= 1f) {
                sound(level, body.pos, "thud");
                Vec3 chest = Body.point(body.toWorld(body.pos), 0, 18, 0, body.pos);
                Blood.pool(level, chest, 1.2f + RANDOM.nextFloat() * 0.8f);
                Blood.splash(chest, Vec3.ZERO, 25, 0.1);
            }
        }
        CORPSES.removeIf(b -> b.age > 2400);
        DEBRIS.forEach(d -> d.tick(level));
        DEBRIS.removeIf(d -> d.age > 1200);
        Guts.tick(level);
        Blood.tick(level);
    }

    static void add(Debris debris) {
        if (DEBRIS.size() >= MAX_DEBRIS) DEBRIS.remove(0);
        DEBRIS.add(debris);
    }

    private static double random(double amount) {
        return (RANDOM.nextDouble() - 0.5) * 2 * amount;
    }

    private static void blood(ClientLevel level, Vec3 at, int count) {
        DustParticleOptions red = new DustParticleOptions(new Vector3f(0.45f, 0.01f, 0.01f), 1.0f);
        for (int n = 0; n < count; n++)
            level.addParticle(red, at.x + random(0.15), at.y + random(0.15), at.z + random(0.15), 0, 0, 0);
    }

    private static void sound(ClientLevel level, Vec3 at, String name) {
        SoundEvent event = SoundEvent.createVariableRangeEvent(new ResourceLocation("bloodfx", name));
        level.playLocalSound(at.x, at.y, at.z, event, SoundSource.HOSTILE, 1f, 0.9f + RANDOM.nextFloat() * 0.2f, false);
    }
}
