package com.kangetsulyrics.port;

/** 1.8.9 WorldRenderer vertex builder, feeding the 1.7.10 Tessellator one vertex at a time. */
public final class WorldRenderer {

    private DefaultVertexFormats format = DefaultVertexFormats.POSITION_COLOR;
    private double x, y, z, u, v;
    private int r = 255, g = 255, b = 255, a = 255, light;

    private static net.minecraft.client.renderer.Tessellator t() {
        return net.minecraft.client.renderer.Tessellator.instance;
    }

    public void begin(int mode, DefaultVertexFormats format) {
        this.format = format;
        t().startDrawing(mode);
    }

    public void setTranslation(double x, double y, double z) { t().setTranslation(x, y, z); }

    public WorldRenderer pos(double x, double y, double z) {
        this.x = x;
        this.y = y;
        this.z = z;
        return this;
    }

    public WorldRenderer tex(double u, double v) {
        this.u = u;
        this.v = v;
        return this;
    }

    public WorldRenderer color(int r, int g, int b, int a) {
        this.r = r;
        this.g = g;
        this.b = b;
        this.a = a;
        return this;
    }

    public WorldRenderer color(float r, float g, float b, float a) {
        return color((int) (r * 255.0F), (int) (g * 255.0F), (int) (b * 255.0F), (int) (a * 255.0F));
    }

    /** 1.8 takes the sky and block halves of the packed light value separately. */
    public WorldRenderer lightmap(int sky, int block) {
        this.light = sky << 16 | block;
        return this;
    }

    public void endVertex() {
        net.minecraft.client.renderer.Tessellator t = t();
        if (format.color) t.setColorRGBA(r, g, b, a);
        if (format.light) t.setBrightness(light);
        if (format.tex) t.addVertexWithUV(x, y, z, u, v);
        else t.addVertex(x, y, z);
    }
}
