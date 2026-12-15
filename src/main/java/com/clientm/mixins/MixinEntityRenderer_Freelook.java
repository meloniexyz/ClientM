package com.clientm.mixins;

import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.culling.ICamera;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.module.impl.FreelookModule;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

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

    /** The visible chunks are picked again when the camera turns. */
    @WrapOperation(
        method = "renderWorld",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/RenderGlobal;clipRenderersByFrustum(Lnet/minecraft/client/renderer/culling/ICamera;F)V"),
        require = 0)
    private void clientm$freelookTerrain(RenderGlobal self, ICamera camera, float partialTicks,
        Operation<Void> original) {
        FreelookModule.cameraStart();
        try {
            original.call(self, camera, partialTicks);
        } finally {
            FreelookModule.cameraEnd();
        }
    }
}
