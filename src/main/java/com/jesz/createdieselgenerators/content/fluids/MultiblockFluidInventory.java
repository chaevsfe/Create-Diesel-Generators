package com.jesz.createdieselgenerators.content.fluids;

import com.zurrtum.create.foundation.blockEntity.IMultiBlockEntityContainer;
import com.zurrtum.create.infrastructure.fluids.FluidInventory;
import com.zurrtum.create.infrastructure.fluids.FluidStack;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.function.Function;

public class MultiblockFluidInventory<T extends BlockEntity & IMultiBlockEntityContainer> implements FluidInventory {
    private static final FluidInventory UNLOADED = new FluidInventory() {
        @Override
        public int size() {
            return 0;
        }

        @Override
        public FluidStack getStack(int slot) {
            return FluidStack.EMPTY;
        }

        @Override
        public void setStack(int slot, FluidStack stack) {
        }

        @Override
        public int getMaxAmountPerStack() {
            return 0;
        }
    };

    private final Function<T, FluidInventory> tank;
    private T part;

    public MultiblockFluidInventory(T part, Function<T, FluidInventory> tank) {
        this.part = part;
        this.tank = tank;
    }

    private FluidInventory getTank() {
        if (part.isRemoved()) {
            T current = getLoaded(part.getBlockPos());
            if (current == null)
                return UNLOADED;
            part = current;
        }
        T controller = part.isController() ? part : getLoaded(part.getController());
        return controller == null ? UNLOADED : tank.apply(controller);
    }

    @SuppressWarnings("unchecked")
    private T getLoaded(BlockPos pos) {
        Level level = part.getLevel();
        if (level == null || !level.isLoaded(pos))
            return null;
        BlockEntity blockEntity = level.getBlockEntity(pos);
        return blockEntity != null && !blockEntity.isRemoved() && blockEntity.getClass() == part.getClass() ? (T) blockEntity : null;
    }

    @Override
    public int size() {
        return getTank().size();
    }

    @Override
    public FluidStack getStack(int slot) {
        return getTank().getStack(slot);
    }

    @Override
    public void setStack(int slot, FluidStack stack) {
        getTank().setStack(slot, stack);
    }

    @Override
    public int getMaxAmountPerStack() {
        return getTank().getMaxAmountPerStack();
    }

    @Override
    public boolean isValid(int slot, FluidStack stack) {
        return getTank().isValid(slot, stack);
    }

    @Override
    public FluidStack onExtract(FluidStack stack) {
        return getTank().onExtract(stack);
    }

    @Override
    public void markDirty() {
        getTank().markDirty();
    }
}
