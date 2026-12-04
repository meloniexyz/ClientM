package com.kangetsulyrics.port;

/** 1.8.9: front end over the game's own Tessellator. */
public final class Tessellator {

    private static final Tessellator INSTANCE = new Tessellator();
    private final WorldRenderer renderer = new WorldRenderer();

    public static Tessellator getInstance() { return INSTANCE; }

    public WorldRenderer getWorldRenderer() { return renderer; }

    public void draw() { net.minecraft.client.renderer.Tessellator.getInstance().draw(); }
}
