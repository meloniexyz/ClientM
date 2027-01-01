package com.clientm.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.shader.Framebuffer;

import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL11;

import com.clientm.ClientM;
import com.clientm.module.Module;
import com.clientm.module.impl.SaturationModule;

/**
 * Shorter end of frame, as on 1.7.10. Minecraft draws the game into an off-screen image (its framebuffer) and then
 * draws that image over the whole window, which costs the graphics card a full-screen read and write. In a world the
 * game is drawn straight into the window instead: for the length of the frame, the framebuffer's OpenGL number is 0,
 * which is the window, so everything that binds "Minecraft's framebuffer" draws there.
 *
 * Not used with a shader pack, a screen shader (spectating a mob), motion blur or Color Saturation (all read the
 * framebuffer's image), nor without focus. CLIENTM_GL_DIRECT=0 turns it off; "always" uses it without focus too.
 */
public final class GlFastFrame {

    private static final boolean OFF = "0".equals(System.getenv("CLIENTM_GL_DIRECT"))
        || "0".equals(System.getenv("CLIENTM_GL_FAST"));
    private static final boolean UNFOCUSED_TOO = "always".equals(System.getenv("CLIENTM_GL_DIRECT"));

    private static Module motionBlur;
    /** The framebuffer's own number while 0 stands in for it, else 0. */
    private static int realId;
    /** From the start of a frame drawn into the window until its copy is left out. */
    private static boolean direct;
    private static boolean hold, used;

    private GlFastFrame() {}

    private static boolean inWorld(Minecraft mc) {
        return mc.theWorld != null && mc.thePlayer != null && !mc.skipRenderWorld;
    }

    /** Right before the game binds its framebuffer for the frame. */
    public static void frameStart(Minecraft mc) {
        Framebuffer fb = mc.getFramebuffer();
        if (realId > 0 && fb != null) fb.framebufferObject = realId; // a frame that ended in an exception
        realId = 0;
        direct = false;
        if (OFF || hold
            || fb == null
            || fb.framebufferObject <= 0
            || fb.framebufferWidth != mc.displayWidth
            || fb.framebufferHeight != mc.displayHeight
            || fb.isStencilEnabled()
            || !inWorld(mc)
            || !OpenGlHelper.isFramebufferEnabled()
            || !(UNFOCUSED_TOO || Display.isActive())
            || mc.entityRenderer.isShaderActive()
            || motionBlur()
            || SaturationModule.active()
            || ScreenPass.shaderPack()) return;
        realId = fb.framebufferObject;
        fb.framebufferObject = 0;
        direct = true;
        if (!used) {
            used = true;
            ClientM.LOG.info("OpenGL: drawing straight into the window");
        }
    }

    /** When the game is drawn: gives the framebuffer its number back, before anything can resize or delete it. */
    public static void drawn(Minecraft mc) {
        if (!direct) return;
        mc.getFramebuffer().framebufferObject = realId;
        realId = 0;
        // direct stays set: skipCopy still has to know.
    }

    /**
     * In place of Minecraft's copy of the framebuffer to the window. True when the frame is in the window already;
     * the OpenGL state the copy leaves behind is set all the same.
     */
    public static boolean skipCopy(Framebuffer fb, int width, int height) {
        if (!direct || realId > 0 || fb != Minecraft.getMinecraft().getFramebuffer()) return false;
        direct = false;
        GlStateManager.disableDepth();
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.loadIdentity();
        GlStateManager.ortho(0.0D, width, height, 0.0D, 1000.0D, 3000.0D);
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.loadIdentity();
        GlStateManager.translate(0.0F, 0.0F, -2000.0F);
        GlStateManager.viewport(0, 0, width, height);
        GlStateManager.enableTexture2D();
        GlStateManager.disableLighting();
        GlStateManager.disableAlpha();
        GlStateManager.disableBlend();
        GlStateManager.enableColorMaterial();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.bindTexture(0);
        GlStateManager.depthMask(true);
        GlStateManager.colorMask(true, true, true, true);
        return true;
    }

    /** Before a screenshot, which reads Minecraft's framebuffer: draws the frame once more, into it. */
    public static void drawForScreenshot(Framebuffer buffer) {
        Minecraft mc = Minecraft.getMinecraft();
        if (!used || hold || buffer == null || buffer != mc.getFramebuffer() || !inWorld(mc)) return;
        hold = true;
        // Taken in the middle of a frame, the framebuffer's number stands for the window right now.
        int during = buffer.framebufferObject;
        if (realId > 0) buffer.framebufferObject = realId;
        try {
            buffer.bindFramebuffer(true);
            mc.entityRenderer.updateCameraAndRender(1f, System.nanoTime());
        } catch (Throwable t) {
            ClientM.LOG.warn("Could not draw the frame again for a screenshot", t);
        } finally {
            // Vanilla's read uses the texture, so the number may already stand for the window again.
            buffer.framebufferObject = during;
            if (realId > 0) buffer.bindFramebuffer(true);
            else buffer.unbindFramebuffer();
            hold = false;
        }
    }

    private static boolean motionBlur() {
        if (motionBlur == null) {
            for (Module m : ClientM.modules.all()) if (m.id.equals("motionblur")) motionBlur = m;
            if (motionBlur == null) return false;
        }
        return motionBlur.enabled;
    }
}
