package com.clientm.mixins;

import net.minecraft.util.MouseHelper;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.input.RawMouse;
import com.clientm.module.impl.RawMouseModule;

/** Raw Mouse Input: replaces the movement the game just read with what the mouse itself measured. */
@Mixin(MouseHelper.class)
public abstract class MixinMouseHelper_RawMouse {

    @Shadow
    public int deltaX;
    @Shadow
    public int deltaY;

    @Inject(method = "mouseXYChange", at = @At("RETURN"))
    private void clientm$raw(CallbackInfo ci) {
        RawMouse raw = RawMouseModule.read(deltaX, deltaY);
        if (raw == null) return;
        deltaX = raw.x;
        deltaY = raw.y;
    }
}
