package com.clientm.mixins;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.ClientM;

/** The free place above MeClipse (MixinTabFrameBuilder_MeClipse) is no button, only a gap with a line under it. */
@Pseudo
@Mixin(targets = "me.flashyreese.mods.reeses_sodium_options.client.gui.frame.tab.TabFrame", remap = false)
public abstract class MixinTabFrame_MeClipse {

    @Inject(method = "rebuildTabs", at = @At("RETURN"), require = 0)
    private void clientm$gap(CallbackInfo ci) {
        try {
            Class.forName("com.clientm.vulkan.MeClipsePages")
                .getMethod("drawGap", Object.class)
                .invoke(null, this);
        } catch (Throwable t) {
            ClientM.LOG.warn("Could not set MeClipse apart in the video settings", t);
        }
    }
}
