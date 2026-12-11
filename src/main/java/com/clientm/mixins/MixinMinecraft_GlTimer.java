package com.clientm.mixins;

import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.debug.GlFrameTimer;

/** Development aid: the parts of the game loop that have no profiler section, for {@link GlFrameTimer}. */
@Mixin(Minecraft.class)
public abstract class MixinMinecraft_GlTimer {

    private static final String FBO = "Lnet/minecraft/client/shader/Framebuffer;framebufferRender(II)V";
    private static final String OVERLAY = "Lnet/minecraft/client/renderer/EntityRenderer;func_152430_c(F)V";
    private static final String SWAP = "Lnet/minecraft/client/Minecraft;func_147120_f()V";

    @Inject(method = "runGameLoop", at = @At("HEAD"))
    private void clientm$loop(CallbackInfo ci) {
        if (GlFrameTimer.ON) GlFrameTimer.frameStart();
    }

    @Inject(method = "runGameLoop", at = @At(value = "INVOKE", target = FBO))
    private void clientm$copy(CallbackInfo ci) {
        if (GlFrameTimer.ON) GlFrameTimer.push("SCREENCOPY");
    }

    @Inject(method = "runGameLoop", at = @At(value = "INVOKE", target = FBO, shift = At.Shift.AFTER))
    private void clientm$copyEnd(CallbackInfo ci) {
        if (GlFrameTimer.ON) GlFrameTimer.pop();
    }

    @Inject(method = "runGameLoop", at = @At(value = "INVOKE", target = OVERLAY))
    private void clientm$overlay(CallbackInfo ci) {
        if (GlFrameTimer.ON) GlFrameTimer.push("STREAMOVERLAY");
    }

    @Inject(method = "runGameLoop", at = @At(value = "INVOKE", target = OVERLAY, shift = At.Shift.AFTER))
    private void clientm$overlayEnd(CallbackInfo ci) {
        if (GlFrameTimer.ON) GlFrameTimer.pop();
    }

    @Inject(method = "func_147120_f", at = @At("HEAD"))
    private void clientm$swap(CallbackInfo ci) {
        if (GlFrameTimer.ON) GlFrameTimer.push("SWAP");
    }

    @Inject(method = "func_147120_f", at = @At("RETURN"))
    private void clientm$swapEnd(CallbackInfo ci) {
        if (GlFrameTimer.ON) GlFrameTimer.pop();
    }
}
