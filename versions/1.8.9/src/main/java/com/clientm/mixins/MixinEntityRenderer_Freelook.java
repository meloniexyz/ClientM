package com.clientm.mixins;

import net.minecraft.client.renderer.EntityRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.module.impl.FreelookModule;

/** Freelook: the camera is placed with its own rotation, not the player's. */
@Mixin(EntityRenderer.class)
public abstract class MixinEntityRenderer_Freelook {

    @Inject(method = "orientCamera", at = @At("HEAD"))
    private void clientm$freelookStart(CallbackInfo ci) {
        FreelookModule.cameraStart();
    }

    @Inject(method = "orientCamera", at = @At("RETURN"))
    private void clientm$freelookEnd(CallbackInfo ci) {
        FreelookModule.cameraEnd();
    }
}
