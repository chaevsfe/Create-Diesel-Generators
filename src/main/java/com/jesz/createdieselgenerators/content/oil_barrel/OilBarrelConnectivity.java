package com.jesz.createdieselgenerators.content.oil_barrel;

import com.zurrtum.create.infrastructure.fluids.FluidStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.Set;

class OilBarrelConnectivity {
    private record Shape(int width, int height) {
        int size() {
            return width * width * height;
        }
    }

    private record Plan(OilBarrelBlockEntity barrel, int size) {
    }

    private final Level level;
    private final Map<BlockPos, Optional<OilBarrelBlockEntity>> controllers = new HashMap<>();

    private OilBarrelConnectivity(Level level) {
        this.level = level;
    }

    static void form(OilBarrelBlockEntity start) {
        new OilBarrelConnectivity(start.getLevel()).formAround(start);
    }

    static BlockPos cell(BlockPos corner, Direction.Axis axis, int length, int x, int z) {
        return switch (axis) {
            case X -> corner.offset(length, x, z);
            case Y -> corner.offset(x, length, z);
            case Z -> corner.offset(x, z, length);
        };
    }

    private void formAround(OilBarrelBlockEntity start) {
        BlockPos origin = start.getBlockPos();
        boolean upright = start.getMainConnectionAxis() == Direction.Axis.Y;
        int reach = start.getMaxWidth();
        Deque<OilBarrelBlockEntity> frontier = new ArrayDeque<>();
        Set<BlockPos> visited = new HashSet<>();
        PriorityQueue<Plan> plans = new PriorityQueue<>(Comparator.comparingInt(Plan::size).reversed());

        frontier.add(start);
        while (!frontier.isEmpty()) {
            OilBarrelBlockEntity barrel = frontier.removeFirst();
            if (!visited.add(barrel.getBlockPos()))
                continue;
            int size = bestShape(barrel).size();
            if (size > 1)
                plans.add(new Plan(barrel, size));

            for (Direction.Axis axis : Direction.Axis.VALUES) {
                BlockPos next = barrel.getBlockPos().relative(axis.getNegative());
                boolean outOfReach = upright
                        ? origin.getX() - next.getX() >= reach || origin.getZ() - next.getZ() >= reach
                        : origin.getY() - next.getY() >= reach;
                if (outOfReach || visited.contains(next))
                    continue;
                OilBarrelBlockEntity part = partAt(next);
                if (part != null)
                    frontier.add(part);
            }
        }

        while (!plans.isEmpty())
            reshape(plans.poll().barrel());
    }

    private Shape bestShape(OilBarrelBlockEntity barrel) {
        Shape best = new Shape(1, 0);
        if (!barrel.isController())
            return best;
        for (int width = 1; width <= barrel.getMaxWidth(); width++) {
            Shape shape = new Shape(width, heightFor(barrel, width));
            if (shape.size() >= best.size())
                best = shape;
        }
        return best;
    }

    private int heightFor(OilBarrelBlockEntity barrel, int width) {
        Direction.Axis axis = barrel.getMainConnectionAxis();
        int maxHeight = barrel.getMaxLength(axis, width);
        FluidStack fluid = barrel.tankInventory.getFluid();

        for (int height = 0; height < maxHeight; height++) {
            for (int x = 0; x < width; x++) {
                for (int z = 0; z < width; z++) {
                    OilBarrelBlockEntity other = controllerAt(cell(barrel.getBlockPos(), axis, height, x, z));
                    if (other == null || !canTake(barrel, other, width, maxHeight))
                        return height;
                    FluidStack otherFluid = other.tankInventory.getFluid();
                    if (otherFluid.isEmpty())
                        continue;
                    if (fluid.isEmpty())
                        fluid = otherFluid;
                    else if (!barrel.matches(fluid, otherFluid))
                        return height;
                }
            }
        }
        return maxHeight;
    }

    private boolean canTake(OilBarrelBlockEntity barrel, OilBarrelBlockEntity other, int width, int maxHeight) {
        if (other.width > width || other.width == width && other.height == maxHeight)
            return false;
        Direction.Axis main = barrel.getMainConnectionAxis();
        if (other.getMainConnectionAxis() != main)
            return false;
        for (Direction.Axis axis : Direction.Axis.VALUES) {
            int offset = other.getBlockPos().get(axis) - barrel.getBlockPos().get(axis);
            if (axis != main && (offset < 0 || offset + other.width > width))
                return false;
        }
        return true;
    }

    private void reshape(OilBarrelBlockEntity barrel) {
        Shape shape = bestShape(barrel);
        int width = shape.width();
        int height = shape.height();
        if (height == 0 || width == barrel.width && height == barrel.height)
            return;

        List<OilBarrelBlockEntity> parts = new ArrayList<>();
        Set<OilBarrelBlockEntity> merged = new LinkedHashSet<>();
        for (int length = 0; length < height; length++) {
            for (int x = 0; x < width; x++) {
                for (int z = 0; z < width; z++) {
                    BlockPos pos = cell(barrel.getBlockPos(), barrel.getMainConnectionAxis(), length, x, z);
                    parts.add(partAt(pos));
                    merged.add(controllerAt(pos));
                }
            }
        }

        FluidStack fluid = FluidStack.EMPTY;
        int left = 0;
        List<OilBarrelBlockEntity> beyond = new ArrayList<>();
        for (OilBarrelBlockEntity controller : merged) {
            FluidStack held = controller.getFluid(0);
            if (!held.isEmpty())
                fluid = held;
            left += held.getAmount();
            beyond.addAll(controller.takeApart());
        }
        beyond.removeAll(new HashSet<>(parts));

        for (OilBarrelBlockEntity part : parts) {
            if (part != barrel)
                part.setController(barrel.getBlockPos());
            part.preventConnectivityUpdate();
            part.setHeight(height);
            part.setWidth(width);
        }

        int capacity = shape.size() * OilBarrelBlockEntity.getCapacityMultiplier();
        for (OilBarrelBlockEntity part : beyond) {
            if (left <= capacity)
                break;
            int share = Math.min(left - capacity, OilBarrelBlockEntity.getCapacityMultiplier());
            part.tankInventory.setFluid(fluid.copyWithAmount(share));
            left -= share;
        }
        barrel.tankInventory.setCapacity(capacity);
        barrel.tankInventory.setFluid(fluid.copyWithAmount(left));
        parts.forEach(OilBarrelBlockEntity::notifyMultiUpdated);
        controllers.clear();
    }

    private OilBarrelBlockEntity partAt(BlockPos pos) {
        return level.getBlockEntity(pos) instanceof OilBarrelBlockEntity part && !part.isRemoved() ? part : null;
    }

    private OilBarrelBlockEntity controllerAt(BlockPos pos) {
        return controllers.computeIfAbsent(pos, p -> Optional.ofNullable(partAt(p)).map(OilBarrelBlockEntity::getControllerBE)).orElse(null);
    }
}
