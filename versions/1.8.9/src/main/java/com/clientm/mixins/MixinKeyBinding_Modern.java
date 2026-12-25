package com.clientm.mixins;

import java.util.List;

import net.minecraft.client.settings.KeyBinding;
import net.minecraft.util.IntHashMap;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Keys as in modern Minecraft: a key bound to several actions triggers all of them (1.8 keeps one action per key and
 * drops the rest). See also MixinMinecraft_HeldKeys. On 1.7.10 Hodgepodge does both.
 */
@Mixin(KeyBinding.class)
public abstract class MixinKeyBinding_Modern {

    @Shadow
    @Final
    private static List<KeyBinding> keybindArray;
    @Shadow
    @Final
    private static IntHashMap<KeyBinding> hash;
    @Shadow
    private int keyCode;
    @Shadow
    private boolean pressed;
    @Shadow
    private int pressTime;

    /** The game has counted the press for the one action it knows; the others on this key follow. */
    @Inject(method = "onTick", at = @At("RETURN"))
    private static void clientm$pressOthers(int code, CallbackInfo ci) {
        if (code == 0) return;
        Object done = hash.lookup(code);
        for (int i = 0; i < keybindArray.size(); i++) {
            Object key = keybindArray.get(i);
            if (key != done && ((MixinKeyBinding_Modern) key).keyCode == code) ((MixinKeyBinding_Modern) key).pressTime++;
        }
    }

    @Inject(method = "setKeyBindState", at = @At("RETURN"))
    private static void clientm$holdOthers(int code, boolean down, CallbackInfo ci) {
        if (code == 0) return;
        Object done = hash.lookup(code);
        for (int i = 0; i < keybindArray.size(); i++) {
            Object key = keybindArray.get(i);
            if (key != done && ((MixinKeyBinding_Modern) key).keyCode == code) ((MixinKeyBinding_Modern) key).pressed = down;
        }
    }
}
