package com.clientm.mixins;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.input.FreshAim;
import com.clientm.module.impl.HitFixModule;

/** Hit Fix v5 and v6: what the aim and the click counter are when a tick looks at your clicks. */
@Mixin(Minecraft.class)
public abstract class MixinMinecraft_Clicks {

    @Shadow
    private int leftClickCounter;

    @Inject(
        method = "runTick",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/EntityRenderer;getMouseOver(F)V"))
    private void clientm$freshAim(CallbackInfo ci) {
        FreshAim.apply();
    }

    /**
     * An open screen blocks attacking by setting the counter to 10000, and it stays that high for the rest of the tick
     * or the next one. The click that closes a screen never gets here, so a click after it is a new one. The click that
     * brings the game's window back does not close a screen: setIngameFocus blocks it after this, as before.
     */
    @Inject(
        method = "displayGuiScreen",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/Minecraft;setIngameFocus()V",
            shift = At.Shift.AFTER))
    private void clientm$screenClosed(GuiScreen screen, CallbackInfo ci) {
        if (HitFixModule.firstClick()) leftClickCounter = 0;
    }
}
