package com.coalclans;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Де під точкою верх блоку: щоб кров, зброя й тіла лежали на блоках, а не в них. */
final class Ground {
    static double top(Level level, double x, double y, double z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int by = (int) Math.floor(y + 1.3); by >= (int) Math.floor(y) - 5; by--) {
            p.set((int) Math.floor(x), by, (int) Math.floor(z));
            VoxelShape shape = level.getBlockState(p).getCollisionShape(level, p);
            if (!shape.isEmpty()) return by + shape.max(Direction.Axis.Y);
        }
        return y;
    }

    private Ground() {}
}
