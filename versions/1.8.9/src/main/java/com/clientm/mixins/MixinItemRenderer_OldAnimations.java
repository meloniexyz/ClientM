package com.clientm.mixins;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.ItemRenderer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.Shadow;

import com.clientm.module.impl.OldAnimationsModule;
import com.clientm.render.OldItemTransforms;

/** 1.7 Animations, the player's own hand: block hitting, item position, bow, and the item switch animation. */
@Mixin(ItemRenderer.class)
public abstract class MixinItemRenderer_OldAnimations {

    @Shadow
    @Final
    private Minecraft mc;
    @Shadow
    private ItemStack itemToRender;
    @Shadow
    private float equippedProgress;
    @Shadow
    private float prevEquippedProgress;
    @Shadow
    private int equippedItemSlot;

    private float clientm$partialTicks;

    @Inject(method = "renderItemInFirstPerson", at = @At("HEAD"))
    private void clientm$handStart(float partialTicks, CallbackInfo ci) {
        clientm$partialTicks = partialTicks;
        OldItemTransforms.hand(true);
    }

    @Inject(method = "renderItemInFirstPerson", at = @At("RETURN"))
    private void clientm$handEnd(float partialTicks, CallbackInfo ci) {
        OldItemTransforms.hand(false);
    }

    /** 1.8 draws an item in use with a swing of 0; 1.7 turns it by the arm's real swing (block hitting). */
    @ModifyArg(
        method = "renderItemInFirstPerson",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ItemRenderer;transformFirstPersonItem(FF)V"),
        index = 1)
    private float clientm$swingWhileUsing(float swing) {
        return OldAnimationsModule.blockHit() ? mc.thePlayer.getSwingProgress(clientm$partialTicks) : swing;
    }

    /** Drawing a bow, with 1.7's numbers: the stretch follows the bow's own direction. */
    @Inject(method = "doBowTransformations", at = @At("HEAD"), cancellable = true)
    private void clientm$bow(float partialTicks, AbstractClientPlayer player, CallbackInfo ci) {
        if (!OldAnimationsModule.firstPerson()) return;
        ci.cancel();
        GlStateManager.rotate(-18, 0, 0, 1);
        GlStateManager.rotate(-12, 0, 1, 0);
        GlStateManager.rotate(-8, 1, 0, 0);
        GlStateManager.translate(-0.9f, 0.2f, 0);
        float used = itemToRender.getMaxItemUseDuration() - (player.getItemInUseCount() - partialTicks + 1);
        float pull = used / 20;
        pull = Math.min((pull * pull + pull * 2) / 3, 1);
        if (pull > 0.1f) {
            GlStateManager.translate(0, MathHelper.sin((used - 0.1f) * 1.3f) * 0.01f * (pull - 0.1f), 0);
        }
        GlStateManager.translate(0, 0, pull * 0.1f);
        GlStateManager.rotate(-335, 0, 0, 1);
        GlStateManager.rotate(-50, 0, 1, 0);
        GlStateManager.translate(0, 0.5f, 0);
        GlStateManager.scale(1, 1, 1 + pull * 0.2f);
        GlStateManager.translate(0, -0.5f, 0);
        GlStateManager.rotate(50, 0, 1, 0);
        GlStateManager.rotate(335, 0, 0, 1);
    }

    /**
     * When the hand dips to change its item. 1.8 dips whenever the stack differs in any way, for example in its count;
     * 1.7 only for another slot, item or damage value.
     */
    @Inject(method = "updateEquippedItem", at = @At("HEAD"), cancellable = true)
    private void clientm$itemSwitch(CallbackInfo ci) {
        if (!OldAnimationsModule.itemSwitch() || mc.thePlayer == null) return;
        ci.cancel();
        prevEquippedProgress = equippedProgress;
        int slot = mc.thePlayer.inventory.currentItem;
        ItemStack held = mc.thePlayer.inventory.getCurrentItem();
        boolean same = held == itemToRender && (held == null || slot == equippedItemSlot);
        if (held != null && itemToRender != null
            && held != itemToRender
            && held.getItem() == itemToRender.getItem()
            && held.getItemDamage() == itemToRender.getItemDamage()) {
            itemToRender = held;
            same = true;
        }
        equippedProgress += MathHelper.clamp_float((same ? 1 : 0) - equippedProgress, -0.4f, 0.4f);
        if (equippedProgress < 0.1f) {
            itemToRender = held;
            equippedItemSlot = slot;
        }
    }
}
