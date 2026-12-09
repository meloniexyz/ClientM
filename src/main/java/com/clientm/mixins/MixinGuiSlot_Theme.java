package com.clientm.mixins;

import net.minecraft.client.gui.GuiSlot;
import net.minecraft.client.renderer.Tessellator;

import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.gui.MenuTheme;

/**
 * Scrolling lists (worlds, servers, resource packs, key bindings, mod lists): the dirt inside the list and the dirt
 * bands above and below it become the theme's background, the inside sunk a little.
 */
@Mixin(GuiSlot.class)
public abstract class MixinGuiSlot_Theme {

    @Shadow
    public int width;
    @Shadow
    public int height;
    @Shadow
    public int top;
    @Shadow
    public int bottom;
    @Shadow
    public int left;
    @Shadow
    public int right;

    @Inject(method = "drawContainerBackground", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void clientm$well(Tessellator tessellator, CallbackInfo ci) {
        MenuTheme.backdrop(this.left, this.top, this.right, this.bottom, this.height);
        MenuTheme.listWell(this.left, this.top, this.right, this.bottom);
        GL11.glColor4f(1f, 1f, 1f, 1f);
        ci.cancel();
    }

    @Inject(method = "overlayBackground", at = @At("HEAD"), cancellable = true, require = 0)
    private void clientm$bands(int from, int to, int alphaTop, int alphaBottom, CallbackInfo ci) {
        MenuTheme.backdrop(this.left, from, this.left + this.width, to, this.height);
        GL11.glColor4f(1f, 1f, 1f, 1f);
        ci.cancel();
    }
}
