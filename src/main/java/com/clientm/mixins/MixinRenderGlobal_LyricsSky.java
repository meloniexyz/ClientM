package com.clientm.mixins;

import net.minecraft.client.renderer.RenderGlobal;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.kangetsulyrics.render.SkyRenderer;

/**
 * Draws the 観月 Lyrics sky animation at the end of the game's own sky pass. The terrain is drawn afterwards, so it
 * shows exactly where the sky shows and nowhere else.
 */
@Mixin(RenderGlobal.class)
public abstract class MixinRenderGlobal_LyricsSky {

    @Inject(method = "renderSky", at = @At("RETURN"), require = 0)
    private void clientm$lyricsSky(float partialTicks, CallbackInfo ci) {
        SkyRenderer.render(partialTicks);
    }
}
