package com.clientm.mixins;

import net.minecraft.client.renderer.entity.RendererLivingEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.clientm.module.impl.HitColourModule;

/** The red flash on a hit mob or player: 1.8 writes it as four numbers (red, green, blue, strength); each is swapped. */
@Mixin(RendererLivingEntity.class)
public abstract class MixinRendererLivingEntity_HitColour {

    private static final String PUT = "Ljava/nio/FloatBuffer;put(F)Ljava/nio/FloatBuffer;";

    @ModifyArg(method = "setBrightness", at = @At(value = "INVOKE", target = PUT, ordinal = 0))
    private float clientm$red(float v) {
        return HitColourModule.channel(0, v);
    }

    @ModifyArg(method = "setBrightness", at = @At(value = "INVOKE", target = PUT, ordinal = 1))
    private float clientm$green(float v) {
        return HitColourModule.channel(1, v);
    }

    @ModifyArg(method = "setBrightness", at = @At(value = "INVOKE", target = PUT, ordinal = 2))
    private float clientm$blue(float v) {
        return HitColourModule.channel(2, v);
    }

    @ModifyArg(method = "setBrightness", at = @At(value = "INVOKE", target = PUT, ordinal = 3))
    private float clientm$strength(float v) {
        return HitColourModule.channel(3, v);
    }
}
