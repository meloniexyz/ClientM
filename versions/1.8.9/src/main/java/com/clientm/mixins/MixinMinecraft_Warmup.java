package com.clientm.mixins;

import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.render.ClassWarmup;

/** Gives {@link ClassWarmup} its time. */
@Mixin(Minecraft.class)
public abstract class MixinMinecraft_Warmup {

    @Inject(method = "runGameLoop", at = @At("HEAD"))
    private void clientm$classes(CallbackInfo ci) {
        ClassWarmup.frame();
    }
}
