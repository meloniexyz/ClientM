package com.clientm.mixins;

import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.render.LightBudget;

/** Starts each frame's light time; see {@link LightBudget}. */
@Mixin(Minecraft.class)
public abstract class MixinMinecraft_LightBudget {

    @Inject(method = "runGameLoop", at = @At("HEAD"))
    private void clientm$light(CallbackInfo ci) {
        LightBudget.frame();
    }
}
