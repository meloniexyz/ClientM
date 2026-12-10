package com.clientm.mixins;

import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Vanilla gives up the CPU core once per frame (Thread.yield after the buffer swap). On a multi-core machine that only
 * hands the core to background threads the system would schedule elsewhere anyway, and costs a few microseconds a
 * frame.
 */
@Mixin(Minecraft.class)
public abstract class MixinMinecraft_NoYield {

    @Redirect(method = "runGameLoop", at = @At(value = "INVOKE", target = "Ljava/lang/Thread;yield()V"))
    private void clientm$noYield() {
        // Nothing: see the class comment.
    }

}
