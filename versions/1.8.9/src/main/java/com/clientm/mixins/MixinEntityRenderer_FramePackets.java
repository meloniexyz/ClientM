package com.clientm.mixins;

import net.minecraft.client.renderer.EntityRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.input.FramePackets;

/**
 * Hit Fix K3's Multi Drain: before the world, the hand and the HUD, where the game clears (part of) the screen. Not on
 * every clear, because another mod's can come while the game goes through the entities that a packet may add or
 * remove.
 */
@Mixin(EntityRenderer.class)
public abstract class MixinEntityRenderer_FramePackets {

    @Inject(
        method = "renderWorldPass",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GlStateManager;clear(I)V"),
        require = 0)
    private void clientm$worldPart(CallbackInfo ci) {
        FramePackets.midFrame();
    }

    @Inject(method = "setupOverlayRendering", at = @At("HEAD"), require = 0)
    private void clientm$hud(CallbackInfo ci) {
        FramePackets.midFrame();
    }
}
