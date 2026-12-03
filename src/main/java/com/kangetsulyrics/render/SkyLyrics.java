package com.kangetsulyrics.render;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.renderer.entity.RenderManager;

import org.lwjgl.opengl.GL11;

import com.kangetsulyrics.LyricsSettings;
import com.kangetsulyrics.gui.Fonts;
import com.kangetsulyrics.lyrics.Lyrics;
import com.kangetsulyrics.lyrics.LyricsService;
import com.kangetsulyrics.lyrics.NowPlaying;

/**
 * "Lyrics display: On the sky": Negusify's lyrics view as a panel hung in the sky, high above the horizon, instead
 * of words popping up around you. It is drawn in the sky pass, in the world's own directions, so the land covers it
 * exactly as it covers the sky.
 *
 * <p>
 * The column follows the app's LyricsView and styles.css: Montserrat SemiBold at 32 px with a 1.4 line height and
 * 20 px above and below each line, 560 px wide, lines at 30% white; the list moves half a second before the next line
 * starts so the line due sits at 37% of the height, and every line glides there on its own curve
 * (cubic-bezier(0.86, 0, 0.2, 1), about ¾ s, a little later the further it is from that line, so they follow like a
 * wave). In the line being sung each word turns white as it is sung, with a small lift. The top 22% and bottom 26%
 * fade out.
 *
 * <p>
 * The panel stays where it is in the sky while you look around it, and only drifts after you when you turn well
 * away, so it never ends up behind you.
 */
final class SkyLyrics {

    private SkyLyrics() {}

    // ---- the app's layout, in its CSS pixels
    private static final float FONT_PX = 32f;
    private static final float LINE_H = FONT_PX * 1.4f;
    private static final float PAD = 20f;
    private static final float COLUMN_W = 560f;
    /** height of the panel: the view's lyrics box on a 1080 px window */
    private static final float PANEL_H = 900f;
    private static final float ANCHOR = 0.37f;
    private static final int DIM = 0x4D; // 30% white
    /** Fonts draw about 9 units tall at scale 1 */
    private static final float FONT_SCALE = FONT_PX / 9f;

    // ---- where the panel hangs (distance and height are settings)
    private static final float REF_DISTANCE = 60f;
    private static boolean shadow;
    /** the face the lyrics are drawn in (a Fonts index) */
    private static int font = Fonts.MONTSERRAT;
    /** Sky lyrics font options, in the setting's order: Montserrat, Smooth, Smooth bold, Elegant, Impact, Pixel */
    private static final int[] FONTS = { Fonts.MONTSERRAT, Fonts.SMOOTH, Fonts.SMOOTH_BOLD, Fonts.ELEGANT, Fonts.IMPACT,
        Fonts.PIXEL };

    // the panel's spot this frame, for working out where each line lands (see fade())
    private static float camYaw, camPitch, panelK, tanHalfFov;
    private static float px, py, pz;

    private static float anchorYaw = Float.NaN;
    private static long lastNanos;

    /** the laid-out lyrics: lines broken into rows of words */
    private static Lyrics laidFor;
    private static int laidFont = -1;
    private static final List<Row[]> LINES = new ArrayList<>();
    private static float[] lineTop = new float[0];
    private static float[] lineH = new float[0];

    /** each line's glide: from, to, start (ms), duration (ms) */
    private static float[] gFrom = new float[0], gTo = new float[0];
    private static long[] gStart = new long[0];
    private static int[] gDur = new int[0];
    private static float scrollTarget = Float.NaN;
    private static long[] litAt = new long[0];
    private static int litLine = -1;

    private static final class Row {

        final List<String> words = new ArrayList<>();
        final List<Long> times = new ArrayList<>();
        final List<Float> xs = new ArrayList<>();
        /** index of this row's first word in the line, for word lighting */
        int firstWord;
    }

    static void draw(LyricsSettings s) {
        long nowNanos = System.nanoTime();
        float dt = lastNanos == 0 ? 0.016f : Math.min(0.1f, (nowNanos - lastNanos) / 1e9f);
        lastNanos = nowNanos;
        long nowMs = System.currentTimeMillis();

        NowPlaying np = LyricsService.INSTANCE.now();
        Lyrics ly = LyricsService.INSTANCE.lyrics();

        GL11.glPushMatrix();
        try {
            font = FONTS[Math.max(0, Math.min(FONTS.length - 1, s.skyLyricsFont.get()))];
            aim(dt, s.skyLyricsDistance.f(), s.skyLyricsHeight.f());
            // blocks per app pixel: at the default distance the app's 1080 px fill about 70° of view; the size
            // setting scales the panel, and moving it closer or further changes how big it looks, as it would
            float k = REF_DISTANCE * 2f * (float) Math.tan(Math.toRadians(35)) / 1080f * s.skyLyricsSize.f() / 100f;
            panelK = k;
            tanHalfFov = (float) Math.tan(Math.toRadians(Math.max(30f, net.minecraft.client.Minecraft.getMinecraft().gameSettings.fovSetting) / 2f));
            shadow = s.skyLyricsShadow.on();
            GL11.glScalef(k, -k, k);
            GL11.glTranslatef(-COLUMN_W / 2f, -PANEL_H / 2f, 0f);
            GlState.forDrawing(false);

            if (np == null || ly == null || ly.lines.isEmpty()) {
                // nothing to show: the sky stays as it is, with no message
                scrollTarget = Float.NaN;
                return;
            }

            layout(ly);
            long at = np.positionMs() + Math.round(s.offset.get());
            int cur = ly.indexAt(at);
            // the list moves half a second early, so the line is in place as it's sung
            int anchor = Math.max(0, ly.indexAt(at + 500));
            glideTo(PANEL_H * ANCHOR - (lineTop[anchor] + lineH[anchor] / 2f), anchor, nowMs);

            if (cur != litLine) {
                litLine = cur;
                java.util.Arrays.fill(litAt, 0L);
            }

            for (int i = 0; i < LINES.size(); i++) {
                float y = lineTop[i] + glide(i, nowMs);
                if (y + lineH[i] < 0 || y > PANEL_H) continue;
                Row[] rows = LINES.get(i);
                for (int r = 0; r < rows.length; r++) {
                    float ry = y + PAD + r * LINE_H + (LINE_H - FONT_PX) / 2f;
                    // the app's fade at the panel's top and bottom, and a slow fade near the screen's edges and the
                    // horizon, so a line coming into view fades in and one leaving fades out
                    float edge = mask((ry + FONT_PX / 2f) / PANEL_H) * fade(ry + FONT_PX / 2f);
                    if (edge <= 0.01f) continue;
                    Row row = rows[r];
                    for (int w = 0; w < row.words.size(); w++) {
                        float a = DIM / 255f;
                        float lift = 0f;
                        if (i == cur && row.times.get(w) <= at) {
                            int wi = row.firstWord + w;
                            if (litAt[wi] == 0L) litAt[wi] = nowMs;
                            float t = (nowMs - litAt[wi]) / 1000f;
                            // colour 0.22 s; the lift: down 2 px, up 1 px at 30%, settled by 0.7 s
                            a = a + (1f - a) * Math.min(1f, t / 0.22f);
                            lift = liftAt(Math.min(1f, t / 0.7f));
                        }
                        int c = Math.round(255 * a * edge) << 24 | 0xFFFFFF;
                        text(row.words.get(w), row.xs.get(w), ry + lift, c, 1f);
                    }
                }
            }
        } finally {
            GL11.glPopMatrix();
        }
    }

    /**
     * Moves the matrix to the panel's spot in the sky and turns it to face the view. With only the camera's rotation
     * in place (pitch about x, then yaw + 180 about y), a point at yaw θ and height φ is (-sin θ cos φ, sin φ,
     * cos θ cos φ) times the distance; turning back by the camera's yaw and pitch then lines the panel up with the
     * screen.
     */
    private static void aim(float dt, float distance, float elevation) {
        float yaw = RenderManager.instance.playerViewY;
        // the panel stays centred on the crosshair, gliding after you as you turn
        if (Float.isNaN(anchorYaw)) anchorYaw = yaw;
        anchorYaw = wrap(anchorYaw + wrap(yaw - anchorYaw) * (1f - (float) Math.exp(-dt * 7f)));
        // where the panel hangs: that compass direction, that height above the horizon, that far away
        double th = Math.toRadians(anchorYaw), ph = Math.toRadians(elevation);
        px = (float) (-Math.sin(th) * Math.cos(ph) * distance);
        py = (float) (Math.sin(ph) * distance);
        pz = (float) (Math.cos(th) * Math.cos(ph) * distance);
        GL11.glTranslatef(px, py, pz);
        // then turned square to the view: undoing the camera's own turn leaves the panel facing you head-on,
        // wherever you look at it from, instead of tilting away like the side of a building
        float pitch = RenderManager.instance.playerViewX;
        camYaw = yaw;
        camPitch = pitch;
        GL11.glRotatef(-(yaw + 180f), 0f, 1f, 0f);
        GL11.glRotatef(-pitch, 1f, 0f, 0f);
    }

    private static float wrap(float a) {
        a %= 360f;
        if (a > 180f) a -= 360f;
        if (a < -180f) a += 360f;
        return a;
    }

    /**
     * How visible a line is at height {@code ly} in the panel (the app's pixels from its top), from where it lands:
     * it fades out over the outer part of the screen's height, and as it sinks to within a few degrees of the
     * horizon. The panel faces the view, so a point on it is the panel's spot plus an offset along the screen's own
     * axes; turning that back into the world's directions gives its height above the horizon.
     */
    private static float fade(float ly) {
        double a = Math.toRadians(camYaw + 180f), b = Math.toRadians(camPitch);
        // the panel's spot as the camera sees it (pitch about x after yaw about y)
        double x1 = px * Math.cos(a) + pz * Math.sin(a);
        double z1 = -px * Math.sin(a) + pz * Math.cos(a);
        double ey = py * Math.cos(b) - z1 * Math.sin(b);
        double ez = py * Math.sin(b) + z1 * Math.cos(b);
        double ex = x1;
        // the line, up or down the screen from the panel's middle
        ey += -panelK * (ly - PANEL_H / 2f);
        // on screen: -1 at the bottom edge, 1 at the top
        float ndcY = ez < -0.01 ? (float) (ey / (-ez * tanHalfFov)) : 2f;
        float screen = 1f - smooth(0.62f, 0.95f, Math.abs(ndcY));
        // back into the world's directions, for its height above the horizon
        double wy = ey * Math.cos(b) + ez * Math.sin(b);
        double wz1 = -ey * Math.sin(b) + ez * Math.cos(b);
        double wx = ex * Math.cos(a) - wz1 * Math.sin(a);
        double wz = ex * Math.sin(a) + wz1 * Math.cos(a);
        float elev = (float) Math.toDegrees(Math.atan2(wy, Math.sqrt(wx * wx + wz * wz)));
        float horizon = smooth(0.5f, 7f, elev);
        return screen * horizon;
    }

    private static float smooth(float e0, float e1, float x) {
        float t = Math.max(0f, Math.min(1f, (x - e0) / (e1 - e0)));
        return t * t * (3f - 2f * t);
    }

    /** The app's word-in lift: +2 px, -1 px at 30%, 0 at the end, eased out. */
    private static float liftAt(float p) {
        float e = bezier(0.22f, 1f, 0.36f, 1f, p);
        return e < 0.3f ? 2f - 3f * (e / 0.3f) : -1f + (e - 0.3f) / 0.7f;
    }

    // ---- the glide

    private static void glideTo(float target, int anchor, long now) {
        if (!Float.isNaN(scrollTarget) && Math.abs(target - scrollTarget) < 1f) return;
        boolean jump = Float.isNaN(scrollTarget);
        boolean forward = !jump && target < scrollTarget;
        for (int i = 0; i < gFrom.length; i++) {
            float current = jump ? target : glide(i, now);
            gFrom[i] = current;
            gTo[i] = target;
            gStart[i] = now;
            gDur[i] = jump ? 0 : glideMs(i - anchor, forward);
        }
        scrollTarget = target;
    }

    private static float glide(int i, long now) {
        if (gDur[i] <= 0) return gTo[i];
        float p = Math.min(1f, (now - gStart[i]) / (float) gDur[i]);
        return gFrom[i] + (gTo[i] - gFrom[i]) * bezier(0.86f, 0f, 0.2f, 1f, p);
    }

    /** The app's glideMs: ¾ s, longer the further a line is from the one moved to; lines behind catch up quicker. */
    private static int glideMs(int fromAnchor, boolean forward) {
        int n = Math.abs(fromAnchor);
        boolean behind = fromAnchor < 0 && forward || fromAnchor > 0 && !forward;
        return Math.round(behind ? 750 + Math.min(n, 6) * 20 : (float) (750 + Math.log(n + 2) * 80 + (n + 1) * 20));
    }

    /** CSS cubic-bezier(x1, y1, x2, y2) at progress x. */
    private static float bezier(float x1, float y1, float x2, float y2, float x) {
        if (x <= 0f) return 0f;
        if (x >= 1f) return 1f;
        float t = x;
        for (int i = 0; i < 8; i++) {
            float cx = cubic(x1, x2, t) - x;
            float d = slope(x1, x2, t);
            if (Math.abs(cx) < 1e-5f) break;
            if (Math.abs(d) < 1e-6f) break;
            t -= cx / d;
            t = Math.max(0f, Math.min(1f, t));
        }
        return cubic(y1, y2, t);
    }

    private static float cubic(float a, float b, float t) {
        float u = 1f - t;
        return 3f * u * u * t * a + 3f * u * t * t * b + t * t * t;
    }

    private static float slope(float a, float b, float t) {
        float u = 1f - t;
        return 3f * u * u * a + 6f * u * t * (b - a) + 3f * t * t * (1f - b);
    }

    /** The app's mask: transparent at the top, solid from 22% to 74% of the height, transparent at the bottom. */
    private static float mask(float t) {
        if (t <= 0f || t >= 1f) return 0f;
        if (t < 0.22f) return t / 0.22f;
        if (t > 0.74f) return (1f - t) / 0.26f;
        return 1f;
    }

    // ---- layout

    private static float width(String s) {
        return Fonts.width(font, s) * FONT_SCALE;
    }

    /** A soft shadow: faint dark copies spread evenly round the text and a little below it, rather than one hard copy. */
    private static final float[][] SHADOW_TAPS = {
        { 0f, 1.6f }, { 1.4f, 1.2f }, { -1.4f, 1.2f }, { 1.8f, 0f }, { -1.8f, 0f }, { 0f, -1.2f }, { 1.1f, 2.6f },
        { -1.1f, 2.6f }, { 0f, 3.2f } };

    private static void text(String s, float x, float y, int argb, float size) {
        if (s.isEmpty() || argb >>> 24 <= 3) return;
        if (shadow) {
            // offsets in the app's pixels; each copy is faint, so together they read as a blurred shadow
            int a = Math.round((argb >>> 24) * 0.11f);
            int dark = a << 24 | 0x000000;
            for (float[] d : SHADOW_TAPS) textOnce(s, x + d[0], y + d[1], dark, size);
        }
        textOnce(s, x, y, argb, size);
    }

    private static void textOnce(String s, float x, float y, int argb, float size) {
        if (argb >>> 24 <= 3) return;
        GL11.glPushMatrix();
        GL11.glTranslatef(x, y, 0f);
        GL11.glScalef(FONT_SCALE * size, FONT_SCALE * size, 1f);
        Fonts.draw(font, s, 0f, 0f, argb, false);
        GL11.glPopMatrix();
    }

    /** Breaks every line into rows of words that fit the column, keeping each word's time. */
    private static void layout(Lyrics ly) {
        if (ly == laidFor && font == laidFont) return;
        laidFor = ly;
        laidFont = font;
        LINES.clear();
        int n = ly.lines.size();
        lineTop = new float[n];
        lineH = new float[n];
        gFrom = new float[n];
        gTo = new float[n];
        gStart = new long[n];
        gDur = new int[n];
        scrollTarget = Float.NaN;
        litLine = -1;
        int maxWords = 0;
        float space = width(" ");
        float y = 0f;
        for (int i = 0; i < n; i++) {
            Lyrics.Line line = ly.lines.get(i);
            List<String> words = new ArrayList<>();
            List<Long> times = new ArrayList<>();
            if (line.words() != null && !line.words()
                .isEmpty()) {
                for (Lyrics.Word w : line.words()) {
                    words.add(w.text());
                    times.add(w.start());
                }
            } else {
                for (String w : line.text()
                    .split(" ")) {
                    if (w.isEmpty()) continue;
                    words.add(w);
                    times.add(line.start());
                }
            }
            maxWords = Math.max(maxWords, words.size());
            List<Row> rows = new ArrayList<>();
            Row row = new Row();
            float x = 0f;
            for (int w = 0; w < words.size(); w++) {
                float ww = width(words.get(w));
                if (x > 0f && x + ww > COLUMN_W) {
                    rows.add(row);
                    Row next = new Row();
                    next.firstWord = w;
                    row = next;
                    x = 0f;
                }
                row.words.add(words.get(w));
                row.times.add(times.get(w));
                row.xs.add(x);
                x += ww + space;
            }
            rows.add(row);
            // each row centred in the column
            for (Row each : rows) {
                int last = each.words.size() - 1;
                if (last < 0) continue;
                float rowW = each.xs.get(last) + width(each.words.get(last));
                float shift = (COLUMN_W - rowW) / 2f;
                for (int w = 0; w <= last; w++) each.xs.set(w, each.xs.get(w) + shift);
            }
            LINES.add(rows.toArray(new Row[0]));
            lineTop[i] = y;
            lineH[i] = rows.size() * LINE_H + 2 * PAD;
            y += lineH[i];
        }
        litAt = new long[Math.max(1, maxWords)];
    }
}
