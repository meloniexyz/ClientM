package com.clientm.mixins;

import net.minecraft.client.gui.GuiScreen;

import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.gui.MenuTheme;

/** Replaces the dirt background behind every menu (outside a world) with the theme's background. */
@Mixin(GuiScreen.class)
public abstract class MixinGuiScreen_Theme {

    @Shadow
    public int width;
    @Shadow
    public int height;

    @Inject(method = "drawBackground", at = @At("HEAD"), cancellable = true, require = 0)
    private void clientm$backdrop(int tint, CallbackInfo ci) {
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_FOG);
        MenuTheme.backdrop(0, 0, this.width, this.height, this.height);
        GL11.glColor4f(1f, 1f, 1f, 1f);
        ci.cancel();
    }
}
