package com.clientm.mixins;

import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.module.impl.HitFixModule;

/**
 * Runs Hit Fix right before the game loop puts the finished frame on screen. Only there, not on every
 * {@code func_147120_f}: the loading screen calls that too, in the middle of a world change. Packets handled at that
 * point (the next respawn of a dimension swap, then the chunks) went to a newer world than the one the change then
 * finished with, so the arena stayed empty and its signs gave "Unable to locate sign at".
 */
@Mixin(Minecraft.class)
public abstract class MixinMinecraft_HitFix {

    @Inject(
        method = "runGameLoop",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;func_147120_f()V"),
        require = 1)
    private void clientm$hitFix(CallbackInfo ci) {
        HitFixModule.frame();
    }
}
