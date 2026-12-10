package com.clientm.mixins;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.clientm.ClientM;

/**
 * The Performance page of the video settings (Angelica's) gets the Render Scale slider (com.clientm.vulkan
 * .RenderScalePage, reached by name because that code is built against Angelica).
 */
@Pseudo
@Mixin(targets = "me.jellysquid.mods.sodium.client.gui.SodiumGameOptionPages", remap = false)
public abstract class MixinSodiumGameOptionPages_RenderScale {

    @Inject(method = "performance", at = @At("RETURN"), cancellable = true, require = 0)
    private static void clientm$renderScale(CallbackInfoReturnable<Object> cir) {
        try {
            Object page = Class.forName("com.clientm.vulkan.RenderScalePage")
                .getMethod("wrap", Object.class)
                .invoke(null, cir.getReturnValue());
            if (page != null) cir.setReturnValue(page);
        } catch (Throwable t) {
            ClientM.LOG.warn("Could not add Render Scale to the Performance settings page", t);
        }
    }
}
