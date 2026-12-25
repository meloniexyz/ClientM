package com.clientm.mixins;

import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Vanilla gives up the CPU core once per frame (Thread.yield after the buffer swap). On a multi-core machine that only
 * hands the core to background threads the system would schedule elsewhere anyway, and costs a few microseconds a
 * frame. It also asks OpenGL twice a frame whether there was an error, which only ends up in the log and can make the
 * driver's own thread stop and answer.
 */
@Mixin(Minecraft.class)
public abstract class MixinMinecraft_NoYield {

    @Redirect(method = "runGameLoop", at = @At(value = "INVOKE", target = "Ljava/lang/Thread;yield()V"))
    private void clientm$noYield() {
        // Nothing: see the class comment.
    }

    /** Not required: another mod may already have taken the checks out. */
    @Redirect(
        method = "runGameLoop",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;checkGLError(Ljava/lang/String;)V"),
        require = 0)
    private void clientm$noErrorCheck(Minecraft mc, String where) {}

}
