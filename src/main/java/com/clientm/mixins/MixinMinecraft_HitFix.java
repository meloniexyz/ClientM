package com.clientm.mixins;

import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.module.impl.HitFixModule;

/** Runs Hit Fix right before the finished frame is put on screen (the buffer swap in updateDisplay). */
@Mixin(Minecraft.class)
public abstract class MixinMinecraft_HitFix {

    @Inject(method = "func_147120_f", at = @At("HEAD"))
    private void clientm$hitFix(CallbackInfo ci) {
        HitFixModule.frame();
    }
}
