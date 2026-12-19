package com.clientm.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderManager;

import org.lwjgl.opengl.GL11;

/**
 * Text and light beams at places in the world, seen through walls and the same size at any distance. Places beyond
 * {@link #NEAR} are drawn that far away in the same direction, so the render distance does not cut them off.
 * Everything goes between {@link #begin} and {@link #end}, while the world is being finished (RenderWorldLastEvent).
 */
public final class WorldLabels {

    /** Inside the far plane even at the shortest render distance. */
    private static final double NEAR = 60;

    /** The eyes of whoever the camera follows, in the world and above the origin that the world is drawn from. */
    private static double eyeX, eyeY, eyeZ, eyeUp;

    private WorldLabels() {}

    public static void begin() {
        eyeUp = 0;
        // #if MC189
        // $$ eyeUp = Minecraft.getMinecraft().getRenderViewEntity().getEyeHeight();
        // #endif
        RenderManager rm = RenderManager.instance;
        eyeX = rm.viewerPosX;
        eyeY = rm.viewerPosY + eyeUp;
        eyeZ = rm.viewerPosZ;
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_FOG);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDepthMask(false);
        blend();
    }

    public static void end() {
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glDepthMask(true);
        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glColor4f(1F, 1F, 1F, 1F);
    }

    private static void blend() {
        GL11.glEnable(GL11.GL_BLEND);
        OpenGlHelper.glBlendFunc(770, 771, 1, 0);
    }

    /** One line of text on a dark box, standing on the given place. size: 1 is about a nametag 8 blocks away. */
    public static void label(String text, double x, double y, double z, int rgb, float size) {
        double dx = x - eyeX, dy = y - eyeY, dz = z - eyeZ;
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (dist > NEAR) {
            double k = NEAR / dist;
            dx *= k;
            dy *= k;
            dz *= k;
            dist = NEAR;
        }
        float scale = (float) Math.max(dist, 6) * 0.0033F * size;
        RenderManager rm = RenderManager.instance;
        FontRenderer font = Minecraft.getMinecraft().fontRenderer;
        GL11.glPushMatrix();
        GL11.glTranslatef((float) dx, (float) (dy + eyeUp), (float) dz);
        GL11.glRotatef(-rm.playerViewY, 0F, 1F, 0F);
        // Seen from the front, the camera tilts the other way than the player looks
        boolean front = Minecraft.getMinecraft().gameSettings.thirdPersonView == 2;
        GL11.glRotatef(front ? -rm.playerViewX : rm.playerViewX, 1F, 0F, 0F);
        GL11.glScalef(-scale, -scale, scale);
        int w = font.getStringWidth(text), left = -w / 2;
        Gui.drawRect(left - 2, -11, left + w + 2, 0, 0x60000000);
        blend(); // drawRect switches it off
        font.drawString(text, left, -9, 0xFF000000 | rgb);
        GL11.glPopMatrix();
    }

    /** A beam of light from the bottom to the top of the world. */
    public static void beam(double x, double z, int rgb) {
        double dx = x - eyeX, dz = z - eyeZ;
        double dist = Math.sqrt(dx * dx + dz * dz);
        if (dist < 1.5) return; // standing in it
        double k = dist > NEAR ? NEAR / dist : 1;
        // Across the line of sight, so the beam always shows its full width
        double half = Math.max(0.12, dist * k * 0.005);
        double ax = -dz / dist * half, az = dx / dist * half;
        dx *= k;
        dz *= k;
        double bottom = -eyeY * k + eyeUp, top = (256 - eyeY) * k + eyeUp;
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        blend();
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        t.setColorRGBA_I(rgb, 110);
        t.addVertex(dx - ax, bottom, dz - az);
        t.addVertex(dx + ax, bottom, dz + az);
        t.addVertex(dx + ax, top, dz + az);
        t.addVertex(dx - ax, top, dz - az);
        t.draw();
        GL11.glEnable(GL11.GL_TEXTURE_2D);
    }
}
