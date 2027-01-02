package com.clientm.mixins;

import net.minecraft.client.shader.Framebuffer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.render.GlFastFrame;

/** Leaves out the copy to the window when {@link GlFastFrame} has drawn the frame there already. */
@Mixin(Framebuffer.class)
public abstract class MixinFramebuffer_GlFastFrame {

    @Inject(method = "framebufferRender", at = @At("HEAD"), cancellable = true)
    private void clientm$skipCopy(int width, int height, CallbackInfo ci) {
        if (GlFastFrame.skipCopy((Framebuffer) (Object) this, width, height)) ci.cancel();
    }
}
