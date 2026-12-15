package com.clientm.mixins;

import net.minecraft.entity.Entity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.module.impl.FreelookModule;

/** Freelook: the mouse turns the camera instead of the player (setAngles is only called for mouse movement). */
@Mixin(Entity.class)
public abstract class MixinEntity_Freelook {

    @Inject(method = "setAngles", at = @At("HEAD"), cancellable = true)
    private void clientm$turnCamera(float yaw, float pitch, CallbackInfo ci) {
        if (FreelookModule.turn((Entity) (Object) this, yaw, pitch)) ci.cancel();
    }
}
