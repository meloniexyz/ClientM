package com.clientm.mixins;

import java.util.Queue;
import java.util.concurrent.FutureTask;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;

import org.apache.logging.log4j.Logger;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.compat.EarlyTasks;
import com.clientm.input.FramePackets;
import com.clientm.input.WorldSwap;

/** Where in the game loop Hit Fix K1 to K3 handle packets. Only there, not on every updateDisplay: the loading screen
 * calls that too, in the middle of a world change. */
@Mixin(Minecraft.class)
public abstract class MixinMinecraft_FramePackets implements EarlyTasks {

    @Shadow
    @Final
    private static Logger logger;
    @Shadow
    @Final
    private Queue<FutureTask<?>> scheduledTasks;

    /** As the game does at the start of a frame, under the same lock. */
    @Override
    public void clientm$runTasks(int most, boolean midFrame) {
        synchronized (scheduledTasks) {
            // Adding a task takes the lock too, so a world swap in the queue is already known here.
            if (midFrame && WorldSwap.waiting()) return;
            for (int i = 0; i < most && !scheduledTasks.isEmpty(); i++) Util.runTask(scheduledTasks.poll(), logger);
        }
    }

    @Inject(
        method = "runGameLoop",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/shader/Framebuffer;bindFramebuffer(Z)V"),
        require = 1)
    private void clientm$beforeDraw(CallbackInfo ci) {
        FramePackets.beforeDraw();
    }

    @Inject(
        method = "runGameLoop",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;updateDisplay()V"),
        require = 1)
    private void clientm$beforeShow(CallbackInfo ci) {
        FramePackets.beforeShow();
    }

    @Inject(
        method = "runGameLoop",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/Minecraft;updateDisplay()V",
            shift = At.Shift.AFTER),
        require = 1)
    private void clientm$afterShow(CallbackInfo ci) {
        FramePackets.afterShow();
    }
}
