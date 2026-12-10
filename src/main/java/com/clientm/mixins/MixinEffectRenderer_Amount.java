package com.clientm.mixins;

import net.minecraft.client.particle.EffectRenderer;
import net.minecraft.client.particle.EntityFX;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.module.impl.ParticlesModule;

/** The Particles module: only the chosen share of new particles is added. */
@Mixin(EffectRenderer.class)
public abstract class MixinEffectRenderer_Amount {

    @Inject(method = "addEffect", at = @At("HEAD"), cancellable = true)
    private void clientm$amount(EntityFX fx, CallbackInfo ci) {
        if (!ParticlesModule.keepParticle()) ci.cancel();
    }
}
