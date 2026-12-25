package com.clientm.mixins;

import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.module.impl.FullbrightModule;

/**
 * Fullbright: uploads a white lightmap before the game gets to its own. The game rebuilds the lightmap once a tick,
 * first thing in updateCameraAndRender, and only while lightmapUpdateNeeded is set; clearing it here skips that, along
 * with the resource pack lightmaps Angelica adds to updateLightmap. Switched off, the next tick puts the normal one
 * back.
 */
@Mixin(EntityRenderer.class)
public abstract class MixinEntityRenderer_Fullbright {

    @Shadow
    @Final
    private DynamicTexture lightmapTexture;

    @Shadow
    @Final
    private int[] lightmapColors;

    @Shadow
    private boolean lightmapUpdateNeeded;

    @Inject(method = "updateCameraAndRender", at = @At("HEAD"))
    private void clientm$fullbright(float partialTicks, CallbackInfo ci) {
        if (!lightmapUpdateNeeded || !FullbrightModule.fill(lightmapColors)) return;
        lightmapTexture.updateDynamicTexture();
        lightmapUpdateNeeded = false;
    }
}
