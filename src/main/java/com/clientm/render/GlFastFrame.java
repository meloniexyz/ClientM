package com.clientm.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.shader.Framebuffer;

import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL11;

import com.clientm.ClientM;
import com.clientm.module.Module;

/**
 * Shorter end of frame on OpenGL. Minecraft draws the game into an off-screen image (its framebuffer) and then draws
 * that image over the whole window, which costs the graphics card a full-screen read and write. In a world the game is
 * drawn straight into the window instead: for the length of the frame, the framebuffer's OpenGL number is 0, which is
 * the window, so everything that binds "Minecraft's framebuffer" draws there.
 *
 * Also left out in a world: the clear of the window the frame starts with and the overlay setup it ends with (for a
 * Twitch stream indicator), whose results are never seen, and the flush right before the swap, which flushes itself.
 *
 * Not used with a shader pack, motion blur or Color Saturation (all read the framebuffer's image), nor without focus.
 * CLIENTM_GL_FAST=0
 * turns all of it off; CLIENTM_GL_DIRECT=0 only the drawing into the window.
 */
public final class GlFastFrame {

    private static final boolean OFF = "0".equals(System.getenv("CLIENTM_GL_FAST"));
    /** For benchmarks in the background: CLIENTM_GL_DIRECT=always. */
    private static final boolean UNFOCUSED_TOO = "always".equals(System.getenv("CLIENTM_GL_DIRECT"));
    private static final boolean DIRECT_OFF = "0".equals(System.getenv("CLIENTM_GL_DIRECT"));

    private static Boolean openGl;
    private static Module motionBlur;
    private static int realId;
    private static boolean direct, hold, logged;

    private GlFastFrame() {}

    /** True when Angelica draws with plain OpenGL: not on ClientM's Vulkan or Angelica's SDL renderer. */
    public static boolean openGl() {
        if (openGl == null) {
            try {
                Object backend = Class.forName("com.gtnewhorizons.angelica.glsm.backend.BackendManager")
                    .getField("RENDER_BACKEND")
                    .get(null);
                if (backend == null) return false;
                openGl = backend.getClass()
                    .getSimpleName()
                    .endsWith("GLRenderBackend");
            } catch (Throwable t) {
                openGl = false;
            }
        }
        return openGl;
    }

    /** Whether this frame's wasted steps may be left out. */
    public static boolean inWorld() {
        Minecraft mc = Minecraft.getMinecraft();
        return !OFF && mc.theWorld != null && mc.thePlayer != null && !mc.skipRenderWorld && openGl();
    }

    /** Right before the game binds its framebuffer for the frame. */
    public static void frameStart(Minecraft mc) {
        ThreadSwap.waitDone();
        if (!coresKept && !OFF && mc.theWorld != null && openGl()) keepCores();
        restore(mc); // a frame that ended in an exception
        Framebuffer fb = mc.getFramebuffer();
        if (hold || DIRECT_OFF
            || fb == null
            || fb.framebufferObject <= 0
            || fb.framebufferWidth != mc.displayWidth
            || fb.framebufferHeight != mc.displayHeight
            || !inWorld()
            || !OpenGlHelper.isFramebufferEnabled()
            || !(UNFOCUSED_TOO || Display.isActive())
            || motionBlur()
            || com.clientm.module.impl.SaturationModule.active()
            || shaderPack()) return;
        realId = fb.framebufferObject;
        fb.framebufferObject = 0;
        direct = true;
        if (!logged) {
            logged = true;
            ClientM.LOG.info("OpenGL: drawing straight into the window");
        }
    }

    /** When the game is drawn: gives the framebuffer its number back, before anything can resize or delete it. */
    public static void drawn(Minecraft mc) {
        if (!direct) return;
        mc.getFramebuffer().framebufferObject = realId;
        realId = 0;
        // direct stays set: frameCopied still has to know.
    }

    private static void restore(Minecraft mc) {
        if (realId > 0 && mc.getFramebuffer() != null) mc.getFramebuffer().framebufferObject = realId;
        realId = 0;
        direct = false;
    }

    /**
     * In place of Minecraft's copy of the framebuffer to the window. True when the frame is in the window already;
     * the OpenGL state the copy leaves behind is set all the same.
     */
    public static boolean skipCopy(int width, int height) {
        if (!direct) return false;
        direct = false;
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glLoadIdentity();
        GL11.glOrtho(0.0D, width, height, 0.0D, 1000.0D, 3000.0D);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glLoadIdentity();
        GL11.glTranslatef(0.0F, 0.0F, -2000.0F);
        GL11.glViewport(0, 0, width, height);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glEnable(GL11.GL_COLOR_MATERIAL);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
        GL11.glDepthMask(true);
        GL11.glColorMask(true, true, true, true);
        return true;
    }

    /**
     * Before a screenshot, which reads Minecraft's framebuffer: draws the frame once more, into it.
     */
    public static void drawForScreenshot(Framebuffer buffer) {
        Minecraft mc = Minecraft.getMinecraft();
        if (!logged || buffer == null || buffer != mc.getFramebuffer() || !inWorld()) return;
        hold = true;
        // Taken in the middle of a frame, the framebuffer's number stands for the window right now.
        int during = buffer.framebufferObject;
        if (realId > 0) buffer.framebufferObject = realId;
        try {
            buffer.bindFramebuffer(true);
            mc.entityRenderer.updateCameraAndRender(1f);
        } catch (Throwable t) {
            ClientM.LOG.warn("Could not draw the frame again for a screenshot", t);
        } finally {
            buffer.framebufferObject = during;
            if (realId > 0) buffer.bindFramebuffer(true);
            else buffer.unbindFramebuffer();
            hold = false;
        }
    }

    private static boolean coresKept;

    /** The game thread on cores that share a cache, as on Vulkan. */
    private static void keepCores() {
        coresKept = true;
        try {
            Class.forName("com.clientm.vulkan.GameCores")
                .getMethod("keepThisThread")
                .invoke(null);
        } catch (Throwable t) {
            ClientM.LOG.warn("Could not choose processor cores: {}", t.toString());
        }
    }

    private static boolean motionBlur() {
        if (motionBlur == null) {
            for (Module m : ClientM.modules.all()) if (m.id.equals("motionblur")) motionBlur = m;
            if (motionBlur == null) return false;
        }
        return motionBlur.enabled;
    }

    private static java.lang.invoke.MethodHandle shaderPack;
    private static boolean shaderPackLooked;
    private static volatile boolean shaderPackOn;

    public static boolean shaderPack() {
        if (!shaderPackLooked) {
            shaderPackLooked = true;
            try {
                shaderPack = java.lang.invoke.MethodHandles.publicLookup()
                    .findStatic(
                        Class.forName("com.clientm.vulkan.VulkanGate"),
                        "shaderPackSelected",
                        java.lang.invoke.MethodType.methodType(boolean.class));
                askShaderPack();
                // It reads a file's date: on a busy disk even that can take a while, so never on the game's thread.
                Thread t = new Thread(() -> {
                    while (true) {
                        try {
                            Thread.sleep(500);
                        } catch (InterruptedException e) {
                            return;
                        }
                        askShaderPack();
                    }
                }, "ClientM shader pack check");
                t.setDaemon(true);
                t.start();
            } catch (Throwable t) {
                shaderPackOn = true; // cannot tell: leave the frame alone
            }
        }
        return shaderPackOn;
    }

    private static void askShaderPack() {
        try {
            shaderPackOn = (boolean) shaderPack.invokeExact();
        } catch (Throwable t) {
            shaderPackOn = true;
        }
    }
}
