package com.clientm.mixins;

import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.render.GlFastFrame;

/** The game loop's part of {@link GlFastFrame}. */
@Mixin(Minecraft.class)
public abstract class MixinMinecraft_GlFastFrame {

    @Inject(
        method = "runGameLoop",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/shader/Framebuffer;bindFramebuffer(Z)V"))
    private void clientm$frameStart(CallbackInfo ci) {
        GlFastFrame.frameStart((Minecraft) (Object) this);
    }

    @Inject(
        method = "runGameLoop",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/shader/Framebuffer;unbindFramebuffer()V"))
    private void clientm$drawn(CallbackInfo ci) {
        GlFastFrame.drawn((Minecraft) (Object) this);
    }
}
