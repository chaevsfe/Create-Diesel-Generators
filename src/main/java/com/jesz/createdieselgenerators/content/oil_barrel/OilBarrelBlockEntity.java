package com.jesz.createdieselgenerators.content.oil_barrel;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.api.EnvironmentInterface;
import com.jesz.createdieselgenerators.CDGBlockEntityTypes;
import com.jesz.createdieselgenerators.CDGConfig;
import com.jesz.createdieselgenerators.content.distillation.DistillationTankBlockEntity;
import com.zurrtum.create.AllBlockEntityTypes;
import com.zurrtum.create.api.connectivity.ConnectivityHandler;
import com.zurrtum.create.api.contraption.transformable.TransformableBlockEntity;
import com.zurrtum.create.client.api.goggles.IHaveGoggleInformation;
import com.zurrtum.create.content.contraptions.StructureTransform;
import com.zurrtum.create.foundation.blockEntity.IMultiBlockEntityContainer;
import com.zurrtum.create.foundation.blockEntity.SmartBlockEntity;
import com.zurrtum.create.api.behaviour.BlockEntityBehaviour;
import com.jesz.createdieselgenerators.content.fluids.CDGFluidTank;
import com.jesz.createdieselgenerators.content.fluids.MultiblockFluidInventory;
import com.zurrtum.create.infrastructure.config.AllConfigs;
import com.zurrtum.create.catnip.nbt.NBTHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import com.zurrtum.create.infrastructure.fluids.FluidStack;
import com.zurrtum.create.infrastructure.fluids.FluidInventory;
import com.zurrtum.create.foundation.fluid.FluidTank;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;

import static com.jesz.createdieselgenerators.content.oil_barrel.OilBarrelBlock.AXIS;
import com.jesz.createdieselgenerators.foundation.CDGInv;
import com.jesz.createdieselgenerators.CDGFluids;

@EnvironmentInterface(value = EnvType.CLIENT, itf = IHaveGoggleInformation.class)
public class OilBarrelBlockEntity extends SmartBlockEntity implements IMultiBlockEntityContainer.Fluid, IHaveGoggleInformation, TransformableBlockEntity {

    protected FluidInventory fluidCapability;
    protected FluidTank tankInventory;
    protected BlockPos controller;
    protected BlockPos lastKnownPos;
    protected boolean updateConnectivity;
    protected boolean updateCapability;
    protected int width;
    protected int height;
    protected FluidStack movedFluid;
    protected int movedCapacity;
    protected boolean setDown;
    protected StructureTransform landing;

    private static final int SYNC_RATE = 8;
    protected int syncCooldown;
    protected boolean queuedSync;

    public OilBarrelBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        tankInventory = createInventory();
        updateConnectivity = false;
        updateCapability = false;
        height = 1;
        width = 1;
        refreshCapability();
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour<?>> behaviours) {

    }

    protected CDGFluidTank createInventory() {
        return new CDGFluidTank(getCapacityMultiplier(), this::onFluidStackChanged);
    }

    public void updateConnectivity() {
        updateConnectivity = false;
        if (level.isClientSide())
            return;
        if (!isController())
            return;
        OilBarrelConnectivity.form(this);
    }

    @Override
    public void tick() {
        super.tick();
        if (syncCooldown > 0) {
            syncCooldown--;
            if (syncCooldown == 0 && queuedSync)
                sendData();
        }

        if (lastKnownPos == null)
            lastKnownPos = getBlockPos();

        else if (!lastKnownPos.equals(worldPosition)) {
            onPositionChanged();
            return;
        }

        if (setDown) {
            setDown = false;
            if (movedFluid != null)
                replaceController(movedFluid);
            else if (isController() && getTotalTankSize() > 1)
                gatherParts();
            movedFluid = null;
        } else if (updateConnectivity)
            updateConnectivity();

        if (updateCapability) {
            updateCapability = false;
            refreshCapability();
        }
    }

    @Override
    public BlockPos getLastKnownPos() {
        return lastKnownPos;
    }

    @Override
    public boolean isController() {
        return controller == null || worldPosition.getX() == controller.getX()
                && worldPosition.getY() == controller.getY() && worldPosition.getZ() == controller.getZ();
    }

    @Override
    public void initialize() {
        super.initialize();
        sendData();
    }

    private void onPositionChanged() {
        removeController(true);
        lastKnownPos = worldPosition;
        setDown = false;
    }

    protected void onFluidStackChanged(FluidStack newFluidStack) {
        if (!hasLevel())
            return;

        for (int yOffset = 0; yOffset < height; yOffset++) {
            for (int xOffset = 0; xOffset < width; xOffset++) {
                for (int zOffset = 0; zOffset < width; zOffset++) {
                    BlockPos pos = this.worldPosition.offset(xOffset, yOffset, zOffset);
                    OilBarrelBlockEntity tankAt = ConnectivityHandler.partAt(getType(), level, pos);
                    if (tankAt == null)
                        continue;
                    level.updateNeighbourForOutputSignal(pos, tankAt.getBlockState()
                            .getBlock());
                }
            }
        }

        if (!level.isClientSide()) {
            setChanged();
            sendData();
        }
    }

    @SuppressWarnings("unchecked")
    @Override
    public OilBarrelBlockEntity getControllerBE() {
        if (isController())
            return this;
        BlockEntity blockEntity = level.getBlockEntity(controller);
        if (blockEntity instanceof OilBarrelBlockEntity)
            return (OilBarrelBlockEntity) blockEntity;
        return null;
    }

    public void applyFluidTankSize(int blocks) {
        tankInventory.setCapacity(blocks * getCapacityMultiplier());
        int overflow = CDGInv.getFluidAmount(tankInventory) - CDGInv.getCapacity(tankInventory);
        if (overflow > 0)
            CDGInv.drain(tankInventory, overflow, false);
    }

    public void removeController(boolean keepFluids) {
        if (level.isClientSide())
            return;
        updateConnectivity = true;
        if (!keepFluids)
            applyFluidTankSize(1);
        controller = null;
        width = 1;
        height = 1;

        onFluidStackChanged(tankInventory.getFluid());

        refreshCapability();
        setChanged();
        sendData();
    }

    private void splitEvenly() {
        OilBarrelBlockEntity controllerBE = getControllerBE();
        if (controllerBE == null)
            return;
        FluidStack fluid = controllerBE.getFluid(0);
        List<OilBarrelBlockEntity> parts = controllerBE.takeApart();

        int left = fluid.getAmount();
        int unit = left < parts.size() * CDGFluids.MB ? 1 : CDGFluids.MB;
        for (int i = 0; i < parts.size() && left > 0; i++) {
            int share = Math.min(left, Mth.positiveCeilDiv(left, (parts.size() - i) * unit) * unit);
            parts.get(i).tankInventory.setFluid(fluid.copyWithAmount(share));
            left -= share;
        }
    }

    @Override
    public void setBlockState(BlockState state) {
        if (hasLevel() && !level.isClientSide() && state.getValue(AXIS) != getMainConnectionAxis()) {
            splitEvenly();
            removeController(true);
            preventConnectivityUpdate();
        }
        super.setBlockState(state);
    }

    List<OilBarrelBlockEntity> takeApart() {
        Set<OilBarrelBlockEntity> parts = new LinkedHashSet<>();
        collectParts(getMainConnectionAxis(), parts);
        for (Direction.Axis axis : Direction.Axis.VALUES) {
            if (parts.size() < getTotalTankSize())
                collectParts(axis, parts);
        }
        tankInventory.setFluid(FluidStack.EMPTY);
        tankInventory.setCapacity(getCapacityMultiplier());
        for (OilBarrelBlockEntity part : parts) {
            part.tankInventory.setCapacity(getCapacityMultiplier());
            part.removeController(true);
        }
        return new ArrayList<>(parts);
    }

    private void collectParts(Direction.Axis axis, Set<OilBarrelBlockEntity> parts) {
        findPart(axis, part -> {
            if (part != null && part.getController().equals(worldPosition))
                parts.add(part);
            return false;
        });
    }

    @Override
    public void sendData() {
        if (syncCooldown > 0) {
            queuedSync = true;
            return;
        }
        super.sendData();
        queuedSync = false;
        syncCooldown = SYNC_RATE;
    }
    @Override
    public void setController(BlockPos controller) {
        if (level.isClientSide() && !isVirtual())
            return;
        if (controller.equals(this.controller))
            return;
        this.controller = controller;

        refreshCapability();
        setChanged();
        sendData();
    }

    void refreshCapability() {
        fluidCapability = handlerForCapability();
    }

    private FluidInventory handlerForCapability() {
        return new MultiblockFluidInventory<>(this, be -> be.tankInventory);
    }

    @Override
    public BlockPos getController() {
        return isController() ? worldPosition : controller;
    }

    @Environment(EnvType.CLIENT)
    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        OilBarrelBlockEntity controllerBE = getControllerBE();
        if (controllerBE == null)
            return false;
        return containedFluidTooltip(tooltip, isPlayerSneaking,
                CDGInv.fluidsAt(level, controllerBE.getBlockPos()));
    }
    @Override
    protected void read(ValueInput tag, boolean clientPacket) {
        super.read(tag, clientPacket);

        BlockPos controllerBefore = controller;
        int prevSize = width;
        int prevHeight = height;

        updateConnectivity = tag.getBooleanOr("Uninitialized", false);
        controller = null;
        lastKnownPos = null;

        lastKnownPos = tag.read("LastKnownPos", BlockPos.CODEC).orElse(null);
        controller = tag.read("Controller", BlockPos.CODEC).orElse(null);

        if (isController()) {
            width = tag.getIntOr("Size", 0);
            height = tag.getIntOr("Height", 0);
            tankInventory.setCapacity(getTotalTankSize() * getCapacityMultiplier());
            tankInventory.read(tag.childOrEmpty("TankContent"));
//            if (CDGInv.getSpace(tankInventory) < 0)
//                CDGInv.drain(tankInventory, -CDGInv.getSpace(tankInventory), false);
        } else if (tag.getInt("Size").isPresent()) {
            width = tag.getIntOr("Size", 1);
            height = tag.getIntOr("Height", 1);
        }

        updateCapability = true;

        if (!clientPacket)
            return;

        boolean changeOfController =
                !Objects.equals(controllerBefore, controller);
        if (changeOfController || prevSize != width || prevHeight != height) {
            if (hasLevel())
                level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), 16);
            if (isController())
                tankInventory.setCapacity(getCapacityMultiplier() * getTotalTankSize());
            invalidateRenderBoundingBox();
        }
    }

    @Override
    protected void write(ValueOutput tag, boolean clientPacket) {
        super.write(tag, clientPacket);

        if (updateConnectivity)
            tag.putBoolean("Uninitialized", true);
        if (lastKnownPos != null)
            tag.store("LastKnownPos", BlockPos.CODEC, lastKnownPos);
        if (!isController())
            tag.store("Controller", BlockPos.CODEC, getController());
        if (isController()) {
            tankInventory.write(tag.child("TankContent"));
            tag.putInt("Size", width);
            tag.putInt("Height", height);
        }

        if (!clientPacket)
            return;
        if (queuedSync)
            tag.putBoolean("LazySync", true);
    }

    public int getTotalTankSize() {
        return width * width * height;
    }

    public static int getCapacityMultiplier() {
        return AllConfigs.server().fluids.fluidTankCapacity.get() * CDGFluids.BUCKET_UNITS;
    }

    @Override
    public void preventConnectivityUpdate() {
        updateConnectivity = false;
    }

    @Override
    public void notifyMultiUpdated() {
        onFluidStackChanged(tankInventory.getFluid());
        setChanged();
    }

    @Override
    public Direction.Axis getMainConnectionAxis() {
        return getBlockState().getValue(AXIS);
    }

    @Override
    public int getMaxLength(Direction.Axis longAxis, int width) {
        return CDGConfig.server().MAX_OIL_BARREL_LENGTH_PER_WIDTH.get() * width;
    }

    @Override
    public int getMaxWidth() {
        return CDGConfig.server().MAX_OIL_BARREL_WIDTH.get();
    }

    @Override
    public int getHeight() {
        return height;
    }

    @Override
    public void setHeight(int height) {
        this.height = height;
    }

    @Override
    public int getWidth() {
        return width;
    }

    @Override
    public void setWidth(int width) {
        this.width = width;
    }

    @Override
    public boolean hasTank() {
        return true;
    }

    @Override
    public int getTankSize(int tank) {
        return getCapacityMultiplier();
    }

    @Override
    public void setTankSize(int tank, int blocks) {
        applyFluidTankSize(blocks);
    }

    @Override
    public FluidTank getTank(int tank) {
        return tankInventory;
    }

    @Override
    public FluidStack getFluid(int tank) {
        return tankInventory.getFluid()
                .copy();
    }

    @Override
    public boolean matches(FluidStack stack, FluidStack otherStack) {
        return FluidStack.areFluidsAndComponentsEqualIgnoreCapacity(stack, otherStack);
    }

    @Override
    public void transform(BlockEntity blockEntity, StructureTransform transform) {
        if (level.isClientSide())
            return;
        setDown = true;
        landing = transform;
        if (isController() && width == 0) {
            width = 1;
            height = 1;
            applyFluidTankSize(1);
            updateConnectivity = true;
        }
        if (movedFluid != null) {
            OilBarrelBlockEntity controllerBE = getControllerBE();
            if (controllerBE != null && controllerBE.landing == transform) {
                controllerBE.tankInventory.setFluid(movedFluid);
                movedFluid = null;
            }
            return;
        }
        if (isController())
            findPart(getMainConnectionAxis(), part -> {
                if (part == null || part.movedFluid == null)
                    return false;
                tankInventory.setFluid(part.movedFluid);
                part.movedFluid = null;
                return true;
            });
    }

    private boolean findPart(Direction.Axis axis, Predicate<OilBarrelBlockEntity> test) {
        for (int length = 0; length < height; length++) {
            for (int x = 0; x < width; x++) {
                for (int z = 0; z < width; z++) {
                    BlockPos pos = OilBarrelConnectivity.cell(worldPosition, axis, length, x, z);
                    if (test.test(ConnectivityHandler.partAt(getType(), level, pos)))
                        return true;
                }
            }
        }
        return false;
    }

    private void replaceController(FluidStack fluid) {
        BlockPos lost = controller;
        int reach = getMaxLength(getMainConnectionAxis(), getMaxWidth());
        List<OilBarrelBlockEntity> parts = landedIn(claimAt(lost, getMaxWidth(), reach), part -> lost.equals(part.controller));

        if (getTotalTankSize() > 1) {
            lead(parts, width, height, fluid);
        } else if (fluid.getAmount() > parts.size() * getCapacityMultiplier()) {
            lead(parts, 1, movedCapacity / getCapacityMultiplier(), fluid);
        } else {
            FluidStack left = fluid.copy();
            for (OilBarrelBlockEntity part : parts) {
                part.removeController(false);
                left.decrement(CDGInv.fill(part.tankInventory, left, false));
            }
        }
    }

    private void gatherParts() {
        BoundingBox claim = claimAt(worldPosition, width, height);
        if (landedIn(claim, part -> part.getController().equals(worldPosition)).size() > 1)
            return;

        boolean sideways = landing.rotation == Rotation.CLOCKWISE_90 || landing.rotation == Rotation.COUNTERCLOCKWISE_90;
        int x = (sideways ? claim.getZSpan() : claim.getXSpan()) - 1;
        int z = (sideways ? claim.getXSpan() : claim.getZSpan()) - 1;
        BlockPos end = landing.apply(landing.unapply(worldPosition).offset(x, claim.getYSpan() - 1, z));
        List<OilBarrelBlockEntity> parts = landedIn(BoundingBox.fromCorners(worldPosition, end), part -> part == this || part.isStray());
        if (parts.size() == 1)
            return;

        BoundingBox bounds = BoundingBox.encapsulatingPositions(parts.stream().map(BlockEntity::getBlockPos).toList()).orElseThrow();
        BlockPos corner = new BlockPos(bounds.minX(), bounds.minY(), bounds.minZ());
        OilBarrelBlockEntity leader = parts.stream().filter(part -> part.worldPosition.equals(corner)).findFirst().orElse(this);
        FluidStack fluid = tankInventory.getFluid();
        int size = width;
        int length = height;
        tankInventory.setFluid(FluidStack.EMPTY);
        applyFluidTankSize(1);
        width = 1;
        height = 1;
        leader.lead(parts, size, length, fluid);
    }

    private boolean isStray() {
        OilBarrelBlockEntity owner = getControllerBE();
        return owner == null || owner.landing == landing && owner.getTotalTankSize() == 1 && owner.tankInventory.isEmpty();
    }

    private void lead(List<OilBarrelBlockEntity> parts, int width, int height, FluidStack fluid) {
        controller = null;
        updateConnectivity = false;
        this.width = width;
        this.height = height;
        tankInventory.setCapacity(getTotalTankSize() * getCapacityMultiplier());
        tankInventory.setFluid(fluid);
        refreshCapability();
        for (OilBarrelBlockEntity part : parts) {
            if (part == this)
                continue;
            part.updateConnectivity = false;
            part.setController(worldPosition);
        }
    }

    private List<OilBarrelBlockEntity> landedIn(BoundingBox box, Predicate<OilBarrelBlockEntity> test) {
        List<OilBarrelBlockEntity> found = new ArrayList<>();
        BlockPos.betweenClosedStream(box).forEach(pos -> {
            OilBarrelBlockEntity part = ConnectivityHandler.partAt(getType(), level, pos);
            if (part != null && part.landing == landing && part.getMainConnectionAxis() == getMainConnectionAxis() && test.test(part))
                found.add(part);
        });
        return found;
    }

    private BoundingBox claimAt(BlockPos corner, int width, int height) {
        return switch (getMainConnectionAxis()) {
            case X -> BoundingBox.fromCorners(corner, corner.offset(height - 1, width - 1, width - 1));
            case Y -> BoundingBox.fromCorners(corner, corner.offset(width - 1, height - 1, width - 1));
            case Z -> BoundingBox.fromCorners(corner, corner.offset(width - 1, width - 1, height - 1));
        };
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        level.removeBlockEntity(pos);
        ConnectivityHandler.splitMulti(this);
    }
}
