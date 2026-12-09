package com.clientm.mixins;

import net.minecraft.client.gui.GuiOptionSlider;

import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.clientm.gui.MenuTheme;

/** Draws the handle of an options slider as a block of the theme's accent colour. */
@Mixin(GuiOptionSlider.class)
public abstract class MixinGuiOptionSlider_Theme {

    @Redirect(
        method = "mouseDragged",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiOptionSlider;drawTexturedModalRect(IIIIII)V",
            ordinal = 0),
        require = 0)
    private void clientm$knob(GuiOptionSlider self, int x, int y, int u, int v, int w, int h) {
        MenuTheme.knob(x, y, 8, h);
        GL11.glColor4f(1f, 1f, 1f, 1f);
    }

    @Redirect(
        method = "mouseDragged",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiOptionSlider;drawTexturedModalRect(IIIIII)V",
            ordinal = 1),
        require = 0)
    private void clientm$knobRight(GuiOptionSlider self, int x, int y, int u, int v, int w, int h) {}
}
