package com.coalclans;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Де під точкою верх блоку: щоб кров, зброя й тіла лежали на блоках, а не в них. */
final class Ground {
    static double top(Level level, double x, double y, double z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int by = (int) Math.floor(y + 1.05); by >= (int) Math.floor(y) - 24; by--) {
            p.set((int) Math.floor(x), by, (int) Math.floor(z));
            VoxelShape shape = level.getBlockState(p).getCollisionShape(level, p);
            if (shape.isEmpty()) continue;
            double top = by + shape.max(Direction.Axis.Y);
            // стіни вищі за один блок не є опорою
            if (top <= y + 1.05) return top;
        }
        return y - 24;
    }

    private Ground() {}
}
