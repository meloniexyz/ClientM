package com.clientm.mixins;

import net.minecraft.client.renderer.ActiveRenderInfo;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.module.impl.FreelookModule;

/** Freelook: particles face the camera. */
@Mixin(ActiveRenderInfo.class)
public abstract class MixinActiveRenderInfo_Freelook {

    @Inject(method = "updateRenderInfo", at = @At("HEAD"))
    private static void clientm$freelookStart(CallbackInfo ci) {
        FreelookModule.cameraStart();
    }

    @Inject(method = "updateRenderInfo", at = @At("RETURN"))
    private static void clientm$freelookEnd(CallbackInfo ci) {
        FreelookModule.cameraEnd();
    }
}
