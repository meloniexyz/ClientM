package com.clientm.mixins;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.render.ParticleStateEpoch;

/**
 * Reuses the last reading of the graphics state while nothing can have changed it (see {@link ParticleStateEpoch}).
 * The reading is restored from a private copy, because some particle descriptions write into the state they are given.
 */
@Pseudo
@Mixin(targets = "com.gtnewhorizons.angelica.rendering.particles.ParticleRenderState", remap = false)
public abstract class MixinParticleRenderState_Cache {

    @Shadow
    public int texture;
    @Shadow
    public boolean blend;
    @Shadow
    public int blendSrc;
    @Shadow
    public int blendDst;
    @Shadow
    public int blendSrcAlpha;
    @Shadow
    public int blendDstAlpha;
    @Shadow
    public boolean depthMask;

    @Unique
    private int clientm$epoch = Integer.MIN_VALUE;
    @Unique
    private int clientm$texture, clientm$blendSrc, clientm$blendDst, clientm$blendSrcAlpha, clientm$blendDstAlpha;
    @Unique
    private boolean clientm$blend, clientm$depthMask;

    @Inject(method = "sample", at = @At("HEAD"), cancellable = true, require = 0)
    private void clientm$reuse(CallbackInfo ci) {
        if (clientm$epoch != ParticleStateEpoch.epoch || ParticleStateEpoch.OFF) return;
        texture = clientm$texture;
        blend = clientm$blend;
        blendSrc = clientm$blendSrc;
        blendDst = clientm$blendDst;
        blendSrcAlpha = clientm$blendSrcAlpha;
        blendDstAlpha = clientm$blendDstAlpha;
        depthMask = clientm$depthMask;
        ci.cancel();
    }

    @Inject(method = "sample", at = @At("RETURN"), require = 0)
    private void clientm$keep(CallbackInfo ci) {
        clientm$texture = texture;
        clientm$blend = blend;
        clientm$blendSrc = blendSrc;
        clientm$blendDst = blendDst;
        clientm$blendSrcAlpha = blendSrcAlpha;
        clientm$blendDstAlpha = blendDstAlpha;
        clientm$depthMask = depthMask;
        clientm$epoch = ParticleStateEpoch.epoch;
    }
}
