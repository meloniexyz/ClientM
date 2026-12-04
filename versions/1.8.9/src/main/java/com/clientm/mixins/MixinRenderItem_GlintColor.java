package com.clientm.mixins;

import net.minecraft.client.renderer.entity.RenderItem;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.clientm.module.impl.GlintModule;

/** Glint colour on items (held, dropped, in inventories): the colour 1.8 passes to both glint passes. */
@Mixin(RenderItem.class)
public abstract class MixinRenderItem_GlintColor {

    @ModifyArg(
        method = "renderEffect",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/RenderItem;renderModel(Lnet/minecraft/client/resources/model/IBakedModel;I)V"),
        index = 1)
    private int clientm$tintGlint(int colour) {
        return GlintModule.itemColour(colour);
    }
}
