package com.clientm.mixins;

import net.minecraft.client.renderer.entity.layers.LayerArmorBase;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.clientm.module.impl.OldAnimationsModule;

/** 1.7 Animations: the hit flash also covers worn armour. */
@Mixin(LayerArmorBase.class)
public abstract class MixinLayerArmorBase_OldAnimations {

    @Inject(method = "shouldCombineTextures", at = @At("HEAD"), cancellable = true)
    private void clientm$flashArmour(CallbackInfoReturnable<Boolean> cir) {
        if (OldAnimationsModule.redArmour()) cir.setReturnValue(true);
    }
}
