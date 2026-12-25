package com.clientm.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;

import org.lwjgl.opengl.GL11;

import com.clientm.module.impl.NametagColoursModule;
import com.clientm.module.impl.NametagsModule;
import com.clientm.module.impl.TexturedBackgroundsModule;
import com.clientm.net.ApolloNametags;

/**
 * Nametags of several lines, from the server ({@link ApolloNametags}): the faction above the name on HCF servers. The
 * bottom line is drawn by the game in place of its own nametag, by the same rules (distance, sneaking, invisible
 * players); the lines over it are added from the mixins.
 */
public final class NametagLines {

    /** From one line to the next: what the game itself leaves between a name and the score under it. */
    private static final double STEP = 9 * 1.15 * 0.016666668 * 1.6;
    private static final String[] NONE = {};

    private NametagLines() {}

    private static String[] lines(Entity entity) {
        return NametagsModule.serverLines() ? ApolloNametags.lines(entity) : null;
    }

    /** The server asks for no nametag on this player. */
    public static boolean hidden(Entity entity) {
        String[] lines = lines(entity);
        return lines != null && lines.length == 0;
    }

    /** What the game writes as the nametag; tag is its own text. */
    public static String name(EntityLivingBase entity, String tag) {
        String[] lines = lines(entity);
        if (lines == null || lines.length == 0) return NametagColoursModule.recolour(entity, tag);
        return coloured(entity, lines[lines.length - 1]);
    }

    /** The lines over the bottom one, from the lowest up. */
    public static String[] above(EntityLivingBase entity) {
        String[] lines = lines(entity);
        if (lines == null || lines.length < 2) return NONE;
        String[] out = new String[lines.length - 1];
        for (int i = 0; i < out.length; i++) out[i] = coloured(entity, lines[out.length - 1 - i]);
        return out;
    }

    /** How much higher than an ordinary nametag this one reaches when i lines are over the bottom one, in blocks. */
    public static double height(int i) {
        return i * STEP;
    }

    /** The same, for this player's nametag. */
    public static double height(Entity entity) {
        String[] lines = lines(entity);
        return lines == null ? 0 : height(Math.max(0, lines.length - 1));
    }

    /** Nametag Colours changes the line with the name; the faction keeps the server's colours. */
    private static String coloured(EntityLivingBase entity, String line) {
        return line.contains(entity.getCommandSenderName()) ? NametagColoursModule.recolour(entity, line) : line;
    }

    /**
     * The lines over the name of a sneaking player. Called right before the game writes that name, so its place, size
     * and faintness are set up already, and walls hide these lines as they hide the name.
     */
    public static void drawSneaking(EntityLivingBase entity) {
        String[] above = above(entity);
        FontRenderer font = Minecraft.getMinecraft().fontRenderer;
        for (int i = 0; i < above.length; i++) {
            int half = font.getStringWidth(above[i]) / 2, y = -10 * (i + 1);
            if (!TexturedBackgroundsModule.skipNametagBox()) {
                GL11.glDepthMask(false);
                GL11.glDisable(GL11.GL_TEXTURE_2D);
                Tessellator t = Tessellator.instance;
                t.startDrawingQuads();
                t.setColorRGBA_F(0F, 0F, 0F, 0.25F);
                t.addVertex(-half - 1, y - 1, 0);
                t.addVertex(-half - 1, y + 8, 0);
                t.addVertex(half + 1, y + 8, 0);
                t.addVertex(half + 1, y - 1, 0);
                t.draw();
                GL11.glEnable(GL11.GL_TEXTURE_2D);
                GL11.glDepthMask(true);
            }
            font.drawString(above[i], -half, y, 0x20FFFFFF);
        }
    }
}
