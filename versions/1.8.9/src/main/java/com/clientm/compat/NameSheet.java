package com.clientm.compat;

import java.nio.ByteBuffer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * The picture Nametag Cache writes names into. Minecraft's own Framebuffer does nothing while framebuffers are switched
 * off, which OptiFine's Fast Render does; this one works as long as the graphics card has them.
 */
public final class NameSheet {

    private final int size;
    private final int framebuffer;
    public final int texture;
    /** What was drawn into before {@link #bind}. */
    private int before;

    public NameSheet(int size) {
        this.size = size;
        texture = GL11.glGenTextures();
        GlStateManager.bindTexture(texture);
        filter();
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_CLAMP);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_CLAMP);
        GL11.glTexImage2D(
            GL11.GL_TEXTURE_2D,
            0,
            GL11.GL_RGBA8,
            size,
            size,
            0,
            GL11.GL_RGBA,
            GL11.GL_UNSIGNED_BYTE,
            (ByteBuffer) null);
        before = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
        framebuffer = OpenGlHelper.glGenFramebuffers();
        OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, framebuffer);
        OpenGlHelper.glFramebufferTexture2D(
            OpenGlHelper.GL_FRAMEBUFFER,
            OpenGlHelper.GL_COLOR_ATTACHMENT0,
            GL11.GL_TEXTURE_2D,
            texture,
            0);
        int status = OpenGlHelper.glCheckFramebufferStatus(OpenGlHelper.GL_FRAMEBUFFER);
        OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, before);
        if (status != OpenGlHelper.GL_FRAMEBUFFER_COMPLETE) {
            delete();
            throw new IllegalStateException("name sheet not complete: " + status);
        }
    }

    /**
     * Sets the filter of the texture bound now, which must be this one. Needed before every use: vanilla sets the block
     * textures' filter on whatever texture is bound when it draws block cracks. On this sheet, which has no smaller
     * copies, that filter makes every name a white box.
     */
    public static void filter() {
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
    }

    /** Drawing goes into the sheet until {@link #release}. */
    public void bind() {
        before = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
        OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, framebuffer);
        GlStateManager.viewport(0, 0, size, size);
    }

    /** Empties the sheet, which must be bound. */
    public void clear() {
        GlStateManager.clearColor(0f, 0f, 0f, 0f);
        GlStateManager.clear(GL11.GL_COLOR_BUFFER_BIT);
    }

    /** Back to what was drawn into before; the world is drawn next, over the whole window. */
    public void release() {
        OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, before);
        Minecraft mc = Minecraft.getMinecraft();
        GlStateManager.viewport(0, 0, mc.displayWidth, mc.displayHeight);
    }

    public void delete() {
        OpenGlHelper.glDeleteFramebuffers(framebuffer);
        GlStateManager.deleteTexture(texture);
    }
}
