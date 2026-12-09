package com.clientm.gui;

import java.awt.image.BufferedImage;

import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.DynamicTexture;

import org.lwjgl.opengl.GL11;

/**
 * A soft round glow: one small picture of light fading out from its middle, made once, then stretched to any size
 * and tinted. Each glow is a single textured quad.
 */
public final class Glow {

    private static final int SIZE = 64;
    private static int textureId = -1;

    private Glow() {}

    private static int texture() {
        if (textureId >= 0) return textureId;
        BufferedImage img = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        float mid = (SIZE - 1) / 2f;
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                float d = (float) Math.sqrt((x - mid) * (x - mid) + (y - mid) * (y - mid)) / mid;
                // Bright in the middle, fading smoothly to nothing at the rim (no visible edge)
                float a = d >= 1 ? 0 : (1 - d) * (1 - d) * (3 - 2 * (1 - d));
                img.setRGB(x, y, Math.round(a * 255) << 24 | 0xFFFFFF);
            }
        }
        textureId = new DynamicTexture(img).getGlTextureId();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, textureId);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        return textureId;
    }

    /**
     * @param cx,cy the middle, in GUI units
     * @param rx,ry how far it reaches sideways and up/down
     * @param rgb   its colour
     * @param alpha how strong it is in the middle, 0-1
     */
    public static void draw(float cx, float cy, float rx, float ry, int rgb, float alpha) {
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        OpenGlHelper.glBlendFunc(770, 771, 1, 0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture());

        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        t.setColorRGBA_F((rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f, alpha);
        t.addVertexWithUV(cx - rx, cy + ry, 0, 0, 1);
        t.addVertexWithUV(cx + rx, cy + ry, 0, 1, 1);
        t.addVertexWithUV(cx + rx, cy - ry, 0, 1, 0);
        t.addVertexWithUV(cx - rx, cy - ry, 0, 0, 0);
        t.draw();

        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glColor4f(1f, 1f, 1f, 1f);
    }
}
