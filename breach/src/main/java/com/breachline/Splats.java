package com.breachline;

import java.util.ArrayDeque;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class Splats {
    private static final int MAX = 400;

    private record Spot(ServerLevel level, BlockPos pos) {
    }

    private static final ArrayDeque<Spot> SPOTS = new ArrayDeque<>();

    /** Бризки за спиною та під ногами. */
    static void spray(ServerLevel level, Vec3 from, Vec3 dir, boolean head, Entity context) {
        RandomSource r = level.random;
        for (int i = 0; i < (head ? 5 : 2); i++) {
            Vec3 d = dir.add(r.nextGaussian() * 0.25, r.nextGaussian() * 0.25, r.nextGaussian() * 0.25).normalize();
            cast(level, from, from.add(d.scale(6)), r.nextInt(3), context);
        }
        cast(level, from, from.add(r.nextGaussian() * 0.6, -3, r.nextGaussian() * 0.6), r.nextInt(3), context);
    }

    /** Калюжа під тілом. */
    static void pool(ServerLevel level, Entity body) {
        Vec3 from = body.position().add(0, 0.5, 0);
        cast(level, from, from.add(0, -3, 0), 3, body);
        for (int i = 0; i < 3; i++) {
            Vec3 side = from.add(level.random.nextGaussian(), 0, level.random.nextGaussian());
            cast(level, side, side.add(0, -3, 0), level.random.nextInt(3), body);
        }
    }

    private static void cast(ServerLevel level, Vec3 from, Vec3 to, int variant, Entity context) {
        BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, context));
        if (hit.getType() != HitResult.Type.BLOCK) return;
        Direction face = hit.getDirection();
        BlockPos support = hit.getBlockPos();
        BlockPos pos = support.relative(face);
        if (!level.getBlockState(pos).isAir() || !level.getBlockState(support).isFaceSturdy(level, support, face)) return;
        level.setBlock(pos, BreachLine.SPLAT.get().defaultBlockState()
                .setValue(SplatBlock.FACING, face).setValue(SplatBlock.VARIANT, variant), 2);
        SPOTS.add(new Spot(level, pos));
        if (SPOTS.size() > MAX) remove(SPOTS.poll());
    }

    private static void remove(Spot spot) {
        if (spot.level().getBlockState(spot.pos()).is(BreachLine.SPLAT.get()))
            spot.level().setBlock(spot.pos(), Blocks.AIR.defaultBlockState(), 2);
    }

    static void clear(ServerLevel level) {
        while (!SPOTS.isEmpty() && SPOTS.peek().level() == level) remove(SPOTS.poll());
        SPOTS.clear();
    }
}
