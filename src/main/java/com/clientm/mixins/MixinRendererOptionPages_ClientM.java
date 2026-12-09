package com.clientm.mixins;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.clientm.ClientM;

/**
 * Angelica's Renderer settings page gets ClientM's renderer added: one choice between ClientM's Vulkan, Angelica's
 * Vulkan and OpenGL, and a line saying which one is running (see com.clientm.vulkan.RendererPage). Reached by class
 * name, because that code is built against Angelica and LWJGL 3.
 */
@Pseudo
@Mixin(targets = "com.gtnewhorizons.angelica.client.gui.RendererOptionPages", remap = false)
public abstract class MixinRendererOptionPages_ClientM {

    @Inject(method = "renderer", at = @At("RETURN"), cancellable = true, require = 0)
    private static void clientm$rendererChoice(CallbackInfoReturnable<Object> cir) {
        try {
            Object page = Class.forName("com.clientm.vulkan.RendererPage")
                .getMethod("wrap", Object.class)
                .invoke(null, cir.getReturnValue());
            if (page != null) cir.setReturnValue(page);
        } catch (Throwable t) {
            ClientM.LOG.warn("Could not add ClientM's renderer to the Renderer settings page", t);
        }
    }
}
