package com.bloodfx;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

final class Body {
    final Part[] parts = Part.zombie();
    final ResourceLocation texture;
    Vec3 pos = Vec3.ZERO;
    float yaw, scale = 1f, fall;
    int age;
    boolean corpse;

    Body(ResourceLocation texture) {
        this.texture = texture;
    }

    /** Entity model space (pixels) to world space. */
    Matrix4f toWorld(Vec3 origin) {
        return new Matrix4f()
            .translate((float) (pos.x - origin.x), (float) (pos.y - origin.y) + fall * 0.2f * scale, (float) (pos.z - origin.z))
            .rotateY((float) Math.toRadians(-yaw))
            .rotateX((float) (-Math.PI / 2) * fall)
            .scale(scale / 16f);
    }

    static Vec3 point(Matrix4f m, float x, float y, float z, Vec3 origin) {
        Vector3f p = m.transformPosition(new Vector3f(x, y, z));
        return new Vec3(origin.x + p.x, origin.y + p.y, origin.z + p.z);
    }
}
