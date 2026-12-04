package com.kangetsulyrics.port;

/** 1.8.9: forwards to the game's own WorldRenderer, which has this exact API. */
public final class WorldRenderer {

    private static net.minecraft.client.renderer.WorldRenderer w() {
        return net.minecraft.client.renderer.Tessellator.getInstance().getWorldRenderer();
    }

    public void begin(int mode, DefaultVertexFormats format) { w().begin(mode, format.format); }

    public void setTranslation(double x, double y, double z) { w().setTranslation(x, y, z); }

    public WorldRenderer pos(double x, double y, double z) { w().pos(x, y, z); return this; }

    public WorldRenderer tex(double u, double v) { w().tex(u, v); return this; }

    public WorldRenderer color(int r, int g, int b, int a) { w().color(r, g, b, a); return this; }

    public WorldRenderer color(float r, float g, float b, float a) { w().color(r, g, b, a); return this; }

    public WorldRenderer lightmap(int sky, int block) { w().lightmap(sky, block); return this; }

    public void endVertex() { w().endVertex(); }
}
