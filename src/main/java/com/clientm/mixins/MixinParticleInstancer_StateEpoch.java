package com.clientm.mixins;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.render.ParticleStateEpoch;

/** The places in Angelica's particle batching where the graphics state may change (see {@link ParticleStateEpoch}). */
@Pseudo
@Mixin(targets = "com.gtnewhorizons.angelica.rendering.particles.ParticleInstancer", remap = false)
public abstract class MixinParticleInstancer_StateEpoch {

    @Inject(method = { "beginLayer", "endLayer", "flush", "clear" }, at = @At("HEAD"), require = 0)
    private static void clientm$layerOrDraw(CallbackInfo ci) {
        ParticleStateEpoch.changed();
    }

    /** A particle Angelica cannot describe draws itself, and may change any state while doing so. */
    @Inject(
        method = "renderActive",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/particle/EntityFX;renderParticle(Lnet/minecraft/client/renderer/Tessellator;FFFFFF)V"),
        require = 0)
    private static void clientm$selfDrawn(CallbackInfo ci) {
        ParticleStateEpoch.changed();
    }
}
