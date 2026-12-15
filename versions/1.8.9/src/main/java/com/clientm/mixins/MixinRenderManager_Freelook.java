package com.clientm.mixins;

import net.minecraft.client.renderer.entity.RenderManager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.module.impl.FreelookModule;

/** Freelook: nametags face the camera. */
@Mixin(RenderManager.class)
public abstract class MixinRenderManager_Freelook {

    @Inject(method = "cacheActiveRenderInfo", at = @At("HEAD"))
    private void clientm$freelookStart(CallbackInfo ci) {
        FreelookModule.cameraStart();
    }

    @Inject(method = "cacheActiveRenderInfo", at = @At("RETURN"))
    private void clientm$freelookEnd(CallbackInfo ci) {
        FreelookModule.cameraEnd();
    }
}
