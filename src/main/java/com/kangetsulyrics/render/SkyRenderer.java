package com.kangetsulyrics.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderManager;

import org.lwjgl.opengl.GL11;

import com.kangetsulyrics.KangetsuLyrics;
import com.kangetsulyrics.LyricsSettings;
import com.kangetsulyrics.lyrics.LyricsDebug;
import com.kangetsulyrics.lyrics.LyricsService;

/**
 * Draws the sky animation (Negusify's flowing blurred cover, or the player's own colours) as Minecraft's sky, and,
 * with "Lyrics display: On the sky", Negusify's lyrics view on top of it.
 *
 * <p>
 * It runs at the end of the game's own sky pass, with depth testing off; the terrain drawn afterwards paints over
 * it, so it shows exactly where the sky shows. Everything is plain textured quads, which every renderer (OpenGL and
 * ClientM's Vulkan) draws the same way.
 * <ul>
 * <li><b>Fixed</b> fills the screen, centred on the crosshair, like the app's window.</li>
 * <li><b>Free</b> lays the picture over the whole sky, the middle of it straight overhead, so you can look all
 * round it like a real sky.</li>
 * </ul>
 */
public final class SkyRenderer {

    private SkyRenderer() {}

    public static boolean lyricsOnSky(LyricsSettings s) {
        return s != null && s.skyLyrics.get() == 1;
    }

    /** "Sky colours: Off" keeps Minecraft's (or the texture pack's) own sky; lyrics can still hang in it. */
    public static boolean backdropOn(LyricsSettings s) {
        return s.skyOn.on() && s.skyColors.get() != 2;
    }

    public static boolean shouldDraw(LyricsSettings s) {
        if (s == null || !s.isEnabled() || !backdropOn(s) && !lyricsOnSky(s)) return false;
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
        ScaledResolution res = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight);
        int w = res.getScaledWidth();
        int h = res.getScaledHeight();
        boolean backdrop = backdropOn(s);
        float strength = backdrop ? s.skyStrength.f() / 100f : 0f;
        boolean free = s.skyMode.get() == 0;
        try {
            if (backdrop) tex.tick(s);
            // Free hangs in the world's directions, so it is drawn with the camera's rotation, before the flat parts
            if (free && tex.hasBackdrop() && strength > 0.001f) drawFree(tex, strength);
        } catch (Throwable t) {
            KangetsuLyrics.LOG.debug("Sky drawing failed", t);
            LyricsDebug.note("Sky drawing failed: " + t);
        }
        begin2D(w, h);
        try {
            boolean lyrics = lyricsOnSky(s);
            // Fixed is the app's own background, centred on the crosshair
            if (!free && tex.hasBackdrop() && strength > 0.001f) drawFixed(tex, strength, w, h);
            if (lyrics && strength > 0.001f && tex.hasBackdrop()) shade(w, h, 0.4f * Math.min(1f, strength));
        } catch (Throwable t) {
            KangetsuLyrics.LOG.debug("Sky drawing failed", t);
            LyricsDebug.note("Sky drawing failed: " + t);
        } finally {
            end2D();
        }
        try {
            // the lyrics hang in the world's directions, so they are drawn with the camera's own rotation
            if (lyricsOnSky(s)) SkyLyrics.draw(s);
        } catch (Throwable t) {
            KangetsuLyrics.LOG.debug("Sky lyrics failed", t);
            LyricsDebug.note("Sky lyrics failed: " + t);
        } finally {
            GlState.pop();
        }
    }

    /** Fixed: one quad over the whole screen, centred on the crosshair. */
    private static void drawFixed(BackdropTexture tex, float strength, int w, int h) {
        GlState.forDrawing(false);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, tex.backdropTexture());
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        t.setColorRGBA_F(1f, 1f, 1f, Math.min(1f, strength));
        // like the app: its picture is upside down (WebGL's v runs up the window), so the top of the screen shows
        // the bottom of the frame
        t.addVertexWithUV(0, h, 0, 0, 0);
        t.addVertexWithUV(w, h, 0, 1, 0);
        t.addVertexWithUV(w, 0, 0, 1, 1);
        t.addVertexWithUV(0, 0, 0, 0, 1);
        t.draw();
    }

    /** A flat black layer over the backdrop, as the app's lyrics page lays over its own. */
    private static void shade(int w, int h, float alpha) {
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        t.setColorRGBA_F(0f, 0f, 0f, alpha);
        t.addVertex(0, h, 0);
        t.addVertex(w, h, 0);
        t.addVertex(w, 0, 0);
        t.addVertex(0, 0, 0);
        t.draw();
        GL11.glEnable(GL11.GL_TEXTURE_2D);
    }

    /**
     * Free: the picture laid over the whole sky like a dome seen from inside. The point straight overhead is the
     * middle of the picture, and each direction along the horizon runs out from there towards its edge, so the sky
     * is the same one picture all the way round: no copies, no seams, and nothing that pinches together overhead.
     * Below the horizon it keeps its edge colour (the land covers it anyway).
     */
    private static void drawFree(BackdropTexture tex, float strength) {
        GlState.forDrawing(false);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, tex.backdropTexture());
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        t.setColorRGBA_F(1f, 1f, 1f, Math.min(1f, strength));
        for (int j = 0; j < DOME_ROWS; j++) {
            float p0 = DOME_LOW + (90f - DOME_LOW) * j / DOME_ROWS;
            float p1 = DOME_LOW + (90f - DOME_LOW) * (j + 1) / DOME_ROWS;
            for (int i = 0; i < DOME_COLS; i++) {
                float y0 = 360f * i / DOME_COLS, y1 = 360f * (i + 1) / DOME_COLS;
                dome(t, y0, p0);
                dome(t, y1, p0);
                dome(t, y1, p1);
                dome(t, y0, p1);
            }
        }
        t.draw();
    }

    /** How far from the picture's middle the horizon sits (0.5 would be its edge). */
    private static final float HORIZON_R = 0.44f;
    private static final float DOME_LOW = -40f;
    private static final int DOME_COLS = 72, DOME_ROWS = 28;
    private static final float DOME_R = 100f;

    private static void dome(Tessellator t, float yawDeg, float pitchDeg) {
        double yaw = Math.toRadians(yawDeg), pitch = Math.toRadians(pitchDeg);
        double c = Math.cos(pitch);
        double x = -Math.sin(yaw) * c * DOME_R;
        double y = Math.sin(pitch) * DOME_R;
        double z = Math.cos(yaw) * c * DOME_R;
        float r = Math.min(0.5f, HORIZON_R * (90f - pitchDeg) / 90f);
        double u = 0.5 + r * Math.sin(yaw);
        double v = 0.5 + r * Math.cos(yaw);
        t.addVertexWithUV(x, y, z, u, v);
    }

    /** Flat screen coordinates (the GUI's scaled pixels), for things that fill the view. */
    private static void begin2D(int w, int h) {
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        GL11.glOrtho(0, w, h, 0, -1, 1);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
    }

    private static void end2D() {
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPopMatrix();
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPopMatrix();
    }
}
