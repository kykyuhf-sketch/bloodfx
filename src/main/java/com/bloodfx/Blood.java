package com.bloodfx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/** Flying drops, stains that stay on blocks, growing pools and pulsing spurts. */
final class Blood {
    private static final ResourceLocation[] SPLAT = {
        new ResourceLocation("bloodfx", "textures/splat0.png"),
        new ResourceLocation("bloodfx", "textures/splat1.png"),
        new ResourceLocation("bloodfx", "textures/splat2.png"),
        new ResourceLocation("bloodfx", "textures/pool.png")
    };
    private static final int MAX_DROPS = 900, MAX_STAINS = 500;
    private static final RandomSource RANDOM = RandomSource.create();
    static final int RED = 0x820404;

    private static final class Drop {
        Vec3 pos, old, vel;
        final float width;
        final int color;
        int age;

        Drop(Vec3 pos, Vec3 vel, int color) {
            this.color = color;
            this.pos = pos;
            this.old = pos;
            this.vel = vel;
            this.width = 0.01f + RANDOM.nextFloat() * 0.02f;
        }
    }

    private static final class Stain {
        final Vec3 pos;
        final Direction face;
        final float angle, target, lift;
        final int texture;
        int color = RED;
        float size;
        int age;

        Stain(Vec3 pos, Direction face, float size, float target, int texture) {
            this.pos = pos;
            this.face = face;
            this.size = size;
            this.target = target;
            this.texture = texture;
            this.angle = RANDOM.nextFloat() * 6.28f;
            this.lift = 0.002f + RANDOM.nextFloat() * 0.006f;
        }
    }

    private static final class Spurt {
        final Body body;
        final Part part;
        final float x, y, z;
        int age;

        Spurt(Body body, Part part, float x, float y, float z) {
            this.body = body;
            this.part = part;
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    private static final List<Drop> DROPS = new ArrayList<>();
    private static final List<Stain> STAINS = new ArrayList<>();
    private static final List<Spurt> SPURTS = new ArrayList<>();

    static void clear() {
        DROPS.clear();
        STAINS.clear();
        SPURTS.clear();
    }

    private static double random(double amount) {
        return (RANDOM.nextDouble() - 0.5) * 2 * amount;
    }

    static void drop(Vec3 at, Vec3 vel) {
        drop(at, vel, RED);
    }

    static void drop(Vec3 at, Vec3 vel, int color) {
        if (DROPS.size() >= MAX_DROPS) DROPS.remove(0);
        DROPS.add(new Drop(at, vel, color));
    }

    static void splash(Vec3 at, Vec3 push, int count, double spread) {
        splash(at, push, count, spread, RED);
    }

    static void splash(Vec3 at, Vec3 push, int count, double spread, int color) {
        for (int n = 0; n < count; n++)
            drop(at.add(random(0.08), random(0.08), random(0.08)),
                push.scale(0.4 + RANDOM.nextDouble()).add(random(spread), random(spread) + spread * 0.5, random(spread)), color);
    }

    static void spurt(Body body, Part part, float x, float y, float z) {
        SPURTS.add(new Spurt(body, part, x, y, z));
    }

    static void pool(ClientLevel level, Vec3 from, float target) {
        pool(level, from, target, RED);
    }

    static void pool(ClientLevel level, Vec3 from, float target, int color) {
        BlockHitResult hit = clip(level, from.add(0, 0.5, 0), from.add(0, -2, 0));
        if (hit == null) return;
        Stain stain = new Stain(hit.getLocation(), Direction.UP, 0.15f, target, 3);
        stain.color = color;
        add(stain);
    }

    private static BlockHitResult clip(ClientLevel level, Vec3 from, Vec3 to) {
        var player = Minecraft.getInstance().player;
        if (player == null) return null;
        BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        return hit.getType() == HitResult.Type.BLOCK ? hit : null;
    }

    private static void add(Stain stain) {
        if (STAINS.size() >= MAX_STAINS) STAINS.remove(0);
        STAINS.add(stain);
    }

    static void tick(ClientLevel level) {
        for (Spurt s : SPURTS) {
            s.age++;
            float beat = (float) Math.max(0, Math.sin(s.age * 0.55));
            float power = beat * (1f - s.age / 120f);
            if (power <= 0.05f) continue;
            Matrix4f m = s.body.toWorld(s.body.pos).mul(s.part.matrix());
            Vec3 at = Body.point(m, s.x, s.y, s.z, s.body.pos);
            // away from the middle of the body and upwards
            Vec3 out = at.subtract(s.body.pos.add(0, 0.9 * s.body.scale * (1 - s.body.fall), 0)).normalize();
            for (int n = 0; n < 1 + (int) (power * 5); n++)
                drop(at, out.scale(0.22 * power).add(random(0.02), 0.08 * power + random(0.02), random(0.02)));
        }
        SPURTS.removeIf(s -> s.age > 120);

        for (int n = DROPS.size() - 1; n >= 0; n--) {
            Drop d = DROPS.get(n);
            d.age++;
            d.old = d.pos;
            d.vel = d.vel.add(0, -0.045, 0).scale(0.98);
            Vec3 next = d.pos.add(d.vel);
            BlockHitResult hit = clip(level, d.pos, next);
            if (hit != null) {
                if (RANDOM.nextInt(3) != 0) {
                    float size = 0.05f + d.width * 4 + RANDOM.nextFloat() * 0.12f;
                    Stain stain = new Stain(hit.getLocation(), hit.getDirection(), size, size, RANDOM.nextInt(3));
                    stain.color = d.color;
                    add(stain);
                }
                DROPS.remove(n);
            } else {
                d.pos = next;
                if (d.age > 60) DROPS.remove(n);
            }
        }

        for (Stain s : STAINS) {
            s.age++;
            if (s.size < s.target) s.size += (s.target - s.size) * 0.015f + 0.001f;
        }
        STAINS.removeIf(s -> s.age > 2400);
    }

    static void render(ClientLevel level, PoseStack pose, MultiBufferSource buffers, Vec3 camera, float partial) {
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        for (int t = 0; t < SPLAT.length; t++) {
            VertexConsumer out = buffers.getBuffer(RenderType.entityTranslucent(SPLAT[t]));
            for (Stain s : STAINS) {
                if (s.texture != t || s.pos.distanceToSqr(camera) > 2304) continue;
                Vec3 normal = Vec3.atLowerCornerOf(s.face.getNormal());
                Vec3 a = s.face.getAxis() == Direction.Axis.Y ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
                Vec3 b = normal.cross(a);
                double half = s.size / 2;
                Vec3 u = a.scale(Math.cos(s.angle)).add(b.scale(Math.sin(s.angle))).scale(half);
                Vec3 v = normal.cross(u);
                Vec3 c = s.pos.add(normal.scale(s.lift)).subtract(camera);
                int light = LevelRenderer.getLightColor(level, BlockPos.containing(s.pos.add(normal.scale(0.1))));
                float fresh = Math.max(0f, 1f - s.age / 600f); // blood dries darker
                int color = shade(s.color, 0.55f + 0.45f * fresh);
                int alpha = s.age > 2200 ? (2400 - s.age) * 235 / 200 : 235;
                vertex(out, m, n, c.subtract(u).subtract(v), 0, 0, color, alpha, light, normal);
                vertex(out, m, n, c.add(u).subtract(v), 1, 0, color, alpha, light, normal);
                vertex(out, m, n, c.add(u).add(v), 1, 1, color, alpha, light, normal);
                vertex(out, m, n, c.subtract(u).add(v), 0, 1, color, alpha, light, normal);
            }
        }
        VertexConsumer out = buffers.getBuffer(RenderType.entityTranslucent(Cubes.WHITE));
        Vec3 up = new Vec3(0, 1, 0);
        for (Drop d : DROPS) {
            Vec3 head = d.old.lerp(d.pos, partial);
            Vec3 tail = head.subtract(d.vel.scale(0.7));
            Vec3 side = d.vel.cross(camera.subtract(head)).normalize().scale(d.width);
            if (side.lengthSqr() < 1e-8) continue;
            int light = LevelRenderer.getLightColor(level, BlockPos.containing(head));
            vertex(out, m, n, head.add(side).subtract(camera), 0, 0, d.color, 240, light, up);
            vertex(out, m, n, head.subtract(side).subtract(camera), 1, 0, d.color, 240, light, up);
            vertex(out, m, n, tail.subtract(side.scale(0.3)).subtract(camera), 1, 1, shade(d.color, 0.8f), 150, light, up);
            vertex(out, m, n, tail.add(side.scale(0.3)).subtract(camera), 0, 1, shade(d.color, 0.8f), 150, light, up);
        }
    }

    private static int shade(int color, float f) {
        return (int) ((color >> 16 & 255) * f) << 16 | (int) ((color >> 8 & 255) * f) << 8 | (int) ((color & 255) * f);
    }

    private static void vertex(VertexConsumer out, Matrix4f m, Matrix3f n, Vec3 p, float u, float v,
                               int color, int alpha, int light, Vec3 normal) {
        out.vertex(m, (float) p.x, (float) p.y, (float) p.z)
           .color(color >> 16 & 255, color >> 8 & 255, color & 255, alpha)
           .uv(u, v)
           .overlayCoords(OverlayTexture.NO_OVERLAY)
           .uv2(light)
           .normal(n, (float) normal.x, (float) normal.y, (float) normal.z)
           .endVertex();
    }
}
