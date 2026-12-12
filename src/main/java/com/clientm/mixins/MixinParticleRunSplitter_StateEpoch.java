package com.clientm.mixins;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.render.ParticleStateEpoch;

/** A run of see-through particles starts or ends: what was batched so far is drawn (see {@link ParticleStateEpoch}). */
@Pseudo
@Mixin(targets = "com.gtnewhorizons.angelica.rendering.ParticleRunSplitter", remap = false)
public abstract class MixinParticleRunSplitter_StateEpoch {

    @Inject(
        method = "splitIfNeeded",
        at = @At(
            value = "INVOKE",
            target = "Lcom/gtnewhorizons/angelica/client/rendering/DeferredDrawBatcher;isActive()Z"),
        require = 0)
    private static void clientm$split(CallbackInfo ci) {
        ParticleStateEpoch.changed();
    }

    @Inject(method = "beginRun", at = @At("HEAD"), require = 0)
    private static void clientm$run(CallbackInfo ci) {
        ParticleStateEpoch.changed();
    }
}
