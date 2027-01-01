package com.coalclans;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/** Краплі крові летять, падають і лишають плями на блоках. Тільки клієнт. */
final class Blood {
    private static final int[] COLORS = {0x5E0303, 0x4A0101, 0x720606, 0x3C0000};
    private static final Random R = new Random();

    private static final class Drop {
        double x, y, z, px, py, pz, vx, vy, vz;
        float size;
        int color;
    }

    /** face: 0 на підлозі, 1 на стіні поперек x, 2 на стіні поперек z */
    private static final class Stain {
        final double x, y, z;
        final float angle;
        final int color, face;
        float size;

        Stain(double x, double y, double z, float size, float angle, int color, int face) {
            this.x = x; this.y = y; this.z = z;
            this.size = size; this.angle = angle; this.color = color; this.face = face;
        }
    }

    /** камінець, відколотий від статуї */
    private static final class Rock {
        double x, y, z, vx, vy, vz;
        float size, yaw, tilt;
        int color;
        boolean still;
    }

    private static final List<Rock> ROCKS = new ArrayList<>();

    private static final List<Drop> DROPS = new ArrayList<>();
    private static final List<Stain> STAINS = new ArrayList<>();
    private static final Map<LivingEntity, Integer> HURT = new WeakHashMap<>();
    /** гравці, в яких зараз іде битва */
    static final Set<UUID> FIGHTERS = new HashSet<>();
    private static ClientLevel world;
    private static long time;

    static void reset() {
        DROPS.clear();
        STAINS.clear();
        ROCKS.clear();
        Ragdoll.BODIES.clear();
    }

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != world) {
            world = mc.level;
            reset();
            HURT.clear();
        }
        if (world == null || mc.isPaused()) return;
        time++;
        FIGHTERS.clear();
        for (var e : world.entitiesForRendering()) {
            if (e instanceof Statue s && s.isAlive() && s.team() == 0 && s.owner() != null) FIGHTERS.add(s.owner());
        }
        for (var e : world.entitiesForRendering()) {
            if (e instanceof Statue s) chips(s);
            boolean fighter = e instanceof Stickman || e instanceof Player p && FIGHTERS.contains(p.getUUID());
            if (!fighter) continue;
            LivingEntity living = (LivingEntity) e;
            int last = HURT.getOrDefault(living, 0);
            HURT.put(living, living.hurtTime);
            if (living.hurtTime > last) {
                Vec3 v = living.position().subtract(living.xo, living.yo, living.zo);
                spray(living.getX(), living.getY() + living.getBbHeight() * 0.65, living.getZ(), v.x * 0.6, v.z * 0.6, 26);
            }
            if (e instanceof Stickman s && s.deathTime > 0) {
                var doll = Ragdoll.BODIES.get(s);
                // перші три секунди кров б'є поштовхами з рани
                if (doll != null && s.deathTime <= 60 && s.deathTime % 7 < 3) {
                    double[] neck = doll.body().world(Ragdoll.NECK);
                    spray(neck[0], neck[1] + 0.05, neck[2], 0, 0, s.headOff() ? 6 : 2);
                }
            } else if (living.getHealth() < living.getMaxHealth() * 0.4f && (time + living.getId()) % 9 == 0) {
                // тяжко поранений лишає за собою краплі
                spray(living.getX(), living.getY() + living.getBbHeight() * 0.5, living.getZ(), 0, 0, 1);
            }
        }
        for (Iterator<Drop> it = DROPS.iterator(); it.hasNext();) {
            Drop d = it.next();
            d.px = d.x;
            d.py = d.y;
            d.pz = d.z;
            d.vy -= 0.045;
            d.x += d.vx;
            d.y += d.vy;
            d.z += d.vz;
            BlockPos at = BlockPos.containing(d.x, d.y, d.z);
            var shape = world.getBlockState(at).getCollisionShape(world, at);
            if (!shape.isEmpty() && d.y - at.getY() <= shape.max(net.minecraft.core.Direction.Axis.Y)) {
                float size = d.size * (1.6f + R.nextFloat() * 1.8f);
                boolean side = at.getY() + shape.max(net.minecraft.core.Direction.Axis.Y) - d.py > 0.15;
                if (side && at.getX() != (int) Math.floor(d.px)) {
                    double wall = d.vx > 0 ? at.getX() - 0.004 : at.getX() + 1.004;
                    STAINS.add(new Stain(wall, d.py, d.pz, size, 0, d.color, 1));
                } else if (side && at.getZ() != (int) Math.floor(d.pz)) {
                    double wall = d.vz > 0 ? at.getZ() - 0.004 : at.getZ() + 1.004;
                    STAINS.add(new Stain(d.px, d.py, wall, size, 0, d.color, 2));
                } else {
                    land(d.px, Ground.top(world, d.px, d.py, d.pz), d.pz, size, d.color);
                }
                it.remove();
            } else if (d.y < world.getMinBuildHeight()) {
                it.remove();
            }
        }
        while (STAINS.size() > 1500) STAINS.remove(0);
        for (Rock rock : ROCKS) fall(rock);
    }

    /** краплі, що впали поруч, зливаються в калюжу */
    private static void land(double x, double y, double z, float size, int color) {
        for (int i = STAINS.size() - 1; i >= Math.max(0, STAINS.size() - 250); i--) {
            Stain s = STAINS.get(i);
            if (s.face == 0 && Math.abs(s.y - y) < 0.05 && Math.abs(s.x - x) < s.size && Math.abs(s.z - z) < s.size) {
                s.size = Math.min(0.55f, s.size + size * 0.12f);
                return;
            }
        }
        STAINS.add(new Stain(x, y + 0.004 + R.nextDouble() * 0.006, z, size, R.nextFloat() * 3.14f, color, 0));
    }

    private static void fall(Rock r) {
        if (r.still) return;
        r.vy -= 0.04;
        r.x += r.vx;
        r.y += r.vy;
        r.z += r.vz;
        r.yaw += (float) r.vx * 3;
        r.tilt += (float) r.vz * 3 + 0.2f;
        double floor = Ground.top(world, r.x, r.y - r.vy, r.z) + r.size;
        if (r.y > floor) return;
        r.y = floor;
        r.vy = -r.vy * 0.3;
        r.vx *= 0.6;
        r.vz *= 0.6;
        if (r.vy < 0.05) {
            r.still = true;
            r.tilt = 0;
        }
    }

    /** удар по статуї вибиває крихти каменю */
    private static void chips(Statue s) {
        int last = HURT.getOrDefault(s, 0);
        HURT.put(s, s.hurtTime);
        if (s.hurtTime <= last) return;
        var stone = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState());
        for (int i = 0; i < 24; i++) {
            world.addParticle(stone, s.getX() + R.nextGaussian() * 0.4, s.getY() + 1 + R.nextDouble() * 3,
                s.getZ() + R.nextGaussian() * 0.4, R.nextGaussian() * 0.1, 0.1, R.nextGaussian() * 0.1);
        }
        // камені, що лишаються лежати до кінця битви
        int[] shades = {0x8E8F96, 0x72737B, 0xA4A5AC};
        int count = 3 + R.nextInt(3);
        for (int i = 0; i < count; i++) {
            Rock r = new Rock();
            double a = R.nextDouble() * Math.PI * 2;
            r.x = s.getX() + Math.cos(a) * 0.5;
            r.y = s.getY() + 1.2 + R.nextDouble() * 2.5;
            r.z = s.getZ() + Math.sin(a) * 0.5;
            double speed = 0.08 + R.nextDouble() * 0.16;
            r.vx = Math.cos(a) * speed;
            r.vy = R.nextDouble() * 0.15;
            r.vz = Math.sin(a) * speed;
            r.size = 0.04f + R.nextFloat() * R.nextFloat() * 0.14f;
            r.yaw = R.nextFloat() * 6.28f;
            r.color = shades[R.nextInt(shades.length)];
            ROCKS.add(r);
        }
        while (ROCKS.size() > 700) ROCKS.remove(0);
        world.playLocalSound(s.getX(), s.getY() + 2, s.getZ(), SoundEvents.STONE_BREAK, SoundSource.BLOCKS, 1, 0.7f, false);
    }

    static void spray(double x, double y, double z, double vx, double vz, int count) {
        for (int i = 0; i < count && DROPS.size() < 700; i++) {
            Drop d = new Drop();
            d.x = d.px = x + (R.nextDouble() - 0.5) * 0.15;
            d.y = d.py = y + (R.nextDouble() - 0.5) * 0.25;
            d.z = d.pz = z + (R.nextDouble() - 0.5) * 0.15;
            d.vx = vx * R.nextDouble() + R.nextGaussian() * 0.07;
            d.vy = R.nextDouble() * 0.28 - 0.03;
            d.vz = vz * R.nextDouble() + R.nextGaussian() * 0.07;
            d.size = 0.025f + R.nextFloat() * R.nextFloat() * 0.06f;
            d.color = COLORS[R.nextInt(COLORS.length)];
            DROPS.add(d);
        }
    }

    static void render(PoseStack pose, Vec3 camera, float partial) {
        if (world == null || DROPS.isEmpty() && STAINS.isEmpty() && ROCKS.isEmpty()) return;
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        Brush b = new Brush(pose, buffers, 0);
        for (Stain s : STAINS) {
            if (camera.distanceToSqr(s.x, s.y, s.z) > 48 * 48) continue;
            b.light = LevelRenderer.getLightColor(world, BlockPos.containing(s.x, s.y + 0.1, s.z));
            b.push();
            pose.translate(s.x, s.y, s.z);
            float r = s.size;
            if (s.face == 0) {
                b.spin(s.angle);
                b.box(-r, 0, -r * 0.55f, r, 0.002f, r * 0.55f, s.color);
                b.box(-r * 0.55f, 0, -r * 0.9f, r * 0.6f, 0.0025f, r * 0.9f, s.color);
            } else {
                // пляма на стіні з патьоком униз
                if (s.face == 2) b.spin((float) Math.PI / 2);
                b.box(-0.002f, -r * 0.7f, -r, 0.002f, r * 0.7f, r, s.color);
                b.box(-0.0025f, -r * 3, -r * 0.18f, 0.0025f, 0, r * 0.18f, s.color);
            }
            b.pop();
        }
        for (Rock rock : ROCKS) {
            if (camera.distanceToSqr(rock.x, rock.y, rock.z) > 48 * 48) continue;
            b.light = LevelRenderer.getLightColor(world, BlockPos.containing(rock.x, rock.y + 0.1, rock.z));
            b.push();
            pose.translate(rock.x, rock.y, rock.z);
            b.spin(rock.yaw);
            b.roll(rock.tilt);
            float s = rock.size;
            b.box(-s * 1.3f, -s, -s, s * 1.3f, s, s, rock.color);
            b.box(-s * 0.6f, -s * 0.8f, -s * 1.3f, s * 0.9f, s * 1.25f, s * 0.7f, rock.color);
            b.pop();
        }
        for (Drop d : DROPS) {
            b.light = LevelRenderer.getLightColor(world, BlockPos.containing(d.x, d.y, d.z));
            b.push();
            pose.translate(d.px + (d.x - d.px) * partial, d.py + (d.y - d.py) * partial, d.pz + (d.z - d.pz) * partial);
            float s = d.size;
            b.bone(0, 0, 0, (float) -d.vx * 0.5f, (float) -d.vy * 0.5f + 0.02f, (float) -d.vz * 0.5f, s, d.color);
            b.pop();
        }
        pose.popPose();
        buffers.endBatch(RenderType.entityCutoutNoCull(Brush.WHITE));
    }

    private Blood() {}
}
