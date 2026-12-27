package com.clientm.mixins;

import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.input.FramePackets;

/** Where in the game loop Hit Fix K1 to K3 handle packets. Only there, for the reason in MixinMinecraft_HitFix. */
@Mixin(Minecraft.class)
public abstract class MixinMinecraft_FramePackets {

    @Inject(
        method = "runGameLoop",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/shader/Framebuffer;bindFramebuffer(Z)V"),
        require = 1)
    private void clientm$beforeDraw(CallbackInfo ci) {
        FramePackets.beforeDraw();
    }

    @Inject(
        method = "runGameLoop",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;func_147120_f()V"),
        require = 1)
    private void clientm$beforeShow(CallbackInfo ci) {
        FramePackets.beforeShow();
    }

    @Inject(
        method = "runGameLoop",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;func_147120_f()V", shift = At.Shift.AFTER),
        require = 1)
    private void clientm$afterShow(CallbackInfo ci) {
        FramePackets.afterShow();
    }
}
