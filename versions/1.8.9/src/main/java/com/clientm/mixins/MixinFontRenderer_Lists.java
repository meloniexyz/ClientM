package com.clientm.mixins;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.util.ResourceLocation;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.render.TextLists;

/** Fast Drawing: text goes to {@link TextLists}, which calls back here for what it has not recorded yet. */
@Mixin(FontRenderer.class)
public abstract class MixinFontRenderer_Lists implements TextLists.Font {

    @Shadow
    @Final
    protected ResourceLocation locationFontTexture;
    @Shadow
    protected float posX;
    @Shadow
    protected float posY;
    @Shadow
    private float red;
    /** Vanilla's names for these two are swapped: "blue" is what it passes as green. */
    @Shadow
    private float blue;
    @Shadow
    private float green;
    @Shadow
    private float alpha;
    @Shadow
    private boolean unicodeFlag;

    @Shadow(remap = false)
    protected abstract void bindTexture(ResourceLocation location);

    @Shadow
    private void renderStringAtPos(String text, boolean shadow) {}

    @Inject(method = "renderStringAtPos", at = @At("HEAD"), cancellable = true)
    private void clientm$fromList(String text, boolean shadow, CallbackInfo ci) {
        // Fonts of other mods may draw their letters differently every time.
        if (unicodeFlag || (Object) this.getClass() != FontRenderer.class) return;
        float width = TextLists.draw(this, text, shadow, posX, posY, red, blue, green, alpha);
        if (width != width) return;
        posX += width;
        ci.cancel();
    }

    @Override
    public void clientm$bindLetters() {
        bindTexture(locationFontTexture);
    }

    @Override
    public float clientm$draw(String text, boolean shadow) {
        float x = posX, y = posY;
        posX = posY = 0f;
        try {
            renderStringAtPos(text, shadow);
            return posX;
        } finally {
            posX = x;
            posY = y;
        }
    }

    @Inject(method = "onResourceManagerReload", at = @At("RETURN"))
    private void clientm$fontChanged(IResourceManager manager, CallbackInfo ci) {
        TextLists.clear();
    }
}
