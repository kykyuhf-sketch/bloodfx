package com.bloodfx;

import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

/** A falling piece: one small cube, or a whole cut-off limb made of many cubes. */
final class Debris {
    /** Offset from the piece center in blocks, plus material color. */
    record Cube(float x, float y, float z, int color) {
    }

    final List<Cube> cubes;
    final float size;
    final ResourceLocation texture;
    Vec3 pos, old, vel;
    float angle, oldAngle, spin;
    int age;
    boolean resting;
    /** Organs drip while flying and leave a stain where they land. */
    boolean wet;
    int blood = Blood.RED;
    /** Set when the piece is a limb cut from a mob's model. */
    Sever.Limb limb;
    net.minecraft.client.model.geom.PartPose[] poses;
    float yaw, scale = 1f;

    Debris(List<Cube> cubes, float size, ResourceLocation texture, Vec3 pos, Vec3 vel, float spin) {
        this.cubes = cubes;
        this.size = size;
        this.texture = texture;
        this.pos = pos;
        this.old = pos;
        this.vel = vel;
        this.spin = spin;
    }

    void tick(ClientLevel level) {
        age++;
        old = pos;
        oldAngle = angle;
        if (resting) {
            if (age % 20 == 0 && !blocked(level, pos.add(0, -0.1, 0))) resting = false;
            return;
        }
        vel = vel.add(0, -0.04, 0).scale(0.98);
        Vec3 next = pos.add(vel);
        if (blocked(level, next)) {
            if (vel.y < 0 && !blocked(level, new Vec3(next.x, pos.y, next.z))) {
                resting = true;
                vel = Vec3.ZERO;
                if (wet) Blood.pool(level, pos, 0.55f, blood);
            } else {
                vel = new Vec3(-vel.x * 0.3, Math.min(vel.y, 0), -vel.z * 0.3);
            }
            return;
        }
        pos = next;
        angle += spin;
        if (wet && age % 2 == 0) Blood.drop(pos, vel.scale(0.3), blood);
    }

    private static boolean blocked(ClientLevel level, Vec3 p) {
        BlockPos at = BlockPos.containing(p);
        var shape = level.getBlockState(at).getCollisionShape(level, at);
        return !shape.isEmpty() && p.y - at.getY() < shape.max(net.minecraft.core.Direction.Axis.Y);
    }
}
