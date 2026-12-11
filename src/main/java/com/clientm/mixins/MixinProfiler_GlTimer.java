package com.clientm.mixins;

import net.minecraft.profiler.Profiler;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.debug.GlFrameTimer;

/** Development aid: hands profiler sections to {@link GlFrameTimer}. */
@Mixin(Profiler.class)
public abstract class MixinProfiler_GlTimer {

    @Inject(method = "startSection", at = @At("HEAD"))
    private void clientm$start(String name, CallbackInfo ci) {
        if (GlFrameTimer.ON) GlFrameTimer.push(name);
    }

    @Inject(method = "endSection", at = @At("HEAD"))
    private void clientm$end(CallbackInfo ci) {
        if (GlFrameTimer.ON) GlFrameTimer.pop();
    }
}
