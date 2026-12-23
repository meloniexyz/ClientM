package com.clientm.mixins;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.clientm.input.Hotkeys;

/** Hotbar keys and clicks take effect in the order they were pressed, also within one tick. */
@Mixin(Minecraft.class)
public abstract class MixinMinecraft_Hotkeys {

    @Redirect(
        method = "runTick",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/settings/KeyBinding;isPressed()Z"))
    private boolean clientm$isPressed(KeyBinding key) {
        return Hotkeys.isPressed(key);
    }
}
