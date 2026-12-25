package com.jesz.createdieselgenerators.content.distillation;

import com.jesz.createdieselgenerators.CDGBlockEntityTypes;
import com.jesz.createdieselgenerators.CDGItems;
import com.zurrtum.create.catnip.data.Couple;
import com.zurrtum.create.content.fluids.FluidPropagator;
import com.zurrtum.create.content.fluids.FluidTransportBehaviour;
import com.zurrtum.create.content.fluids.PipeConnection;
import com.zurrtum.create.AllBlocks;
import com.zurrtum.create.AllSoundEvents;
import com.zurrtum.create.api.connectivity.ConnectivityHandler;
import com.zurrtum.create.api.schematic.requirement.SpecialBlockItemRequirement;
import com.zurrtum.create.content.equipment.wrench.IWrenchable;
import com.zurrtum.create.content.fluids.tank.FluidTankBlock;
import com.zurrtum.create.content.fluids.tank.FluidTankBlockEntity;
import com.zurrtum.create.content.schematics.requirement.ItemRequirement;
import com.zurrtum.create.foundation.block.IBE;
import com.zurrtum.create.catnip.math.VecHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import com.zurrtum.create.infrastructure.fluids.FluidStack;
import com.zurrtum.create.infrastructure.fluids.FluidInventory;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.jesz.createdieselgenerators.CDGItems.DISTILLATION_CONTROLLER;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.redstone.Orientation;
import com.zurrtum.create.infrastructure.fluids.FluidInventoryProvider;
import com.jesz.createdieselgenerators.foundation.CDGInv;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.util.Prediction;

public class DistillationTankBlock extends Block implements IBE<DistillationTankBlockEntity>, IWrenchable, SpecialBlockItemRequirement, FluidInventoryProvider<DistillationTankBlockEntity> {

    @Override
    public FluidInventory getFluidInventory(LevelAccessor world, BlockPos pos, BlockState state, DistillationTankBlockEntity blockEntity, Direction side) {
        if (blockEntity.fluidCapability == null)
            blockEntity.refreshCapability();
        return blockEntity.fluidCapability;
    }

    public static final BooleanProperty TOP = BooleanProperty.create("top");
    public static final BooleanProperty BOTTOM = BooleanProperty.create("bottom");
    public static final EnumProperty<FluidTankBlock.Shape> SHAPE = EnumProperty.create("shape", FluidTankBlock.Shape.class);

    public DistillationTankBlock(Properties properties) {
        super(properties);
    }

    public static boolean isTank(BlockState state) {
        return state.getBlock() instanceof DistillationTankBlock;
    }

    @Override
    public InteractionResult onSneakWrenched(BlockState state, UseOnContext context) {

        if (context.getLevel().getBlockEntity(context.getClickedPos()) instanceof DistillationTankBlockEntity dtbe){
            int width = dtbe.getControllerBE().getWidth();
            BlockPos pos = dtbe.getController();
            FluidStack stackInTank = dtbe.getControllerBE().getFluid(0);

            for (int x = 0; x < width; x++) {
                for (int z = 0; z < width; z++) {
                    context.getLevel().setBlock(pos.offset(x, 0, z), AllBlocks.FLUID_TANK.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_MOVE_BY_PISTON);
                    context.getLevel().updateNeighborsAt(pos.offset(x, 0, z), AllBlocks.FLUID_TANK);
                    if (context.getLevel().isClientSide()) {
                        for (int i = 0; i < 30; i++) {
                            Vec3 offset = VecHelper.offsetRandomly(VecHelper.getCenterOf(pos.offset(x, 0, z)), context.getLevel().getRandom(), .3f);
                            Vec3 motion = VecHelper.offsetRandomly(Vec3.ZERO, context.getLevel().getRandom(), .1f);
                            context.getLevel().addParticle(new ItemParticleOption(ParticleTypes.ITEM, DISTILLATION_CONTROLLER.get()), offset.x(), offset.y(),
                                    offset.z(), motion.x(), motion.y(), motion.z());
                        }
                    }
                }
            }
            AllSoundEvents.WRENCH_REMOVE.playAt(context.getLevel(), pos.getX() + (double) width / 2, pos.getY() + 0.5, pos.getZ() + (double) width / 2, 2f, 1f, false);
            if (!context.getLevel().isClientSide() && context.getLevel().getBlockEntity(pos) instanceof FluidTankBlockEntity tank) {
                formLayer(tank, width);
                CDGInv.fill(tank.getTank(0), stackInTank, false);
                if (!joiningMixesFluids(tank))
                    ConnectivityHandler.formMulti(tank);
                for (BlockPos part : BlockPos.betweenClosed(pos, pos.offset(width - 1, 0, width - 1)))
                    reconnectPipes(context.getLevel(), part);
            }
            if (!context.getPlayer().isCreative())
                context.getPlayer().getInventory().placeItemBackInInventory(DISTILLATION_CONTROLLER.asStack(width*width), Prediction.SERVER_ONLY);
        }

        return InteractionResult.SUCCESS;
    }

    static void reconnectPipes(Level level, BlockPos pos) {
        for (Direction direction : Direction.values()) {
            FluidTransportBehaviour pipe = FluidPropagator.getPipe(level, pos.relative(direction));
            Direction side = direction.getOpposite();
            if (pipe == null || pipe.interfaces == null || !pipe.interfaces.containsKey(side))
                continue;
            Couple<Float> pressure = pipe.interfaces.get(side).getPressure();
            PipeConnection connection = new PipeConnection(side);
            connection.addPressure(true, pressure.getFirst());
            connection.addPressure(false, pressure.getSecond());
            pipe.interfaces.put(side, connection);
        }
    }

    private static void formLayer(FluidTankBlockEntity tank, int width) {
        BlockPos origin = tank.getBlockPos();
        for (BlockPos pos : BlockPos.betweenClosed(origin, origin.offset(width - 1, 0, width - 1))) {
            if (pos.equals(origin) || !(tank.getLevel().getBlockEntity(pos) instanceof FluidTankBlockEntity part))
                continue;
            part.setController(origin);
            part.setWidth(width);
            part.notifyMultiUpdated();
        }
        tank.setTankSize(0, width * width);
        tank.setWidth(width);
        tank.notifyMultiUpdated();
    }

    private static boolean joiningMixesFluids(FluidTankBlockEntity tank) {
        BlockPos origin = tank.getBlockPos();
        int reach = tank.getMaxWidth() - 1;
        Map<BlockPos, FluidStack> fluids = new HashMap<>();
        Deque<BlockPos> frontier = new ArrayDeque<>(List.of(origin));
        while (!frontier.isEmpty()) {
            BlockPos pos = frontier.poll();
            if (fluids.containsKey(pos) || Math.abs(pos.getX() - origin.getX()) > reach || Math.abs(pos.getZ() - origin.getZ()) > reach)
                continue;
            FluidTankBlockEntity part = ConnectivityHandler.partAt(tank.getType(), tank.getLevel(), pos);
            FluidTankBlockEntity controller = part == null ? null : part.getControllerBE();
            if (controller == null)
                continue;
            fluids.put(pos, controller.getFluid(0));
            for (Direction direction : Direction.values())
                frontier.add(pos.relative(direction));
        }

        int lowestEmpty = Integer.MAX_VALUE;
        for (Map.Entry<BlockPos, FluidStack> entry : fluids.entrySet())
            if (entry.getValue().isEmpty())
                lowestEmpty = Math.min(lowestEmpty, entry.getKey().getY());

        FluidStack first = FluidStack.EMPTY;
        for (Map.Entry<BlockPos, FluidStack> entry : fluids.entrySet()) {
            FluidStack fluid = entry.getValue();
            if (fluid.isEmpty() || entry.getKey().getY() < lowestEmpty)
                continue;
            if (!first.isEmpty() && !tank.matches(first, fluid))
                return true;
            first = fluid;
        }
        return false;
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess cdgTickAccess, BlockPos pos, Direction direction, BlockPos neighbourPos, BlockState neighbourState, RandomSource cdgRandom) {
        if (direction == Direction.DOWN && neighbourState.getBlock() != this)
            withBlockEntityDo(level, pos, DistillationTankBlockEntity::updateTemperature);
        return super.updateShape(state, level, cdgTickAccess, pos, direction, neighbourPos, neighbourState, cdgRandom);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, Orientation otherPos, boolean p_60514_) {
        super.neighborChanged(state, level, pos, block, otherPos, p_60514_);
        withBlockEntityDo(level, pos, DistillationTankBlockEntity::updateVerticalMulti);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(TOP, BOTTOM, SHAPE);
    }
    @Override
    public Class<DistillationTankBlockEntity> getBlockEntityClass() {
        return DistillationTankBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends DistillationTankBlockEntity> getBlockEntityType() {
        return CDGBlockEntityTypes.DISTILLATION_TANK.get();
    }
    @Override
    public InteractionResult onWrenched(BlockState state, UseOnContext context) {
        withBlockEntityDo(context.getLevel(), context.getClickedPos(), DistillationTankBlockEntity::toggleWindows);
        return InteractionResult.SUCCESS;
    }

    @Override
    protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean cdgIncludeData) {
        return new ItemStack(AllBlocks.FLUID_TANK);
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moved) {
        if (oldState.getBlock() == state.getBlock())
            return;
        if (moved)
            return;
        withBlockEntityDo(level, pos, DistillationTankBlockEntity::updateConnectivity);
        withBlockEntityDo(level, pos, DistillationTankBlockEntity::updateVerticalMulti);
    }
    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        if (mirror == Mirror.NONE)
            return state;
        boolean x = mirror == Mirror.FRONT_BACK;
        return switch (state.getValue(SHAPE)) {
            case WINDOW_NE -> state.setValue(SHAPE, x ? FluidTankBlock.Shape.WINDOW_NW : FluidTankBlock.Shape.WINDOW_SE);
            case WINDOW_NW -> state.setValue(SHAPE, x ? FluidTankBlock.Shape.WINDOW_NE : FluidTankBlock.Shape.WINDOW_SW);
            case WINDOW_SE -> state.setValue(SHAPE, x ? FluidTankBlock.Shape.WINDOW_SW : FluidTankBlock.Shape.WINDOW_NE);
            case WINDOW_SW -> state.setValue(SHAPE, x ? FluidTankBlock.Shape.WINDOW_SE : FluidTankBlock.Shape.WINDOW_NW);
            default -> state;
        };
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        for (int i = 0; i < rotation.ordinal(); i++)
            state = rotateOnce(state);
        return state;
    }

    private BlockState rotateOnce(BlockState state) {
        return switch (state.getValue(SHAPE)) {
            case WINDOW_NE -> state.setValue(SHAPE, FluidTankBlock.Shape.WINDOW_SE);
            case WINDOW_NW -> state.setValue(SHAPE, FluidTankBlock.Shape.WINDOW_NE);
            case WINDOW_SE -> state.setValue(SHAPE, FluidTankBlock.Shape.WINDOW_SW);
            case WINDOW_SW -> state.setValue(SHAPE, FluidTankBlock.Shape.WINDOW_NW);
            default -> state;
        };
    }

    @Override
    public ItemRequirement getRequiredItems(BlockState state, BlockEntity blockEntity) {
        List<ItemStack> list = new ArrayList<>();
        list.add(new ItemStack(AllBlocks.FLUID_TANK));
        list.add(DISTILLATION_CONTROLLER.asStack());
        return new ItemRequirement(ItemRequirement.ItemUseType.CONSUME, list);
    }
}
