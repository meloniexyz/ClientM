package com.clientm.mixins;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.clientm.module.impl.GlintModule;

/**
 * hasEffect is a client-side rendering question only, so answering "no" hides item glint everywhere (held, dropped,
 * in inventories and on worn armour, which also asks the stack). Redirecting the inner call makes no object per call.
 */
@Mixin(ItemStack.class)
public abstract class MixinItemStack_Glint {

    @Redirect(method = "hasEffect", at = @At(value = "INVOKE", target = "Lnet/minecraft/item/Item;hasEffect(Lnet/minecraft/item/ItemStack;)Z"))
    private boolean clientm$hideGlint(Item item, ItemStack stack) {
        return item.hasEffect(stack) && !GlintModule.hidden();
    }
}
