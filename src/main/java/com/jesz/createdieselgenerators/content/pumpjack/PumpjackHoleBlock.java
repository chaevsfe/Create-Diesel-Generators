package com.jesz.createdieselgenerators.content.pumpjack;

import com.jesz.createdieselgenerators.CDGBlockEntityTypes;
import com.zurrtum.create.content.equipment.wrench.IWrenchable;
import com.zurrtum.create.foundation.block.IBE;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.*;
import com.zurrtum.create.infrastructure.fluids.FluidInventory;
import com.zurrtum.create.infrastructure.fluids.FluidInventoryProvider;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityTypes;

public class PumpjackHoleBlock extends Block implements IBE<PumpjackHoleBlockEntity>, IWrenchable, FluidInventoryProvider<PumpjackHoleBlockEntity> {

    @Override
    public FluidInventory getFluidInventory(LevelAccessor world, BlockPos pos, BlockState state, PumpjackHoleBlockEntity blockEntity, Direction side) {
        if (side == null || (side.getAxis().isHorizontal() && state.getValue(sideProperty(side))))
            return blockEntity.tank.getCapability();
        return null;
    }

    public PumpjackHoleBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState()
                .setValue(NORTH, true)
                .setValue(SOUTH, true)
                .setValue(WEST, true)
                .setValue(EAST, true));
    }
    @Override
    public InteractionResult onWrenched(BlockState state, UseOnContext context) {
        if(context.getClickedFace().getAxis().isHorizontal()){
            Direction side = context.getClickedFace();
            context.getLevel().setBlock(context.getClickedPos(), state.cycle(sideProperty(side)), 3);
            IWrenchable.playRotateSound(context.getLevel(), context.getClickedPos());

            return InteractionResult.SUCCESS;
        }
        return IWrenchable.super.onWrenched(state, context);
    }

    private static BooleanProperty sideProperty(Direction side) {
        return side == Direction.NORTH ? NORTH :
                side == Direction.EAST ? EAST :
                side == Direction.WEST ? WEST : SOUTH;
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        BlockState rotated = state;
        for (Direction side : Direction.Plane.HORIZONTAL)
            rotated = rotated.setValue(sideProperty(rotation.rotate(side)), state.getValue(sideProperty(side)));
        return rotated;
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        BlockState mirrored = state;
        for (Direction side : Direction.Plane.HORIZONTAL)
            mirrored = mirrored.setValue(sideProperty(mirror.mirror(side)), state.getValue(sideProperty(side)));
        return mirrored;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(NORTH, EAST, SOUTH, WEST, UP, DOWN);
        super.createBlockStateDefinition(builder);
    }

    @Override
    public Class<PumpjackHoleBlockEntity> getBlockEntityClass() {
        return PumpjackHoleBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends PumpjackHoleBlockEntity> getBlockEntityType() {
        return CDGBlockEntityTypes.PUMPJACK_HOLE.get();
    }
}
