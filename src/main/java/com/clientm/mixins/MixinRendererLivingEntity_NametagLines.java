package com.clientm.mixins;

import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RendererLivingEntity;
import net.minecraft.entity.EntityLivingBase;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.render.NametagLines;

/** The lines the server puts over a player's name, such as the faction. */
@Mixin(RendererLivingEntity.class)
public abstract class MixinRendererLivingEntity_NametagLines extends Render {

    /** func_96449_a draws a standing player's nametag, moved up already where a score goes under it. */
    @Inject(method = "func_96449_a", at = @At("RETURN"))
    private void clientm$linesAbove(EntityLivingBase entity, double x, double y, double z, String name, float scale,
        double distance, CallbackInfo ci) {
        String[] above = NametagLines.above(entity);
        double base = entity.isPlayerSleeping() ? y - 1.5D : y;
        for (int i = 0; i < above.length; i++)
            func_147906_a(entity, above[i], x, base + NametagLines.height(i + 1), z, 64);
    }

    /** The only text passSpecialRender writes itself is a sneaking player's name. */
    @Inject(
        method = "passSpecialRender",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/FontRenderer;drawString(Ljava/lang/String;III)I"))
    private void clientm$linesAboveSneaking(EntityLivingBase entity, double x, double y, double z, CallbackInfo ci) {
        NametagLines.drawSneaking(entity);
    }
}
