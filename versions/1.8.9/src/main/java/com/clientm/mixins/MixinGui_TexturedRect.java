package com.clientm.mixins;

import net.minecraft.client.gui.Gui;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.module.impl.TexturedBackgroundsModule;

/** Lets the Textured Backgrounds module keep texturing on for Gui.drawRect's quad (after vanilla switched it off). */
@Mixin(Gui.class)
public abstract class MixinGui_TexturedRect {

    @Inject(
        method = "drawRect",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/WorldRenderer;begin(ILnet/minecraft/client/renderer/vertex/VertexFormat;)V"))
    private static void clientm$beginTexturedRect(int left, int top, int right, int bottom, int color, CallbackInfo ci) {
        TexturedBackgroundsModule.begin();
    }

    @Inject(method = "drawRect", at = @At("RETURN"))
    private static void clientm$endTexturedRect(int left, int top, int right, int bottom, int color, CallbackInfo ci) {
        TexturedBackgroundsModule.end();
    }
}
