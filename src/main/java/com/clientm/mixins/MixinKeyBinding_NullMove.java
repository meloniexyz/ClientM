package com.clientm.mixins;

import net.minecraft.client.settings.KeyBinding;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.module.impl.NullMoveModule;

/** Null Move needs the order in which the movement keys were pressed, also within one tick. */
@Mixin(KeyBinding.class)
public abstract class MixinKeyBinding_NullMove {

    @Inject(method = "setKeyBindState", at = @At("HEAD"))
    private static void clientm$keyChanged(int keyCode, boolean pressed, CallbackInfo ci) {
        NullMoveModule.keyChanged(keyCode, pressed);
    }
}
