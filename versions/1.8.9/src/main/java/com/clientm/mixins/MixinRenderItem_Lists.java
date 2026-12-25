package com.clientm.mixins;

import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.resources.model.IBakedModel;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.render.ItemLists;

/** Fast Drawing: an item's faces come from {@link ItemLists} once they are recorded. */
@Mixin(RenderItem.class)
public abstract class MixinRenderItem_Lists implements ItemLists.Vanilla {

    @Shadow
    private void renderModel(IBakedModel model, int colour, ItemStack stack) {}

    @Inject(
        method = "renderModel(Lnet/minecraft/client/resources/model/IBakedModel;ILnet/minecraft/item/ItemStack;)V",
        at = @At("HEAD"),
        cancellable = true)
    private void clientm$fromList(IBakedModel model, int colour, ItemStack stack, CallbackInfo ci) {
        if (ItemLists.draw(model, colour, stack, this)) ci.cancel();
    }

    @Override
    public void clientm$drawModel(IBakedModel model, int colour, ItemStack stack) {
        renderModel(model, colour, stack);
    }
}
