package com.clientm.mixins;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.ClientM;
import com.clientm.module.impl.MeClipseModule;

/**
 * The video settings (Angelica's) get MeClipse and its tabs at the end of their list (com.clientm.vulkan.MeClipsePages,
 * reached by name because that code is built against Angelica), and typed keys for its numbers and hotkeys.
 */
@Pseudo
@Mixin(targets = "me.flashyreese.mods.reeses_sodium_options.client.gui.ReeseSodiumVideoOptionsScreen", remap = false)
public abstract class MixinReeseSodiumVideoOptionsScreen_MeClipse {

    @Inject(method = "<init>", at = @At("RETURN"), require = 0)
    private void clientm$meClipsePages(CallbackInfo ci) {
        try {
            Class.forName("com.clientm.vulkan.MeClipsePages")
                .getMethod("add", Object.class)
                .invoke(null, this);
        } catch (Throwable t) {
            ClientM.LOG.warn("Could not add MeClipse to the video settings", t);
        }
    }

    // By both names: the development one and the one in the released game.
    @Inject(method = { "keyTyped", "func_73869_a" }, at = @At("HEAD"), cancellable = true, require = 0)
    private void clientm$meClipseKey(char c, int key, CallbackInfo ci) {
        if (MeClipseModule.videoSettingsKey(c, key)) ci.cancel();
    }
}
