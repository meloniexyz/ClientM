package com.kangetsulyrics.port;

import net.minecraft.client.renderer.vertex.VertexFormat;

/** 1.8.9: the game's own vertex formats. */
public final class DefaultVertexFormats {

    public static final DefaultVertexFormats POSITION_COLOR =
        new DefaultVertexFormats(net.minecraft.client.renderer.vertex.DefaultVertexFormats.POSITION_COLOR);
    public static final DefaultVertexFormats POSITION_TEX_COLOR =
        new DefaultVertexFormats(net.minecraft.client.renderer.vertex.DefaultVertexFormats.POSITION_TEX_COLOR);
    public static final DefaultVertexFormats PARTICLE_POSITION_TEX_COLOR_LMAP =
        new DefaultVertexFormats(net.minecraft.client.renderer.vertex.DefaultVertexFormats.PARTICLE_POSITION_TEX_COLOR_LMAP);

    final VertexFormat format;

    private DefaultVertexFormats(VertexFormat format) {
        this.format = format;
    }
}
