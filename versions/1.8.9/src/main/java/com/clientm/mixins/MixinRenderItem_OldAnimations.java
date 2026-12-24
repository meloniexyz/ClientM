package com.clientm.mixins;

import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.resources.model.IBakedModel;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.render.OldItemTransforms;

/** 1.7 Animations: swaps a held item's own position for 1.7's. Around the whole method, so OptiFine's version fits too. */
@Mixin(RenderItem.class)
public abstract class MixinRenderItem_OldAnimations {

    @Inject(method = "renderItemModelTransform", at = @At("HEAD"))
    private void clientm$oldPosition(ItemStack stack, IBakedModel model, ItemCameraTransforms.TransformType type,
        CallbackInfo ci) {
        OldItemTransforms.begin(stack, model, type);
    }

    @Inject(method = "renderItemModelTransform", at = @At("RETURN"))
    private void clientm$oldPositionEnd(ItemStack stack, IBakedModel model, ItemCameraTransforms.TransformType type,
        CallbackInfo ci) {
        OldItemTransforms.end();
    }
}
