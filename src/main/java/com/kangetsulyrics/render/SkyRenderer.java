package com.kangetsulyrics.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.Tessellator;

import org.lwjgl.opengl.GL11;

import com.kangetsulyrics.KangetsuLyrics;
import com.kangetsulyrics.LyricsSettings;
import com.kangetsulyrics.lyrics.LyricsDebug;
import com.kangetsulyrics.lyrics.LyricsService;

/**
 * Draws the sky animation (Negusify's flowing blurred cover, or the player's own colours) as Minecraft's sky.
 *
 * <p>
 * It runs at the end of the game's own sky pass, with depth testing off; the terrain drawn afterwards paints over
 * it, so it shows exactly where the sky shows. Two ways to hang it up there:
 * <ul>
 * <li><b>Fixed</b> fills the screen, centred on the crosshair, like the app's window: turning your head does not
 * move it.</li>
 * <li><b>Free</b> wraps it round a dome over the world, so it stays put in the sky and you look around it like a
 * real sky. The picture is mirrored at the seams, so there is no hard edge anywhere you turn.</li>
 * </ul>
 */
public final class SkyRenderer {

    private SkyRenderer() {}

    /** Radius of the Free dome; inside the far plane at any render distance, and far enough to read as sky. */
    private static final float DOME = 100f;
    private static final int YAW_STEPS = 48;
    private static final int PITCH_STEPS = 24;

    public static boolean shouldDraw(LyricsSettings s) {
        if (s == null || !s.isEnabled() || !s.skyOn.on()) return false;
        if (s.skyOnlyPlaying.on() && LyricsService.INSTANCE.now() == null) return false;
        return true;
    }

    /** Called at the end of the game's sky pass, with the camera's rotation still in place. */
    public static void render(float partialTicks) {
        LyricsSettings s = KangetsuLyrics.SETTINGS;
        if (!shouldDraw(s)) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null || mc.thePlayer == null || !mc.theWorld.provider.isSurfaceWorld()) return;

        BackdropTexture tex = BackdropTexture.INSTANCE;
        // Drawn in the middle of the game's own sky pass, so no OpenGL state may leak out of it: depth testing left
        // off here would make the whole world draw over itself. Saving and restoring the state guarantees that,
        // whichever branch runs and even if one throws.
        GlState.push();
        try {
            tex.tick(s);
            float strength = s.skyStrength.f() / 100f;
            if (tex.hasBackdrop() && strength > 0.001f) {
                if (s.skyMode.get() == 1) drawFixed(mc, tex, strength);
                else drawFree(tex, strength);
            }
        } catch (Throwable t) {
            KangetsuLyrics.LOG.debug("Sky drawing failed", t);
            LyricsDebug.note("Sky drawing failed: " + t);
        } finally {
            GlState.pop();
        }
    }

    /** Fixed: one quad over the whole screen, centred on the crosshair. */
    private static void drawFixed(Minecraft mc, BackdropTexture tex, float strength) {
        ScaledResolution res = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight);
        int w = res.getScaledWidth();
        int h = res.getScaledHeight();

        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        GL11.glOrtho(0, w, h, 0, -1, 1);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();

        GlState.forDrawing(false);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, tex.backdropTexture());
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        t.setColorRGBA_F(1f, 1f, 1f, Math.min(1f, strength));
        t.addVertexWithUV(0, h, 0, 0, 1);
        t.addVertexWithUV(w, h, 0, 1, 1);
        t.addVertexWithUV(w, 0, 0, 1, 0);
        t.addVertexWithUV(0, 0, 0, 0, 0);
        t.draw();

        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPopMatrix();
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPopMatrix();
    }

    /**
     * Free: a dome round the camera, with only the camera's rotation applied, so it is fixed to the sky's
     * directions. The picture runs once across each half of the horizon and is mirrored for the other half, and from
     * just under the horizon up to near the top; past those it holds its edge colour.
     */
    private static void drawFree(BackdropTexture tex, float strength) {
        GlState.forDrawing(false);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, tex.backdropTexture());
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        t.setColorRGBA_F(1f, 1f, 1f, Math.min(1f, strength));
        for (int j = 0; j < PITCH_STEPS; j++) {
            float p0 = -90f + 180f * j / PITCH_STEPS;
            float p1 = -90f + 180f * (j + 1) / PITCH_STEPS;
            for (int i = 0; i < YAW_STEPS; i++) {
                float y0 = 360f * i / YAW_STEPS;
                float y1 = 360f * (i + 1) / YAW_STEPS;
                vertex(t, y0, p0);
                vertex(t, y1, p0);
                vertex(t, y1, p1);
                vertex(t, y0, p1);
            }
        }
        t.draw();
    }

    private static void vertex(Tessellator t, float yawDeg, float pitchDeg) {
        double yaw = Math.toRadians(yawDeg), pitch = Math.toRadians(pitchDeg);
        double c = Math.cos(pitch);
        double x = -Math.sin(yaw) * c * DOME;
        double y = Math.sin(pitch) * DOME;
        double z = Math.cos(yaw) * c * DOME;
        // across: 0..1 over the first half of the horizon, then back 1..0 (mirrored, so no seam)
        float f = yawDeg / 180f;
        float u = f <= 1f ? f : 2f - f;
        // down: the top of the picture just under the zenith, the bottom a little below the horizon
        float v = Math.max(0f, Math.min(1f, (75f - pitchDeg) / 100f));
        t.addVertexWithUV(x, y, z, u, v);
    }
}
