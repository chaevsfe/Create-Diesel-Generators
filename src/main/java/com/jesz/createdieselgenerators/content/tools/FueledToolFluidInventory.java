package com.jesz.createdieselgenerators.content.tools;

import com.jesz.createdieselgenerators.CDGDataComponents;
import com.jesz.createdieselgenerators.content.fluids.SimpleFluidContent;
import com.zurrtum.create.AllDataComponents;
import com.zurrtum.create.infrastructure.fluids.FluidItemInventoryWrapper;
import com.zurrtum.create.infrastructure.fluids.FluidStack;

public class FueledToolFluidInventory extends FluidItemInventoryWrapper {

    @Override
    public FluidStack getStack() {
        SimpleFluidContent content = stack.get(CDGDataComponents.FLUID_CONTENTS);
        return content == null ? FluidStack.EMPTY : withoutTankCapacity(content.copy());
    }

    @Override
    public void setStack(FluidStack fluid) {
        if (fluid.isEmpty())
            stack.remove(CDGDataComponents.FLUID_CONTENTS);
        else
            stack.set(CDGDataComponents.FLUID_CONTENTS, SimpleFluidContent.copyOf(withoutTankCapacity(fluid.copy())));
    }

    @Override
    public int getMaxAmountPerStack() {
        return stack.getItem() instanceof FueledToolItem tool ? tool.getCapacity(stack) : 0;
    }

    @Override
    public int countSpace(FluidStack fluid, int maxAmount) {
        FluidStack stored = getStack();
        if (fluid.isEmpty() || !stored.isEmpty() && !matches(stored, fluid))
            return 0;
        return Math.max(0, Math.min(maxAmount, getMaxAmountPerStack() - stored.getAmount()));
    }

    @Override
    public int insert(FluidStack fluid, int maxAmount) {
        int inserted = countSpace(fluid, maxAmount);
        if (inserted > 0)
            setStack(fluid.copyWithAmount(getStack().getAmount() + inserted));
        return inserted;
    }

    @Override
    public int extract(FluidStack fluid, int maxAmount) {
        FluidStack stored = getStack();
        if (stored.isEmpty() || !matches(stored, fluid))
            return 0;
        return removeStackWithAmount(maxAmount).getAmount();
    }

    private static FluidStack withoutTankCapacity(FluidStack fluid) {
        if (!fluid.isEmpty())
            fluid.remove(AllDataComponents.FLUID_MAX_CAPACITY);
        return fluid;
    }
}
