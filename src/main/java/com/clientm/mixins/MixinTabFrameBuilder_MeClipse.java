package com.clientm.mixins;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.clientm.ClientM;

/** Keeps a place free above MeClipse in the list of the video settings, so it stands as a block of its own. */
@Pseudo
@Mixin(targets = "me.flashyreese.mods.reeses_sodium_options.client.gui.frame.tab.TabFrame$Builder", remap = false)
public abstract class MixinTabFrameBuilder_MeClipse {

    @Inject(method = "build", at = @At("HEAD"), require = 0)
    private void clientm$gap(CallbackInfoReturnable<Object> cir) {
        try {
            Class.forName("com.clientm.vulkan.MeClipsePages")
                .getMethod("addGap", Object.class)
                .invoke(null, this);
        } catch (Throwable t) {
            ClientM.LOG.warn("Could not set MeClipse apart in the video settings", t);
        }
    }
}
