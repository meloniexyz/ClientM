package com.clientm.mixins;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * On OpenGL, reads the window's messages (mouse, keyboard, focus) at most once per millisecond, as ClientM's Vulkan
 * renderer does: a read costs about 20 us. SDL keeps every message until the next read, so nothing is lost; below 1000
 * FPS every frame still reads. CLIENTM_PUMP_US sets another interval (0 reads every frame).
 */
@Pseudo
@Mixin(targets = "com.gtnewhorizons.angelica.lwjgl3.Lwjgl3GLRenderBackend", remap = false)
public abstract class MixinGlBackend_Pump {

    @Unique
    private static final long CLIENTM$INTERVAL = clientm$interval();
    @Unique
    private long clientm$lastPump;

    @Unique
    private static long clientm$interval() {
        try {
            String v = System.getenv("CLIENTM_PUMP_US");
            return v == null ? 1_000_000L : Math.max(0, Long.parseLong(v.trim())) * 1000L;
        } catch (NumberFormatException e) {
            return 1_000_000L;
        }
    }

    @Inject(method = "pumpDisplayMessages", at = @At("HEAD"), cancellable = true, require = 0)
    private void clientm$pump(CallbackInfo ci) {
        long now = System.nanoTime();
        if (now - clientm$lastPump < CLIENTM$INTERVAL) ci.cancel();
        else clientm$lastPump = now;
    }
}
