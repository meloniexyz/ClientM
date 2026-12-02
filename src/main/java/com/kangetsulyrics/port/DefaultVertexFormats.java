package com.kangetsulyrics.port;

/** The 1.8.9 vertex formats the mod uses, as flags for {@link WorldRenderer}. */
public final class DefaultVertexFormats {

    public static final DefaultVertexFormats POSITION_COLOR = new DefaultVertexFormats(false, true, false);
    public static final DefaultVertexFormats POSITION_TEX_COLOR = new DefaultVertexFormats(true, true, false);
    public static final DefaultVertexFormats PARTICLE_POSITION_TEX_COLOR_LMAP = new DefaultVertexFormats(true, true, true);

    final boolean tex, color, light;

    private DefaultVertexFormats(boolean tex, boolean color, boolean light) {
        this.tex = tex;
        this.color = color;
        this.light = light;
    }
}
