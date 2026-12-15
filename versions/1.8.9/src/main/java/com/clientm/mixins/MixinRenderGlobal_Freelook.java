package com.clientm.mixins;

import net.minecraft.client.renderer.RenderGlobal;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.module.impl.FreelookModule;

/** Freelook: the visible chunks are picked again when the camera turns. */
@Mixin(RenderGlobal.class)
public abstract class MixinRenderGlobal_Freelook {

    @Inject(method = "setupTerrain", at = @At("HEAD"))
    private void clientm$freelookStart(CallbackInfo ci) {
        FreelookModule.cameraStart();
    }

    @Inject(method = "setupTerrain", at = @At("RETURN"))
    private void clientm$freelookEnd(CallbackInfo ci) {
        FreelookModule.cameraEnd();
    }
}
