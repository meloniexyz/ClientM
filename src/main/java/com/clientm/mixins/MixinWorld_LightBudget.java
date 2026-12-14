package com.clientm.mixins;

import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.clientm.render.LightBudget;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

/** See {@link LightBudget}. */
@Mixin(World.class)
public abstract class MixinWorld_LightBudget {

    @Shadow
    public boolean isRemote;

    @Shadow
    public abstract int getSavedLightValue(EnumSkyBlock type, int x, int y, int z);

    @Inject(method = "updateLightByType", at = @At("HEAD"), cancellable = true)
    private void clientm$later(EnumSkyBlock type, int x, int y, int z, CallbackInfoReturnable<Boolean> cir) {
        // It counts as done.
        if (isRemote && LightBudget.later((World) (Object) this, type, x, y, z)) cir.setReturnValue(true);
    }

    @Inject(method = "updateLightByType", at = @At("RETURN"))
    private void clientm$done(EnumSkyBlock type, int x, int y, int z, CallbackInfoReturnable<Boolean> cir) {
        if (isRemote) LightBudget.done((World) (Object) this);
    }

    /** The place the update starts at. */
    @WrapOperation(
        method = "updateLightByType",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/World;computeLightValue(IIILnet/minecraft/world/EnumSkyBlock;)I",
            ordinal = 0))
    private int clientm$first(World w, int x, int y, int z, EnumSkyBlock type, Operation<Integer> original) {
        int light = original.call(w, x, y, z, type);
        if (isRemote) LightBudget.start(w, getSavedLightValue(type, x, y, z), light);
        return light;
    }

    /** Every place it spreads to. With the light it has already, a place counts as finished. */
    @WrapOperation(
        method = "updateLightByType",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/World;computeLightValue(IIILnet/minecraft/world/EnumSkyBlock;)I",
            ordinal = 1))
    private int clientm$next(World w, int x, int y, int z, EnumSkyBlock type, Operation<Integer> original) {
        if (isRemote && LightBudget.stop(w, type, x, y, z)) return getSavedLightValue(type, x, y, z);
        return original.call(w, x, y, z, type);
    }
}
