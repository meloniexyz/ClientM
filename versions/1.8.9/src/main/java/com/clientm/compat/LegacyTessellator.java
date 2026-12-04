package com.clientm.compat;

import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.renderer.vertex.VertexFormat;

import org.lwjgl.opengl.GL11;

/**
 * 1.8.9 stand-in for the 1.7 Tessellator API that the shared code draws with (startDrawingQuads, setColorRGBA_F,
 * setBrightness, addVertexWithUV, draw). 1.8's WorldRenderer needs its vertex format up front, while 1.7 code says
 * what a vertex has as it goes, so vertices are collected here and handed over on draw() in the matching format.
 * The 1.8.9 build points every shared "Tessellator.instance" here.
 */
public final class LegacyTessellator {

    public static final LegacyTessellator instance = new LegacyTessellator();

    private int mode = GL11.GL_QUADS;
    private boolean hasTex, hasColor, hasLight;
    private double tx, ty, tz;
    private double u, v;
    private int color = 0xFFFFFFFF; // RGBA, R in the top byte
    private int light;

    private int count;
    private double[] pos = new double[3 * 64];
    private double[] uv = new double[2 * 64];
    private int[] colors = new int[64];
    private int[] lights = new int[64];

    private LegacyTessellator() {}

    public void startDrawingQuads() {
        startDrawing(GL11.GL_QUADS);
    }

    public void startDrawing(int mode) {
        this.mode = mode;
        count = 0;
        hasTex = hasColor = hasLight = false;
        color = 0xFFFFFFFF;
    }

    public void setTranslation(double x, double y, double z) {
        tx = x;
        ty = y;
        tz = z;
    }

    public void addTranslation(float x, float y, float z) {
        tx += x;
        ty += y;
        tz += z;
    }

    public void setColorRGBA_F(float r, float g, float b, float a) {
        setColorRGBA((int) (r * 255f), (int) (g * 255f), (int) (b * 255f), (int) (a * 255f));
    }

    public void setColorOpaque_F(float r, float g, float b) {
        setColorRGBA_F(r, g, b, 1f);
    }

    public void setColorRGBA(int r, int g, int b, int a) {
        hasColor = true;
        color = clamp(r) << 24 | clamp(g) << 16 | clamp(b) << 8 | clamp(a);
    }

    public void setColorOpaque(int r, int g, int b) {
        setColorRGBA(r, g, b, 255);
    }

    public void setColorOpaque_I(int rgb) {
        setColorRGBA(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, 255);
    }

    public void setColorRGBA_I(int rgb, int a) {
        setColorRGBA(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, a);
    }

    public void setBrightness(int brightness) {
        hasLight = true;
        light = brightness;
    }

    public void setTextureUV(double u, double v) {
        hasTex = true;
        this.u = u;
        this.v = v;
    }

    public void addVertexWithUV(double x, double y, double z, double u, double v) {
        setTextureUV(u, v);
        addVertex(x, y, z);
    }

    public void addVertex(double x, double y, double z) {
        if (count == colors.length) grow();
        int i = count++;
        pos[i * 3] = x + tx;
        pos[i * 3 + 1] = y + ty;
        pos[i * 3 + 2] = z + tz;
        uv[i * 2] = u;
        uv[i * 2 + 1] = v;
        colors[i] = color;
        lights[i] = light;
    }

    private void grow() {
        int n = colors.length * 2;
        pos = java.util.Arrays.copyOf(pos, n * 3);
        uv = java.util.Arrays.copyOf(uv, n * 2);
        colors = java.util.Arrays.copyOf(colors, n);
        lights = java.util.Arrays.copyOf(lights, n);
    }

    /** Draws what was collected. Returns the vertex count (1.7 returned the byte size; nothing uses it). */
    public int draw() {
        int n = count;
        count = 0;
        if (n == 0) return 0;
        // Light needs the particle format, which also has texture and colour slots (filled with defaults if unused).
        boolean tex = hasTex || hasLight, col = hasColor || hasLight;
        VertexFormat format = hasLight ? DefaultVertexFormats.PARTICLE_POSITION_TEX_COLOR_LMAP
            : tex && col ? DefaultVertexFormats.POSITION_TEX_COLOR
                : tex ? DefaultVertexFormats.POSITION_TEX
                    : col ? DefaultVertexFormats.POSITION_COLOR : DefaultVertexFormats.POSITION;
        Tessellator t = Tessellator.getInstance();
        WorldRenderer w = t.getWorldRenderer();
        w.begin(mode, format);
        for (int i = 0; i < n; i++) {
            w.pos(pos[i * 3], pos[i * 3 + 1], pos[i * 3 + 2]);
            if (tex) w.tex(uv[i * 2], uv[i * 2 + 1]);
            if (col) {
                int c = colors[i];
                w.color(c >>> 24, c >> 16 & 255, c >> 8 & 255, c & 255);
            }
            if (hasLight) w.lightmap(lights[i] >> 16 & 65535, lights[i] & 65535);
            w.endVertex();
        }
        t.draw();
        return n;
    }

    private static int clamp(int c) {
        return c < 0 ? 0 : c > 255 ? 255 : c;
    }
}
