package com.jesz.createdieselgenerators.mixins;

import com.jesz.createdieselgenerators.content.fluids.CDGFluid;
import com.jesz.createdieselgenerators.mixin_interfaces.IEntity;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class EntityMixin implements IEntity {

    @Unique
    public BlockPos create_diesel_generators$turretPos;

    @Inject(method = "load", at = @At("HEAD"))
    public void createdieselgenerators$load(ValueInput input, CallbackInfo ci) {
        create_diesel_generators$turretPos = input.read("TurretPos", BlockPos.CODEC).orElse(null);
    }

    @Inject(method = "save", at = @At("HEAD"))
    public void createdieselgenerators$save(ValueOutput output, CallbackInfoReturnable<Boolean> cir) {
        if (create_diesel_generators$turretPos != null)
            output.store("TurretPos", BlockPos.CODEC, create_diesel_generators$turretPos);
    }

    @WrapOperation(method = "updateSwimming", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/material/FluidState;is(Lnet/minecraft/tags/TagKey;)Z"))
    private boolean createdieselgenerators$startSwimming(FluidState state, TagKey<Fluid> tag, Operation<Boolean> original) {
        return original.call(state, tag) || state.getType() instanceof CDGFluid;
    }

    @Override
    public BlockPos getTurretPos() {
        return create_diesel_generators$turretPos;
    }

    @Override
    public void setTurretPos(BlockPos pos) {
        create_diesel_generators$turretPos = pos;
    }
}
