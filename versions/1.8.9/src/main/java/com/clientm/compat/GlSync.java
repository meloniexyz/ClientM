package com.clientm.compat;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

/**
 * 1.8.9: the GL state calls of ClientM's shared code land here (the build rewrites GL11.glEnable and friends). Each
 * call is made both ways: through GlStateManager, so its memory of the state stays true, and straight to OpenGL, so
 * the state really is what the code asked for even when that memory was already wrong (other code changed OpenGL
 * behind its back).
 */
public final class GlSync {

    private GlSync() {}

    public static void enable(int cap) {
        switch (cap) {
            case GL11.GL_BLEND: GlStateManager.enableBlend(); break;
            case GL11.GL_TEXTURE_2D: GlStateManager.enableTexture2D(); break;
            case GL11.GL_LIGHTING: GlStateManager.enableLighting(); break;
            case GL11.GL_CULL_FACE: GlStateManager.enableCull(); break;
            case GL11.GL_DEPTH_TEST: GlStateManager.enableDepth(); break;
            case GL11.GL_ALPHA_TEST: GlStateManager.enableAlpha(); break;
            case GL11.GL_FOG: GlStateManager.enableFog(); break;
            case GL11.GL_COLOR_MATERIAL: GlStateManager.enableColorMaterial(); break;
            case GL12.GL_RESCALE_NORMAL: GlStateManager.enableRescaleNormal(); break;
            default: break;
        }
        GL11.glEnable(cap);
    }

    public static void disable(int cap) {
        switch (cap) {
            case GL11.GL_BLEND: GlStateManager.disableBlend(); break;
            case GL11.GL_TEXTURE_2D: GlStateManager.disableTexture2D(); break;
            case GL11.GL_LIGHTING: GlStateManager.disableLighting(); break;
            case GL11.GL_CULL_FACE: GlStateManager.disableCull(); break;
            case GL11.GL_DEPTH_TEST: GlStateManager.disableDepth(); break;
            case GL11.GL_ALPHA_TEST: GlStateManager.disableAlpha(); break;
            case GL11.GL_FOG: GlStateManager.disableFog(); break;
            case GL11.GL_COLOR_MATERIAL: GlStateManager.disableColorMaterial(); break;
            case GL12.GL_RESCALE_NORMAL: GlStateManager.disableRescaleNormal(); break;
            default: break;
        }
        GL11.glDisable(cap);
    }

    public static void color(float r, float g, float b, float a) {
        GlStateManager.color(r, g, b, a);
        GL11.glColor4f(r, g, b, a);
    }

    public static void depthMask(boolean flag) {
        GlStateManager.depthMask(flag);
        GL11.glDepthMask(flag);
    }

    /** GL11.glBindTexture(target, id): only 2D textures are tracked by GlStateManager. */
    public static void bindTexture(int target, int id) {
        if (target == GL11.GL_TEXTURE_2D) GlStateManager.bindTexture(id);
        GL11.glBindTexture(target, id);
    }

    public static void blendFunc(int src, int dst) {
        GlStateManager.blendFunc(src, dst);
        GL11.glBlendFunc(src, dst);
    }

    public static void blendFuncSeparate(int src, int dst, int srcAlpha, int dstAlpha) {
        GlStateManager.tryBlendFuncSeparate(src, dst, srcAlpha, dstAlpha);
        OpenGlHelper.glBlendFunc(src, dst, srcAlpha, dstAlpha);
    }

    public static void alphaFunc(int func, float ref) {
        GlStateManager.alphaFunc(func, ref);
        GL11.glAlphaFunc(func, ref);
    }
}
