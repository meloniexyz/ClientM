package com.clientm.mixins;

import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.entity.layers.LayerHeldItem;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.module.impl.OldAnimationsModule;
import com.clientm.render.OldItemTransforms;

/** 1.7 Animations: items held by players and mobs, and the plain stick 1.7 shows while a rod is cast. */
@Mixin(LayerHeldItem.class)
public abstract class MixinLayerHeldItem_OldAnimations {

    private static final ItemStack CLIENTM_STICK = new ItemStack(Items.stick);

    @Inject(method = "doRenderLayer", at = @At("HEAD"))
    private void clientm$start(EntityLivingBase entity, float a, float b, float c, float d, float e, float f, float g,
        CallbackInfo ci) {
        OldItemTransforms.holder(entity);
    }

    @Inject(method = "doRenderLayer", at = @At("RETURN"))
    private void clientm$end(EntityLivingBase entity, float a, float b, float c, float d, float e, float f, float g,
        CallbackInfo ci) {
        OldItemTransforms.holder(null);
    }

    @ModifyArg(
        method = "doRenderLayer",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/ItemRenderer;renderItem(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/renderer/block/model/ItemCameraTransforms$TransformType;)V"),
        index = 1)
    private ItemStack clientm$castRod(EntityLivingBase entity, ItemStack stack, ItemCameraTransforms.TransformType type) {
        boolean cast = entity instanceof EntityPlayer && ((EntityPlayer) entity).fishEntity != null;
        return cast && OldAnimationsModule.thirdPerson() ? CLIENTM_STICK : stack;
    }
}
