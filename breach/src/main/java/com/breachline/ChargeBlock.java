package com.breachline;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Закладений заряд. */
public final class ChargeBlock extends Block {
    private static final VoxelShape SHAPE = Block.box(3, 0, 4, 13, 5, 12);

    ChargeBlock() {
        super(BlockBehaviour.Properties.of().strength(-1f).noOcclusion().lightLevel(state -> 7));
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }
}
