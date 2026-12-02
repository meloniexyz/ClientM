package com.kangetsulyrics.port;

import org.lwjgl.opengl.GL11;

/** 1.8.9 GlStateManager calls used by the mod, mapped to plain GL11 on 1.7.10. */
public final class GlStateManager {

    private GlStateManager() {}

    public static void pushMatrix() { GL11.glPushMatrix(); }
    public static void popMatrix() { GL11.glPopMatrix(); }
    public static void translate(float x, float y, float z) { GL11.glTranslatef(x, y, z); }
    public static void translate(double x, double y, double z) { GL11.glTranslated(x, y, z); }
    public static void scale(float x, float y, float z) { GL11.glScalef(x, y, z); }
    public static void scale(double x, double y, double z) { GL11.glScaled(x, y, z); }
    public static void color(float r, float g, float b, float a) { GL11.glColor4f(r, g, b, a); }
    public static void color(float r, float g, float b) { GL11.glColor4f(r, g, b, 1.0F); }
    public static void enableTexture2D() { GL11.glEnable(GL11.GL_TEXTURE_2D); }
    public static void disableTexture2D() { GL11.glDisable(GL11.GL_TEXTURE_2D); }
    public static void enableBlend() { GL11.glEnable(GL11.GL_BLEND); }
    public static void disableBlend() { GL11.glDisable(GL11.GL_BLEND); }
    public static void blendFunc(int src, int dst) { GL11.glBlendFunc(src, dst); }
    public static void blendFunc(int src, int dst, int srcA, int dstA) { net.minecraft.client.renderer.OpenGlHelper.glBlendFunc(src, dst, srcA, dstA); }
    public static void enableAlpha() { GL11.glEnable(GL11.GL_ALPHA_TEST); }
    public static void disableAlpha() { GL11.glDisable(GL11.GL_ALPHA_TEST); }
    public static void alphaFunc(int func, float ref) { GL11.glAlphaFunc(func, ref); }
    public static void enableCull() { GL11.glEnable(GL11.GL_CULL_FACE); }
    public static void disableCull() { GL11.glDisable(GL11.GL_CULL_FACE); }
    public static void enableDepth() { GL11.glEnable(GL11.GL_DEPTH_TEST); }
    public static void disableDepth() { GL11.glDisable(GL11.GL_DEPTH_TEST); }
    public static void depthMask(boolean flag) { GL11.glDepthMask(flag); }
    public static void enableFog() { GL11.glEnable(GL11.GL_FOG); }
    public static void disableFog() { GL11.glDisable(GL11.GL_FOG); }
    public static void enableLighting() { GL11.glEnable(GL11.GL_LIGHTING); }
    public static void disableLighting() { GL11.glDisable(GL11.GL_LIGHTING); }
    public static void shadeModel(int mode) { GL11.glShadeModel(mode); }
    public static void bindTexture(int id) { GL11.glBindTexture(GL11.GL_TEXTURE_2D, id); }
}
