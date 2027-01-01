package com.clientm.mixins;

import net.minecraft.client.renderer.ItemRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.module.impl.MotionBlurModule;

/** Hand-only motion blur runs between the held item and the pictures over the whole screen (water, fire). */
@Mixin(ItemRenderer.class)
public abstract class MixinItemRenderer_MotionBlur {

    @Inject(method = "renderOverlays", at = @At("HEAD"))
    private void clientm$afterHand(float partialTicks, CallbackInfo ci) {
        MotionBlurModule.afterHand();
    }
}
