package com.clientm.mixins;

import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.debug.ScreenshotTour;

/** Benchmark profiling (CLIENTM_BENCH_PROFILE): see {@link ScreenshotTour#endOfGameLoop}. */
@Mixin(Minecraft.class)
public abstract class MixinMinecraft_BenchProfile {

    @Inject(method = "runGameLoop", at = @At("RETURN"))
    private void clientm$benchProfile(CallbackInfo ci) {
        ScreenshotTour.endOfGameLoop((Minecraft) (Object) this);
    }
}
