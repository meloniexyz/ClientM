package com.clientm.mixins;

import net.minecraft.client.renderer.EntityRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.clientm.module.impl.MotionBlurModule;
import com.clientm.module.impl.SaturationModule;
import com.clientm.module.impl.ZoomModule;

@Mixin(EntityRenderer.class)
public abstract class MixinEntityRenderer {

    /** Zoom narrows the world's view; the held item asks without the FOV setting and keeps its look. */
    @Inject(method = "getFOVModifier", at = @At("RETURN"), cancellable = true)
    private void clientm$zoom(float partialTicks, boolean useFovSetting, CallbackInfoReturnable<Float> cir) {
        if (useFovSetting) cir.setReturnValue(ZoomModule.fov(cir.getReturnValue()));
    }

    /** Motion blur, then Color Saturation, run right after the world and the hand are drawn, before the HUD. */
    @Inject(
        method = "updateCameraAndRender",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/EntityRenderer;renderWorld(FJ)V", shift = At.Shift.AFTER))
    private void clientm$motionBlur(float partialTicks, long nanoTime, CallbackInfo ci) {
        MotionBlurModule.afterWorld();
        SaturationModule.afterWorld();
    }

    /** The blur can treat the world and the held item differently. */
    @Inject(method = "renderHand", at = @At("HEAD"))
    private void clientm$beforeHand(float partialTicks, int pass, CallbackInfo ci) {
        MotionBlurModule.beforeHand();
    }
}
