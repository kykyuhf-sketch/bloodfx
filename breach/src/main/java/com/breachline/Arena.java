package com.breachline;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Три власні арени 49x49. Центр - на рівні підлоги. */
final class Arena {
    static final int HALF = 24;

    private final ServerLevel level;
    private final BlockPos center;

    private Arena(ServerLevel level, BlockPos center) {
        this.level = level;
        this.center = center;
    }

    private void box(int x1, int y1, int z1, int x2, int y2, int z2, BlockState state) {
        for (int x = x1; x <= x2; x++)
            for (int y = y1; y <= y2; y++)
                for (int z = z1; z <= z2; z++)
                    level.setBlock(center.offset(x, y, z), state, 2);
    }

    static void build(ServerLevel level, BlockPos center, String map) {
        Arena a = new Arena(level, center);
        BlockState floor = switch (map) {
            case "port" -> Blocks.SMOOTH_STONE.defaultBlockState();
            case "factory" -> Blocks.POLISHED_ANDESITE.defaultBlockState();
            default -> Blocks.SNOW_BLOCK.defaultBlockState();
        };
        BlockState wall = switch (map) {
            case "port" -> Blocks.CYAN_TERRACOTTA.defaultBlockState();
            case "factory" -> Blocks.BRICKS.defaultBlockState();
            default -> Blocks.STONE_BRICKS.defaultBlockState();
        };
        a.box(-HALF, 1, -HALF, HALF, 10, HALF, Blocks.AIR.defaultBlockState());
        a.box(-HALF, 0, -HALF, HALF, 0, HALF, floor);
        a.box(-HALF, 1, -HALF, HALF, 6, -HALF, wall);
        a.box(-HALF, 1, HALF, HALF, 6, HALF, wall);
        a.box(-HALF, 1, -HALF, -HALF, 6, HALF, wall);
        a.box(HALF, 1, -HALF, HALF, 6, HALF, wall);
        switch (map) {
            case "port" -> a.port();
            case "factory" -> a.factory();
            default -> a.village();
        }
    }

    private void port() {
        BlockState[] colors = {
            Blocks.RED_CONCRETE.defaultBlockState(), Blocks.BLUE_CONCRETE.defaultBlockState(),
            Blocks.GREEN_CONCRETE.defaultBlockState(), Blocks.ORANGE_CONCRETE.defaultBlockState()};
        int[][] containers = {{-15, -8, 0}, {10, -10, 1}, {-4, -2, 2}, {-16, 7, 1}, {8, 6, 3}, {-3, 11, 0}};
        for (int[] c : containers) box(c[0], 1, c[1], c[0] + 7, 3, c[1] + 2, colors[c[2]]);
        BlockState barrel = Blocks.BARREL.defaultBlockState();
        for (int[] p : new int[][] {{-19, -1}, {18, 1}, {3, -13}, {-9, 15}, {15, 12}, {1, 5}})
            box(p[0], 1, p[1], p[0] + 1, 1, p[1], barrel);
    }

    private void factory() {
        BlockState inner = Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState();
        box(-18, 1, -9, -6, 4, -9, inner);
        box(6, 1, -9, 18, 4, -9, inner);
        box(-12, 1, 9, 0, 4, 9, inner);
        box(12, 1, 9, 22, 4, 9, inner);
        box(-10, 1, -2, -10, 4, 4, inner);
        box(10, 1, -4, 10, 4, 2, inner);
        box(-3, 1, -2, -1, 2, 0, Blocks.IRON_BLOCK.defaultBlockState());
        box(3, 1, 0, 4, 2, 2, Blocks.IRON_BLOCK.defaultBlockState());
        for (int x = -18; x <= 18; x += 12)
            for (int z = -16; z <= 16; z += 16) {
                box(x, 7, z, x, 7, z, Blocks.SEA_LANTERN.defaultBlockState());
            }
        for (int[] p : new int[][] {{-17, 3}, {17, -3}, {-2, -14}, {4, 14}, {-20, -14}, {20, 15}})
            box(p[0], 1, p[1], p[0] + 1, 2, p[1] + 1, Blocks.OAK_PLANKS.defaultBlockState());
    }

    private void house(int x, int z) {
        BlockState wall = Blocks.SPRUCE_PLANKS.defaultBlockState();
        box(x, 1, z, x + 8, 4, z + 6, wall);
        box(x + 1, 1, z + 1, x + 7, 4, z + 5, Blocks.AIR.defaultBlockState());
        box(x + 3, 1, z, x + 5, 3, z, Blocks.AIR.defaultBlockState());
        box(x + 3, 1, z + 6, x + 5, 3, z + 6, Blocks.AIR.defaultBlockState());
        box(x, 2, z + 3, x, 3, z + 3, Blocks.AIR.defaultBlockState());
        box(x + 8, 2, z + 3, x + 8, 3, z + 3, Blocks.AIR.defaultBlockState());
        box(x, 5, z, x + 8, 5, z + 6, Blocks.DARK_OAK_PLANKS.defaultBlockState());
    }

    private void village() {
        house(-18, -10);
        house(9, -9);
        house(-4, -3);
        house(-16, 6);
        house(8, 7);
        BlockState leaves = Blocks.SPRUCE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        for (int[] p : new int[][] {{-21, 1}, {21, 2}, {-2, -14}, {2, 14}, {20, -15}, {-20, 16}}) {
            box(p[0] - 1, 4, p[1] - 1, p[0] + 1, 5, p[1] + 1, leaves);
            box(p[0], 6, p[1], p[0], 7, p[1], leaves);
            box(p[0], 1, p[1], p[0], 5, p[1], Blocks.SPRUCE_LOG.defaultBlockState());
        }
        box(-9, 1, 9, -5, 1, 9, Blocks.COBBLESTONE.defaultBlockState());
        box(4, 1, -7, 4, 1, -3, Blocks.COBBLESTONE.defaultBlockState());
    }
}
