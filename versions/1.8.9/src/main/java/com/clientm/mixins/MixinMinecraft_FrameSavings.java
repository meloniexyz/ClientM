package com.clientm.mixins;

import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Two things vanilla does every frame for nothing: asking OpenGL twice whether there was an error, which only ends up
 * in the log and makes a driver that works on its own thread stop and answer, and giving up the CPU core.
 */
@Mixin(Minecraft.class)
public abstract class MixinMinecraft_FrameSavings {

    @Redirect(
        method = "runGameLoop",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;checkGLError(Ljava/lang/String;)V"),
        require = 0)
    private void clientm$noErrorCheck(Minecraft mc, String where) {}

    @Redirect(method = "runGameLoop", at = @At(value = "INVOKE", target = "Ljava/lang/Thread;yield()V", remap = false), require = 0)
    private void clientm$noYield() {}
}
