package com.clientm.mixins;

import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.Shadow;

import com.clientm.module.impl.OldAnimationsModule;

/** 1.7 Animations: swings 1.7 shows and 1.8 leaves out. Only the picture; the click itself goes on as in 1.8. */
@Mixin(Minecraft.class)
public abstract class MixinMinecraft_OldAnimations {

    @Shadow
    private int leftClickCounter;

    @Inject(method = "clickMouse", at = @At("HEAD"))
    private void clientm$missedClick(CallbackInfo ci) {
        OldAnimationsModule.onClick(leftClickCounter);
    }

    @Inject(method = "sendClickBlockToController", at = @At("HEAD"))
    private void clientm$punchWhileUsing(boolean leftClick, CallbackInfo ci) {
        if (leftClick) OldAnimationsModule.onAttackHeld(leftClickCounter);
    }
}
