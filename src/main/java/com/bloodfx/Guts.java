package com.bloodfx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** Intestines: a soft chain that hangs out of the belly, drags behind and lies on the ground. */
final class Guts {
    private static final int LINKS = 26;
    private static final double LENGTH = 0.065;
    private static final RandomSource RANDOM = RandomSource.create();
    private static final List<Guts> ALL = new ArrayList<>();

    private final Body body;
    private final Part part;
    private final float x, y, z;
    private final Vec3[] now = new Vec3[LINKS], before = new Vec3[LINKS];
    private int age;

    private Guts(Body body, Part part, float x, float y, float z) {
        this.body = body;
        this.part = part;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    static void clear() {
        ALL.clear();
    }

    static void spill(Body body, Part part, float x, float y, float z, Vec3 push) {
        if (ALL.size() >= 24) ALL.remove(0);
        Guts g = new Guts(body, part, x, y, z);
        Vec3 start = g.anchor();
        for (int i = 0; i < LINKS; i++) {
            g.now[i] = start;
            Vec3 kick = push.scale(0.12 * i / LINKS)
                .add((RANDOM.nextDouble() - 0.5) * 0.06, RANDOM.nextDouble() * 0.04, (RANDOM.nextDouble() - 0.5) * 0.06);
            g.before[i] = start.subtract(kick);
        }
        ALL.add(g);
    }

    private Vec3 anchor() {
        return Body.point(body.toWorld(body.pos).mul(part.matrix()), x, y, z, body.pos);
    }

    static void tick(ClientLevel level) {
        for (Guts g : ALL) {
            g.age++;
            boolean attached = Gore.CORPSES.contains(g.body) || Gore.LIVING.containsValue(g.body);
            for (int i = 0; i < LINKS; i++) {
                Vec3 move = g.now[i].subtract(g.before[i]).scale(0.92);
                g.before[i] = g.now[i];
                Vec3 next = g.now[i].add(move).add(0, -0.03, 0);
                if (solid(level, next)) next = new Vec3(g.now[i].x, g.now[i].y, g.now[i].z);
                g.now[i] = next;
            }
            for (int pass = 0; pass < 6; pass++) {
                if (attached) g.now[0] = g.anchor();
                for (int i = 1; i < LINKS; i++) {
                    Vec3 d = g.now[i].subtract(g.now[i - 1]);
                    double len = d.length();
                    if (len <= LENGTH || len < 1e-6) continue;
                    Vec3 fix = d.scale((len - LENGTH) / len);
                    if (i == 1 && attached) {
                        g.now[i] = g.now[i].subtract(fix);
                    } else {
                        g.now[i - 1] = g.now[i - 1].add(fix.scale(0.5));
                        g.now[i] = g.now[i].subtract(fix.scale(0.5));
                    }
                }
            }
            if (g.age < 100 && RANDOM.nextInt(4) == 0) Blood.drop(g.now[RANDOM.nextInt(LINKS)], Vec3.ZERO);
        }
        ALL.removeIf(g -> g.age > 1600);
    }

    private static boolean solid(ClientLevel level, Vec3 p) {
        BlockPos at = BlockPos.containing(p.add(0, -0.03, 0));
        var shape = level.getBlockState(at).getCollisionShape(level, at);
        return !shape.isEmpty() && p.y - 0.03 - at.getY() < shape.max(Direction.Axis.Y);
    }

    static void render(ClientLevel level, PoseStack pose, MultiBufferSource buffers, Vec3 camera) {
        VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(Cubes.WHITE));
        for (Guts g : ALL) {
            for (int i = 1; i < LINKS; i++) {
                Vec3 a = g.now[i - 1], d = g.now[i].subtract(a);
                for (int s = 0; s < 2; s++) {
                    Vec3 c = a.add(d.scale(s * 0.5));
                    float size = 0.07f + 0.018f * ((i * 2 + s) % 3);
                    int light = LevelRenderer.getLightColor(level, BlockPos.containing(c.add(0, 0.1, 0)));
                    int color = (i * 2 + s) % 5 == 0 ? 0x9E3A48 : Cubes.color(Part.GUT, i * 2 + s);
                    for (int f = 0; f < 6; f++)
                        Cubes.face(out, pose, (float) (c.x - camera.x) - size / 2, (float) (c.y - camera.y) - size / 2,
                            (float) (c.z - camera.z) - size / 2, size, f, color, 0.5f, 0.5f, light, OverlayTexture.NO_OVERLAY);
                }
            }
        }
    }
}
