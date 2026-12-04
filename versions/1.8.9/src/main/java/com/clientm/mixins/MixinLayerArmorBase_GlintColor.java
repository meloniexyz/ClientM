package com.clientm.mixins;

import net.minecraft.client.renderer.entity.layers.LayerArmorBase;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.clientm.module.impl.GlintModule;

/** Glint colour on worn armour: the second colour call in renderGlint is the purple tint (the first is grey). */
@Mixin(LayerArmorBase.class)
public abstract class MixinLayerArmorBase_GlintColor {

    @Redirect(
        method = "renderGlint",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GlStateManager;color(FFFF)V", ordinal = 1))
    private void clientm$tintGlint(float red, float green, float blue, float alpha) {
        GlintModule.color(red, green, blue, alpha);
    }
}
