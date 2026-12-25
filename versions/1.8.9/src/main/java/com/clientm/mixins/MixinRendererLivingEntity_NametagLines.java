package com.clientm.mixins;

import net.minecraft.client.renderer.entity.RendererLivingEntity;
import net.minecraft.entity.EntityLivingBase;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.render.NametagLines;

/** The lines the server puts over the name of a sneaking player (standing: {@link MixinRender_NametagLines}). */
@Mixin(RendererLivingEntity.class)
public abstract class MixinRendererLivingEntity_NametagLines {

    /** The only text renderName writes itself is a sneaking player's name. */
    @Inject(
        method = "renderName(Lnet/minecraft/entity/EntityLivingBase;DDD)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/FontRenderer;drawString(Ljava/lang/String;III)I"))
    private void clientm$linesAboveSneaking(EntityLivingBase entity, double x, double y, double z, CallbackInfo ci) {
        NametagLines.drawSneaking(entity);
    }
}
