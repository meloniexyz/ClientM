package com.clientm.mixins;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.clientm.render.GlShaderWarmup;

/** Tells {@link GlShaderWarmup} which shaders Angelica builds. */
@Pseudo
@Mixin(targets = "com.gtnewhorizons.angelica.glsm.ffp.ShaderCache", remap = false)
public abstract class MixinShaderCache_Warmup {

    @Inject(
        method = "getOrCreate",
        at = @At(
            value = "INVOKE",
            target = "Lcom/gtnewhorizons/angelica/glsm/ffp/ShaderCache;getOrGenerateVertex(Lcom/gtnewhorizons/angelica/glsm/ffp/VertexKey;)Ljava/lang/String;"),
        require = 0)
    private void clientm$building(long vertex, long[] fragment, int length, CallbackInfoReturnable<Object> cir) {
        GlShaderWarmup.building(vertex, fragment, length);
    }

    @Inject(
        method = "getOrCreate",
        at = @At(value = "INVOKE", target = "Lcom/gtnewhorizons/angelica/glsm/ffp/ShaderCache;findEmptySlot(J)I"),
        require = 0)
    private void clientm$built(long vertex, long[] fragment, int length, CallbackInfoReturnable<Object> cir) {
        GlShaderWarmup.built();
    }
}
