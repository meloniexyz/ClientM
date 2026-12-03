package com.kangetsulyrics.lyrics;

import java.awt.image.BufferedImage;

/**
 * Negusify's moving background, worked out on the CPU so it can be drawn as Minecraft's sky.
 *
 * <p>
 * This follows the app's WebGL version (AmbientCover) step for step, because anything else stops looking like the
 * same thing:
 * <ol>
 * <li>the cover is square-cropped from the middle and drawn small inside a <b>black</b> frame, like a music video's
 * thumbnail, and its darkest parts are nudged towards a cool blue-grey;</li>
 * <li>it is blurred by eight four-point passes reaching {@code i + 0.5} texels — a gentle blur that keeps the
 * cover's shapes and colours. (Doubling the reach each pass instead averages the whole picture into one flat
 * colour, which is what a sky drawn from it then looks like.)</li>
 * <li>every frame, two layers of drifting simplex noise — the second riding on the first — push the picture around,
 * pulling the colours into long slow streaks;</li>
 * <li>the result is stretched out, a little zoomed in, with more colour, slightly darker towards the corners and a
 * touch of grain so the gradients do not band.</li>
 * </ol>
 * A new cover fades in over the old one. Everything here is plain arithmetic on small buffers and runs off the
 * render thread; the renderer only uploads the finished frame.
 */
public final class Backdrop {

    /**
     * The player's adjustments, applied after the app's own look: animation speed, hue turn, digital vibrance,
     * contrast and brightness. The defaults leave the app's picture untouched.
     */
    public static final class Grade {

        /** 1 = the app's pace, 0 = frozen */
        public float speed = 1f;
        /** degrees the colours are turned round the colour wheel */
        public float hue;
        /** 1 = untouched; above 1 boosts the duller colours most, below 1 drains colour */
        public float vibrance = 1f;
        /** 1 = untouched */
        public float contrast = 1f;
        /** 1 = untouched */
        public float brightness = 1f;
        /** how much black there is: 1 = untouched, below 1 lifts the dark parts (keeping their colour), above deepens */
        public float blacks = 1f;
    }

    private static final Grade PLAIN = new Grade();

    /** The cover is worked on at this size; it is blurred anyway. Matches the app. */
    private static final int SIZE = 160;
    private static final int PASSES = 8;
    private static final long TRANSITION_MS = 1000L;
    private static final float WARP = 1.1f;
    private static final float SATURATION = 1.3f;
    private static final float SCALE = 1.18f;
    private static final float TINT_R = 0.157f, TINT_G = 0.157f, TINT_B = 0.235f;
    private static final float TINT_AMOUNT = 0.15f;
    private static final float GRAIN = 0.008f;
    /** Where the cover sits in its black frame: the middle 70% across and 88% down. */
    private static final float ART_W = 0.7f;
    private static final float ART_H = 0.88f;
    /**
     * The flow is very low frequency (the noise is sampled across half a unit over the whole picture), so it is
     * worked out on a coarse grid and interpolated. Same result, a fraction of the work.
     */
    private static final int FLOW_STEP = 8;

    /** The blurred picture being shown, and the one fading out under it. */
    private float[] to;
    private float[] from;
    private long fadeStart;
    private String key = "";
    /** Seconds of flow, advanced by the caller, so the movement does not jump when a frame is slow. */
    private float time;
    private long lastFrameAt;

    private float[] flowX = new float[0];
    private float[] flowY = new float[0];
    private int flowW, flowH;

    public synchronized boolean has() {
        return to != null;
    }

    public synchronized String key() {
        return key;
    }

    /** Puts a new cover in; it fades in over the one already there. */
    public synchronized void setCover(BufferedImage cover, String key) {
        install(build(cover, true), key);
    }

    /**
     * Puts in a picture made from the player's own colours instead of a cover, so the sky stays the same from song
     * to song. The colours sit in soft patches that the flow then pulls into streaks, like a cover would be.
     */
    public synchronized void setColors(int[] rgb, String key) {
        if (rgb == null || rgb.length == 0) return;
        BufferedImage img = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB);
        float[][] at = { { 0.22f, 0.28f }, { 0.55f, 0.72f }, { 0.82f, 0.30f } };
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                float u = (x + 0.5f) / SIZE, v = (y + 0.5f) / SIZE;
                float r = 0f, g = 0f, b = 0f, wsum = 0f;
                for (int i = 0; i < at.length; i++) {
                    int c = rgb[i % rgb.length];
                    float dx = u - at[i][0], dy = v - at[i][1];
                    float w = (float) Math.exp(-(dx * dx + dy * dy) / 0.09f) + 1e-4f;
                    r += (c >> 16 & 0xFF) * w;
                    g += (c >> 8 & 0xFF) * w;
                    b += (c & 0xFF) * w;
                    wsum += w;
                }
                img.setRGB(x, y, Math.round(r / wsum) << 16 | Math.round(g / wsum) << 8 | Math.round(b / wsum));
            }
        }
        install(build(img, false), key);
    }

    private void install(float[] blurred, String key) {
        if (blurred == null) return;
        this.from = this.to;
        this.to = blurred;
        this.fadeStart = System.currentTimeMillis();
        this.key = key == null ? "" : key;
    }

    public synchronized void clear() {
        to = null;
        from = null;
        key = "";
    }

    // ---------------------------------------------------------------- building the blur

    private static float[] build(BufferedImage cover, boolean framed) {
        if (cover == null) return null;
        float[] buf = new float[SIZE * SIZE * 3];

        // the cover, square-cropped from the middle, inside a black frame (custom colours fill the whole picture)
        int artW = framed ? Math.max(1, Math.round(SIZE * ART_W)) : SIZE;
        int artH = framed ? Math.max(1, Math.round(SIZE * ART_H)) : SIZE;
        int artX = (SIZE - artW) / 2;
        int artY = (SIZE - artH) / 2;
        int side = Math.min(cover.getWidth(), cover.getHeight());
        int cropX = (cover.getWidth() - side) / 2;
        int cropY = (cover.getHeight() - side) / 2;

        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                int i = (y * SIZE + x) * 3;
                float r = 0f, g = 0f, b = 0f;
                if (x >= artX && x < artX + artW && y >= artY && y < artY + artH) {
                    int sx = cropX + (int) ((x - artX) / (float) artW * side);
                    int sy = cropY + (int) ((y - artY) / (float) artH * side);
                    sx = Math.max(0, Math.min(cover.getWidth() - 1, sx));
                    sy = Math.max(0, Math.min(cover.getHeight() - 1, sy));
                    int p = cover.getRGB(sx, sy);
                    r = (p >> 16 & 0xFF) / 255f;
                    g = (p >> 8 & 0xFF) / 255f;
                    b = (p & 0xFF) / 255f;
                }
                // the dark parts lean towards a cool blue-grey
                float lum = r * 0.299f + g * 0.587f + b * 0.114f;
                float dark = 1f - smoothstep(0f, 0.5f, lum);
                float amt = dark * TINT_AMOUNT;
                buf[i] = r + (TINT_R - r) * amt;
                buf[i + 1] = g + (TINT_G - g) * amt;
                buf[i + 2] = b + (TINT_B - b) * amt;
            }
        }

        float[] tmp = new float[buf.length];
        for (int p = 0; p < PASSES; p++) {
            blurPass(buf, tmp, p + 0.5f);
            float[] swap = buf;
            buf = tmp;
            tmp = swap;
        }
        return buf;
    }

    /** One pass of the app's blur: the average of four points {@code spread} texels away, sampled smoothly. */
    private static void blurPass(float[] src, float[] dst, float spread) {
        for (int y = 0; y < SIZE; y++) {
            float yp = y + spread;
            float ym = y - spread;
            for (int x = 0; x < SIZE; x++) {
                float xp = x + spread;
                float xm = x - spread;
                int i = (y * SIZE + x) * 3;
                for (int c = 0; c < 3; c++) {
                    dst[i + c] = 0.25f * (texel(src, xp, yp, c) + texel(src, xm, yp, c)
                        + texel(src, xp, ym, c)
                        + texel(src, xm, ym, c));
                }
            }
        }
    }

    /** Bilinear read in texel coordinates, clamped at the edges (as the app's texture is). */
    private static float texel(float[] buf, float x, float y, int c) {
        int x0 = (int) Math.floor(x);
        int y0 = (int) Math.floor(y);
        float tx = x - x0;
        float ty = y - y0;
        int x1 = clampI(x0 + 1), y1 = clampI(y0 + 1);
        x0 = clampI(x0);
        y0 = clampI(y0);
        float a = buf[(y0 * SIZE + x0) * 3 + c];
        float b = buf[(y0 * SIZE + x1) * 3 + c];
        float cc = buf[(y1 * SIZE + x0) * 3 + c];
        float d = buf[(y1 * SIZE + x1) * 3 + c];
        float top = a + (b - a) * tx;
        float bot = cc + (d - cc) * tx;
        return top + (bot - top) * ty;
    }

    private static int clampI(int v) {
        return v < 0 ? 0 : v >= SIZE ? SIZE - 1 : v;
    }

    // ---------------------------------------------------------------- one frame

    /**
     * Draws the current frame into {@code out} as 0xAARRGGBB.
     *
     * @param brightness 0..1, so the sky can dim with the time of day (the mod's own addition)
     */
    public synchronized boolean frame(int w, int h, int[] out, float brightness) {
        return frame(w, h, out, brightness, PLAIN);
    }

    /** As above, with the player's speed and colour adjustments. */
    public synchronized boolean frame(int w, int h, int[] out, float brightness, Grade grade) {
        if (to == null || out.length < w * h) return false;
        if (grade == null) grade = PLAIN;

        long now = System.currentTimeMillis();
        float dt = lastFrameAt == 0 ? 0.033f : Math.min(0.1f, (now - lastFrameAt) / 1000f);
        lastFrameAt = now;
        time += dt * Math.max(0f, grade.speed);

        // the hue turn as a colour matrix (luminance kept), worked out once per frame
        double ang = Math.toRadians(grade.hue);
        float hc = (float) Math.cos(ang), hs = (float) Math.sin(ang);
        boolean turn = Math.abs(grade.hue) > 0.01f;
        float m00 = 0.299f + 0.701f * hc + 0.168f * hs, m01 = 0.587f - 0.587f * hc + 0.330f * hs,
            m02 = 0.114f - 0.114f * hc - 0.497f * hs;
        float m10 = 0.299f - 0.299f * hc - 0.328f * hs, m11 = 0.587f + 0.413f * hc + 0.035f * hs,
            m12 = 0.114f - 0.114f * hc + 0.292f * hs;
        float m20 = 0.299f - 0.300f * hc + 1.250f * hs, m21 = 0.587f - 0.588f * hc - 1.050f * hs,
            m22 = 0.114f + 0.886f * hc - 0.203f * hs;

        float fade = from == null ? 1f : Math.min(1f, (now - fadeStart) / (float) TRANSITION_MS);
        if (fade >= 1f) from = null;

        buildFlowGrid(w, h);

        for (int y = 0; y < h; y++) {
            float vy = (y + 0.5f) / h;
            for (int x = 0; x < w; x++) {
                float vx = (x + 0.5f) / w;

                // stretched over the view, a little zoomed in, then pushed about by the flow
                float ux = (vx - 0.5f) / SCALE + 0.5f;
                float uy = (vy - 0.5f) / SCALE + 0.5f;
                ux = clamp01(ux + flowAt(flowX, x, y, w, h));
                uy = clamp01(uy + flowAt(flowY, x, y, w, h));

                float r, g, b;
                if (from == null) {
                    r = sample(to, ux, uy, 0);
                    g = sample(to, ux, uy, 1);
                    b = sample(to, ux, uy, 2);
                } else {
                    float r0 = sample(from, ux, uy, 0), r1 = sample(to, ux, uy, 0);
                    float g0 = sample(from, ux, uy, 1), g1 = sample(to, ux, uy, 1);
                    float b0 = sample(from, ux, uy, 2), b1 = sample(to, ux, uy, 2);
                    r = r0 + (r1 - r0) * fade;
                    g = g0 + (g1 - g0) * fade;
                    b = b0 + (b1 - b0) * fade;
                }

                // a little darker towards the corners
                float ox = vx - 0.5f, oy = vy - 0.5f;
                float vig = 1f - (ox * ox + oy * oy) * 0.3f;
                r *= vig;
                g *= vig;
                b *= vig;

                // more colour
                float lum = r * 0.299f + g * 0.587f + b * 0.114f;
                r = lum + (r - lum) * SATURATION;
                g = lum + (g - lum) * SATURATION;
                b = lum + (b - lum) * SATURATION;

                if (turn) {
                    float tr = r * m00 + g * m01 + b * m02;
                    float tg = r * m10 + g * m11 + b * m12;
                    float tb = r * m20 + g * m21 + b * m22;
                    r = tr;
                    g = tg;
                    b = tb;
                }

                // digital vibrance: lifts the duller colours most, so skin-like and grey tones gain colour first
                if (grade.vibrance != 1f) {
                    float mx = Math.max(r, Math.max(g, b)), mn = Math.min(r, Math.min(g, b));
                    float sat = mx <= 0f ? 0f : (mx - mn) / mx;
                    float k2 = grade.vibrance >= 1f ? 1f + (grade.vibrance - 1f) * 2f * (1f - clamp01(sat))
                        : grade.vibrance;
                    float l2 = r * 0.299f + g * 0.587f + b * 0.114f;
                    r = l2 + (r - l2) * k2;
                    g = l2 + (g - l2) * k2;
                    b = l2 + (b - l2) * k2;
                }

                if (grade.blacks != 1f) {
                    // a curve on the brightness that mostly moves the darks: 0 lifts them (gamma 0.5), 2 deepens
                    // them (gamma 2); the colour is scaled, not mixed with grey, so lifted darks keep their hue
                    float l = clamp01(r * 0.299f + g * 0.587f + b * 0.114f);
                    if (l > 1e-4f) {
                        float gamma = (float) Math.pow(2.0, grade.blacks - 1f);
                        float curved = (float) Math.pow(l, gamma);
                        float target = l + (curved - l) * (1f - l);
                        float k3 = target / l;
                        r *= k3;
                        g *= k3;
                        b *= k3;
                    }
                }

                if (grade.contrast != 1f) {
                    r = (r - 0.5f) * grade.contrast + 0.5f;
                    g = (g - 0.5f) * grade.contrast + 0.5f;
                    b = (b - 0.5f) * grade.contrast + 0.5f;
                }

                float grain = (hash3(x, y, (int) (time * 60f)) - 0.5f) * GRAIN;
                float k = brightness * grade.brightness;
                out[y * w + x] = 0xFF000000 | (to255(r * k + grain) << 16)
                    | (to255(g * k + grain) << 8)
                    | to255(b * k + grain);
            }
        }
        return true;
    }

    /** The flow field, on a coarse grid; it changes far too slowly to need one value per pixel. */
    private void buildFlowGrid(int w, int h) {
        int gw = w / FLOW_STEP + 2;
        int gh = h / FLOW_STEP + 2;
        if (flowW != gw || flowH != gh) {
            flowX = new float[gw * gh];
            flowY = new float[gw * gh];
            flowW = gw;
            flowH = gh;
        }
        float t = time * 0.065f;
        for (int gy = 0; gy < gh; gy++) {
            float vy = Math.min(1f, (gy * FLOW_STEP + 0.5f) / h);
            float py = (vy - 0.5f) / SCALE + 0.5f;
            for (int gx = 0; gx < gw; gx++) {
                float vx = Math.min(1f, (gx * FLOW_STEP + 0.5f) / w);
                float px = (vx - 0.5f) / SCALE + 0.5f;
                // a broad slow swirl, plus a finer one riding on it
                float qx = snoise(px * 0.5f + 0.6f * t, py * 0.5f + 0.4f * t);
                float qy = snoise(px * 0.5f - 0.5f * t + 43.12f, py * 0.5f + 0.7f * t + 17.89f);
                float rx = snoise(px * 1.1f + 0.7f * qx + 0.9f * t, py * 1.1f + 0.7f * qy - 0.7f * t);
                float ry = snoise(px * 1.1f + 0.7f * qx - 0.6f * t + 92.41f, py * 1.1f + 0.7f * qy + t + 61.27f);
                int i = gy * gw + gx;
                flowX[i] = (0.6f * qx + 0.4f * rx) * 0.28f * WARP;
                flowY[i] = (0.6f * qy + 0.4f * ry) * 0.28f * WARP;
            }
        }
    }

    private float flowAt(float[] grid, int x, int y, int w, int h) {
        float gx = x / (float) FLOW_STEP;
        float gy = y / (float) FLOW_STEP;
        int x0 = (int) gx, y0 = (int) gy;
        float tx = gx - x0, ty = gy - y0;
        int x1 = Math.min(flowW - 1, x0 + 1), y1 = Math.min(flowH - 1, y0 + 1);
        x0 = Math.min(flowW - 1, x0);
        y0 = Math.min(flowH - 1, y0);
        float a = grid[y0 * flowW + x0];
        float b = grid[y0 * flowW + x1];
        float c = grid[y1 * flowW + x0];
        float d = grid[y1 * flowW + x1];
        float top = a + (b - a) * tx;
        float bot = c + (d - c) * tx;
        return top + (bot - top) * ty;
    }

    private static float sample(float[] buf, float u, float v, int c) {
        return texel(buf, u * (SIZE - 1), v * (SIZE - 1), c);
    }

    private static float clamp01(float v) {
        return v < 0f ? 0f : v > 1f ? 1f : v;
    }

    private static int to255(float v) {
        int i = Math.round(v * 255f);
        return i < 0 ? 0 : i > 255 ? 255 : i;
    }

    private static float smoothstep(float a, float b, float x) {
        float t = Math.max(0f, Math.min(1f, (x - a) / (b - a)));
        return t * t * (3f - 2f * t);
    }

    // ---------------------------------------------------------------- noise

    /*
     * 2D simplex noise, about -1..1: webgl-noise by Ian McEwan and Stefan Gustavson (Ashima Arts), MIT License,
     * https://github.com/ashima/webgl-noise — the same one the app's shader uses, so the flow matches.
     */

    private static final float C_X = 0.211324865405187f;
    private static final float C_Y = 0.366025403784439f;
    private static final float C_Z = -0.577350269189626f;
    private static final float C_W = 0.024390243902439f;

    private static float mod289(float x) {
        return x - (float) Math.floor(x * (1f / 289f)) * 289f;
    }

    private static float permute(float x) {
        return mod289(((x * 34f) + 1f) * x);
    }

    private static float fract(float x) {
        return x - (float) Math.floor(x);
    }

    static float snoise(float vx, float vy) {
        float dotC = (vx + vy) * C_Y;
        float ix = (float) Math.floor(vx + dotC);
        float iy = (float) Math.floor(vy + dotC);
        float dotI = (ix + iy) * C_X;
        float x0x = vx - ix + dotI;
        float x0y = vy - iy + dotI;

        float i1x, i1y;
        if (x0x > x0y) {
            i1x = 1f;
            i1y = 0f;
        } else {
            i1x = 0f;
            i1y = 1f;
        }

        float x12x = x0x + C_X - i1x;
        float x12y = x0y + C_X - i1y;
        float x12z = x0x + C_Z;
        float x12w = x0y + C_Z;

        ix = mod289(ix);
        iy = mod289(iy);

        float p0 = permute(permute(iy) + ix);
        float p1 = permute(permute(iy + i1y) + ix + i1x);
        float p2 = permute(permute(iy + 1f) + ix + 1f);

        float m0 = Math.max(0.5f - (x0x * x0x + x0y * x0y), 0f);
        float m1 = Math.max(0.5f - (x12x * x12x + x12y * x12y), 0f);
        float m2 = Math.max(0.5f - (x12z * x12z + x12w * x12w), 0f);
        m0 = m0 * m0;
        m0 = m0 * m0;
        m1 = m1 * m1;
        m1 = m1 * m1;
        m2 = m2 * m2;
        m2 = m2 * m2;

        float xx0 = 2f * fract(p0 * C_W) - 1f;
        float xx1 = 2f * fract(p1 * C_W) - 1f;
        float xx2 = 2f * fract(p2 * C_W) - 1f;
        float h0 = Math.abs(xx0) - 0.5f;
        float h1 = Math.abs(xx1) - 0.5f;
        float h2 = Math.abs(xx2) - 0.5f;
        float a00 = xx0 - (float) Math.floor(xx0 + 0.5f);
        float a01 = xx1 - (float) Math.floor(xx1 + 0.5f);
        float a02 = xx2 - (float) Math.floor(xx2 + 0.5f);

        m0 *= 1.79284291400159f - 0.85373472095314f * (a00 * a00 + h0 * h0);
        m1 *= 1.79284291400159f - 0.85373472095314f * (a01 * a01 + h1 * h1);
        m2 *= 1.79284291400159f - 0.85373472095314f * (a02 * a02 + h2 * h2);

        float g0 = a00 * x0x + h0 * x0y;
        float g1 = a01 * x12x + h1 * x12y;
        float g2 = a02 * x12z + h2 * x12w;
        return 130f * (m0 * g0 + m1 * g1 + m2 * g2);
    }

    private static float hash3(int x, int y, int z) {
        int h = x * 374761393 + y * 668265263 + z * 1274126177;
        h = (h ^ (h >>> 13)) * 0x85EBCA6B;
        return ((h ^ (h >>> 16)) & 0xFFFFFF) / (float) 0xFFFFFF;
    }

    // ---------------------------------------------------------------- colours

    /**
     * The three colours Negusify takes from a cover: {@code base} (the page's dark background), {@code glow} (the
     * same hue, bright) and {@code tint} (the player bar). Used when the app did not send them.
     */
    public static int[] colorsOf(BufferedImage img) {
        final int bins = 12;
        int[] n = new int[bins];
        float[] hs = new float[bins];
        float[] ss = new float[bins];
        long[] dark = new long[4];
        long[] light = new long[4];
        int colourful = 0;
        int total = 0;
        int step = Math.max(1, Math.min(img.getWidth(), img.getHeight()) / 48);
        for (int y = 0; y < img.getHeight(); y += step) {
            for (int x = 0; x < img.getWidth(); x += step) {
                int p = img.getRGB(x, y);
                int r = p >> 16 & 0xFF, g = p >> 8 & 0xFF, b = p & 0xFF;
                total++;
                float[] hsl = rgbToHsl(r, g, b);
                long[] bin = hsl[2] < 0.25f ? dark : hsl[2] > 0.65f ? light : null;
                if (bin != null) {
                    bin[0] += r;
                    bin[1] += g;
                    bin[2] += b;
                    bin[3]++;
                }
                if (hsl[1] >= 0.16f && hsl[2] >= 0.12f && hsl[2] <= 0.88f) {
                    int i = (int) Math.floor(hsl[0] / 30f) % bins;
                    if (i < 0) i += bins;
                    n[i]++;
                    hs[i] += hsl[0];
                    ss[i] += hsl[1];
                    colourful++;
                }
            }
        }
        if (total == 0 || colourful / (float) total < 0.05f) {
            long cnt = Math.max(1, dark[3] + light[3]);
            int r = (int) ((dark[0] + light[0]) / cnt);
            int g = (int) ((dark[1] + light[1]) / cnt);
            int b = (int) ((dark[2] + light[2]) / cnt);
            float l = rgbToHsl(r, g, b)[2];
            return new int[] { hslToRgb(0, 0, Math.min(0.24f, l * 0.5f)), hslToRgb(0, 0, 0.52f),
                hslToRgb(0, 0, 0.38f) };
        }
        int top = 0;
        for (int i = 1; i < bins; i++) if (n[i] > n[top]) top = i;
        float hue = hs[top] / n[top];
        float sat = ss[top] / n[top];
        int glow = hslToRgb(hue, Math.min(0.95f, sat * 1.15f), 0.52f);
        int base = hslToRgb(hue, Math.min(0.55f, sat * 0.75f), 0.11f);
        int tint = hslToRgb(hue, Math.min(0.75f, sat * 0.95f), 0.32f);
        return new int[] { base, glow, tint };
    }

    private static float[] rgbToHsl(int r8, int g8, int b8) {
        float r = r8 / 255f, g = g8 / 255f, b = b8 / 255f;
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float l = (max + min) / 2f;
        if (max == min) return new float[] { 0f, 0f, l };
        float d = max - min;
        float s = l > 0.5f ? d / (2f - max - min) : d / (max + min);
        float h;
        if (max == r) h = ((g - b) / d + (g < b ? 6f : 0f)) * 60f;
        else if (max == g) h = ((b - r) / d + 2f) * 60f;
        else h = ((r - g) / d + 4f) * 60f;
        return new float[] { h, s, l };
    }

    /** Hue in degrees, saturation and lightness 0..1, to 0xRRGGBB. */
    private static int hslToRgb(float h, float s, float l) {
        float a = s * Math.min(l, 1f - l);
        int r = Math.round(hslChannel(0, h, a, l) * 255f);
        int g = Math.round(hslChannel(8, h, a, l) * 255f);
        int b = Math.round(hslChannel(4, h, a, l) * 255f);
        return (clamp255(r) << 16) | (clamp255(g) << 8) | clamp255(b);
    }

    private static float hslChannel(int n, float h, float a, float l) {
        float k = (n + h / 30f) % 12f;
        if (k < 0) k += 12f;
        return l - a * Math.max(-1f, Math.min(k - 3f, Math.min(9f - k, 1f)));
    }

    private static int clamp255(int v) {
        return v < 0 ? 0 : v > 255 ? 255 : v;
    }
}
