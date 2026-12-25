package com.clientm.mixins;

import net.minecraft.client.settings.KeyBinding;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.input.Hotkeys;

/** Remembers the order of hotbar keys and clicks; the game itself only counts them. */
@Mixin(KeyBinding.class)
public abstract class MixinKeyBinding_Hotkeys {

    @Inject(method = "onTick", at = @At("HEAD"))
    private static void clientm$pressed(int keyCode, CallbackInfo ci) {
        Hotkeys.pressed(keyCode);
    }

    @Inject(method = "setKeyBindState", at = @At("HEAD"))
    private static void clientm$letGo(int keyCode, boolean pressed, CallbackInfo ci) {
        if (!pressed) Hotkeys.released(keyCode);
    }

    @Inject(method = "unPressAllKeys", at = @At("HEAD"))
    private static void clientm$released(CallbackInfo ci) {
        Hotkeys.clear();
    }
}
