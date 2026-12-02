package com.kangetsulyrics.port;

/** 1.8.9-style Tessellator front end over the 1.7.10 Tessellator. */
public final class Tessellator {

    private static final Tessellator INSTANCE = new Tessellator();
    private final WorldRenderer renderer = new WorldRenderer();

    public static Tessellator getInstance() { return INSTANCE; }

    public WorldRenderer getWorldRenderer() { return renderer; }

    public void draw() { net.minecraft.client.renderer.Tessellator.instance.draw(); }
}
