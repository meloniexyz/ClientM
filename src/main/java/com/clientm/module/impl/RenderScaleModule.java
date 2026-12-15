package com.clientm.module.impl;

import net.minecraft.client.Minecraft;
import net.minecraft.client.shader.Framebuffer;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import com.clientm.module.Category;
import com.clientm.module.Module;
import com.clientm.setting.IntSetting;

/**
 * Render scale: the 3D world (terrain, entities, particles, the hand) is drawn into a smaller image and stretched to
 * the screen; the HUD, chat and menus are still drawn at full resolution on top, so text stays sharp. Fewer pixels
 * means less work for the graphics card, which is what limits the frame rate on most PCs at high FPS.
 *
 * 100% is the normal picture (nothing extra is done). 0% draws the world as a single pixel: the slider goes all the
 * way down on request, every step changes the picture and the cost for real.
 */
public class RenderScaleModule extends Module {

    private static RenderScaleModule instance;

    private final IntSetting scale = add(new IntSetting("scale", "World resolution %", 100, 0, 100));

    /** CLIENTM_RENDER_SCALE (0-100) overrides the setting, for benchmarks. */
    private static final int FORCED = parse(System.getenv("CLIENTM_RENDER_SCALE"));

    private Framebuffer small;
    private boolean active;
    private int width, height;

    public RenderScaleModule() {
        super("renderscale", "Render Scale", Category.PERFORMANCE, true);
        instance = this;
    }

    @Override
    public String description() {
        return "Draws the world at a lower resolution (HUD stays sharp)";
    }

    @Override
    public void onDisable() {
        release();
    }

    /** For the Performance page of the video settings (com.clientm.vulkan.RenderScalePage, reached by name). */
    public static int getPercent() {
        RenderScaleModule m = instance;
        return m == null ? 100 : m.enabled ? m.scale.value : 100;
    }

    public static void setPercent(int value) {
        RenderScaleModule m = instance;
        if (m == null) return;
        m.scale.set(value);
        if (!m.enabled) m.setEnabled(true);
        if (com.clientm.ClientM.modules != null) com.clientm.ClientM.modules.save();
    }

    private int percent() {
        return FORCED >= 0 ? FORCED : scale.value;
    }

    /** The world's pixel size for a given screen size: at least 1, and never more than the screen. */
    private static int scaled(int full, int percent) {
        return Math.max(1, Math.min(full, Math.round(full * percent / 100f)));
    }

    /** Before the world is drawn: switches drawing to the smaller image. Returns false when it is not in use. */
    public static boolean beginWorld() {
        RenderScaleModule m = instance;
        if (m == null || !m.enabled) return false;
        Minecraft mc = Minecraft.getMinecraft();
        int p = m.percent();
        if (p >= 100 || mc.getFramebuffer() == null
            || !net.minecraft.client.renderer.OpenGlHelper.isFramebufferEnabled()) return false;
        int w = scaled(mc.displayWidth, p), h = scaled(mc.displayHeight, p);
        if (w >= mc.displayWidth && h >= mc.displayHeight) return false;
        try {
            if (m.small == null || m.small.framebufferWidth != w || m.small.framebufferHeight != h) {
                if (m.small == null) m.small = new Framebuffer(w, h, true);
                else m.small.createBindFramebuffer(w, h);
                // Stretching picks from the image with smoothing; below about a third, nearest-pixel looks less muddy.
                m.small.setFramebufferFilter(p >= 34 ? GL11.GL_LINEAR : GL11.GL_NEAREST);
            }
        } catch (Throwable t) {
            m.release();
            return false;
        }
        m.width = w;
        m.height = h;
        m.small.bindFramebuffer(true);
        m.active = true;
        return true;
    }

    /** renderWorld sets the viewport to the full window right before clearing; this puts it back to the small image. */
    public static void fixViewport() {
        RenderScaleModule m = instance;
        if (m != null && m.active) GL11.glViewport(0, 0, m.width, m.height);
    }

    /**
     * Called when any image is bound: while the world is being drawn small, binding the main image binds the small
     * one instead. Returns true when it did so.
     */
    public static boolean redirectBind(Framebuffer fb, boolean viewport) {
        RenderScaleModule m = instance;
        if (m == null || !m.active
            || fb == m.small
            || fb != Minecraft.getMinecraft()
                .getFramebuffer())
            return false;
        m.small.bindFramebuffer(viewport);
        return true;
    }

    /** The image the world is drawn into right now: the smaller one while it is in use, else the game's main image. */
    public static Framebuffer worldTarget() {
        RenderScaleModule m = instance;
        return m != null && m.active ? m.small
            : Minecraft.getMinecraft()
                .getFramebuffer();
    }

    /** After the world is drawn: stretches it onto the full-size image and goes back to drawing there. */
    public static void endWorld() {
        RenderScaleModule m = instance;
        if (m == null || !m.active) return;
        m.active = false;
        Minecraft mc = Minecraft.getMinecraft();
        Framebuffer main = mc.getFramebuffer();
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, m.small.framebufferObject);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, main.framebufferObject);
        // A blit, not a textured full-screen draw: measured on Vulkan, GTX 1660 SUPER at 1080p, the blit costs about
        // 55 us and the draw about 90 us. Either way it is a full-screen write, which is why lowering the scale only
        // pays off once the world's own pixels cost more than that (weaker graphics cards, higher resolutions).
        GL30.glBlitFramebuffer(
            0,
            0,
            m.width,
            m.height,
            0,
            0,
            mc.displayWidth,
            mc.displayHeight,
            GL11.GL_COLOR_BUFFER_BIT,
            m.percent() >= 34 ? GL11.GL_LINEAR : GL11.GL_NEAREST);
        main.bindFramebuffer(true);
        // The world's clear went to the small image: clear the full-size depth so the HUD's 3D items (hotbar) are
        // not hidden behind an old frame's depth.
        GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
    }

    private void release() {
        if (small != null) {
            try {
                small.deleteFramebuffer();
            } catch (Throwable ignored) {}
            small = null;
        }
        active = false;
    }

    private static int parse(String s) {
        if (s == null) return -1;
        try {
            return Math.max(0, Math.min(100, Integer.parseInt(s.trim())));
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
