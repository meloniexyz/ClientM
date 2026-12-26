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
 * Fullbright: brightens the lightmap. The game rebuilds it once a tick, first thing in updateCameraAndRender, while
 * lightmapUpdateNeeded is set. This has it rebuilt just before that (with the resource pack lightmaps Angelica adds to
 * updateLightmap), then brightens and uploads the result; the game then finds nothing left to do. Switched off, the
 * next tick puts the normal one back.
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

    @Shadow
    protected abstract void updateLightmap(float partialTicks);

    @Inject(method = "updateCameraAndRender", at = @At("HEAD"))
    private void clientm$fullbright(float partialTicks, CallbackInfo ci) {
        if (!lightmapUpdateNeeded || !FullbrightModule.active()) return;
        updateLightmap(partialTicks);
        FullbrightModule.brighten(lightmapColors);
        lightmapTexture.updateDynamicTexture();
        lightmapUpdateNeeded = false;
    }
}
