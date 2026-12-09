package com.clientm.mixins;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiButton;

import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.clientm.gui.MenuTheme;

/**
 * Draws every ordinary button (Minecraft's and most mods') as the launcher's square raised button in the theme's
 * colours, in place of the stone picture. Buttons that draw themselves entirely are left as they are.
 */
@Mixin(GuiButton.class)
public abstract class MixinGuiButton_Theme {

    @Shadow
    public int width;
    @Shadow
    public int height;

    /** The left half of the stone picture: the whole themed body is drawn here. */
    @Redirect(
        method = "drawButton",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiButton;drawTexturedModalRect(IIIIII)V",
            ordinal = 0),
        require = 0)
    private void clientm$body(GuiButton self, int x, int y, int u, int v, int w, int h) {
        MenuTheme.button(x, y, this.width, this.height, (v - 46) / 20);
        GL11.glColor4f(1f, 1f, 1f, 1f);
    }

    /** The right half: already drawn. */
    @Redirect(
        method = "drawButton",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiButton;drawTexturedModalRect(IIIIII)V",
            ordinal = 1),
        require = 0)
    private void clientm$bodyRight(GuiButton self, int x, int y, int u, int v, int w, int h) {}

    @Redirect(
        method = "drawButton",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiButton;drawCenteredString(Lnet/minecraft/client/gui/FontRenderer;Ljava/lang/String;III)V"),
        require = 0)
    private void clientm$label(GuiButton self, FontRenderer font, String text, int x, int y, int colour) {
        // Vanilla's three colours stand for the three states; any other is a colour a mod asked for
        if (colour == 16777120) MenuTheme.label(font, text, x, y, 2);
        else if (colour == 10526880) MenuTheme.label(font, text, x, y, 0);
        else if (colour == 14737632) MenuTheme.label(font, text, x, y, 1);
        else font.drawStringWithShadow(text, x - font.getStringWidth(text) / 2, y, colour);
    }
}
