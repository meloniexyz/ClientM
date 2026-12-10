package com.clientm.mixins;

import net.minecraft.client.renderer.EntityRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.module.impl.RenderScaleModule;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

/** Render scale: the world is drawn into a smaller image, then stretched onto the screen before the HUD. */
@Mixin(EntityRenderer.class)
public abstract class MixinEntityRenderer_RenderScale {

    @WrapOperation(
        method = "updateCameraAndRender",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/EntityRenderer;renderWorld(FJ)V"),
        require = 0)
    private void clientm$scaledWorld(EntityRenderer self, float partialTicks, long finishTime,
        Operation<Void> original) {
        if (!RenderScaleModule.beginWorld()) {
            original.call(self, partialTicks, finishTime);
            return;
        }
        try {
            original.call(self, partialTicks, finishTime);
        } finally {
            RenderScaleModule.endWorld();
        }
    }

    /** renderWorld sets the full-window viewport just before it clears; switch it to the small image's size. */
    @Inject(
        method = "renderWorld",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/EntityRenderer;updateFogColor(F)V"),
        require = 0)
    private void clientm$scaledViewport(float partialTicks, long finishTime, CallbackInfo ci) {
        RenderScaleModule.fixViewport();
    }
}
