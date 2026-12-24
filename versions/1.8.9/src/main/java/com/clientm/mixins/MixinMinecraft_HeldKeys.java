package com.clientm.mixins;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;

import org.lwjgl.input.Keyboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Closing a screen: keyboard keys that are held down at that moment count as held, as in modern Minecraft, so you keep
 * walking or sneaking without pressing them again. They do not count as pressed, and mouse buttons are left alone.
 */
@Mixin(Minecraft.class)
public abstract class MixinMinecraft_HeldKeys {

    @Shadow
    public GameSettings gameSettings;

    /** Inside setIngameFocus, past its checks that the window is active and the game did not have the mouse yet. */
    @Inject(
        method = "setIngameFocus",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/util/MouseHelper;grabMouseCursor()V"))
    private void clientm$heldKeys(CallbackInfo ci) {
        for (KeyBinding key : gameSettings.keyBindings) {
            int code = key.getKeyCode();
            if (code > 0 && code < Keyboard.KEYBOARD_SIZE) KeyBinding.setKeyBindState(code, Keyboard.isKeyDown(code));
        }
    }
}
