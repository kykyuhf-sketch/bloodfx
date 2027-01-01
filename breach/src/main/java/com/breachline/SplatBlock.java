package com.breachline;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Плоска пляма крові на підлозі, стіні чи стелі. */
public final class SplatBlock extends Block {
    static final DirectionProperty FACING = BlockStateProperties.FACING;
    static final IntegerProperty VARIANT = IntegerProperty.create("variant", 0, 3);

    SplatBlock() {
        super(BlockBehaviour.Properties.of().noCollission().instabreak().noOcclusion().replaceable().noLootTable());
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.UP).setValue(VARIANT, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, VARIANT);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }
}
