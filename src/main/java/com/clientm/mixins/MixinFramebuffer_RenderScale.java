package com.clientm.mixins;

import net.minecraft.client.shader.Framebuffer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.module.impl.RenderScaleModule;

/**
 * Render scale: while the world is drawn into the smaller image, code that binds the game's main image (Angelica's
 * world pipeline does so as the world starts) gets the smaller one instead.
 */
@Mixin(Framebuffer.class)
public abstract class MixinFramebuffer_RenderScale {

    @Inject(method = "bindFramebuffer", at = @At("HEAD"), cancellable = true)
    private void clientm$bindScaled(boolean viewport, CallbackInfo ci) {
        if (RenderScaleModule.redirectBind((Framebuffer) (Object) this, viewport)) ci.cancel();
    }
}
