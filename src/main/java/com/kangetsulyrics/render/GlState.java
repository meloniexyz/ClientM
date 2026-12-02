package com.kangetsulyrics.render;

import org.lwjgl.opengl.GL11;

/**
 * Saves the OpenGL state before the mod draws anything and puts it back afterwards.
 *
 * <p>
 * The mod draws inside passes the game owns — the sky pass, the end of the world pass, the HUD — and fixed-function
 * OpenGL is one big pile of global switches. Leaving a single one changed, depth testing above all, corrupts
 * everything the game draws for the rest of the frame. Rather than trying to remember what each path touched, every
 * entry point brackets itself with {@link #push()} and {@link #pop()}, which hand the job to the driver.
 */
public final class GlState {

    /** Everything the mod ever touches: the enable switches, depth, blending, colour, texture binding, fog. */
    private static final int MASK = GL11.GL_ENABLE_BIT | GL11.GL_DEPTH_BUFFER_BIT
        | GL11.GL_COLOR_BUFFER_BIT
        | GL11.GL_CURRENT_BIT
        | GL11.GL_TEXTURE_BIT
        | GL11.GL_LIGHTING_BIT
        | GL11.GL_FOG_BIT
        | GL11.GL_POLYGON_BIT
        | GL11.GL_SCISSOR_BIT;

    private GlState() {}

    public static void push() {
        GL11.glPushAttrib(MASK);
    }

    public static void pop() {
        GL11.glPopAttrib();
        // glPopAttrib does not touch the matrices; callers push and pop those themselves.
    }

    /** The state the mod's own drawing wants: flat, blended, unlit text and quads. */
    public static void forDrawing(boolean depthTest) {
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glDisable(GL11.GL_FOG);
        GL11.glDisable(GL11.GL_CULL_FACE);
        if (depthTest) {
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(true);
        } else {
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(false);
        }
        GL11.glColor4f(1f, 1f, 1f, 1f);
    }
}
