package com.clientm.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

/**
 * A standing player drawn in a menu, without a world or a player entity (the title screen has neither). It takes the
 * full 64 x 64 skin with every outer layer and both arm widths, also on 1.7.10, whose own model knows only 64 x 32.
 */
final class SkinModel {

    private SkinModel() {}

    /** Height of the model with the hat layer, in skin pixels. */
    static final float HEIGHT = 33F;

    /** Height of the picture being drawn from, in its own pixels: 64 for a skin, 32 for a cape. */
    private static double pictureHeight = 64;

    /**
     * @param cape      the cape on the back, or null
     * @param x         middle of the model
     * @param top       top of the hat layer
     * @param scale     GUI units per skin pixel
     * @param yaw       degrees turned around the vertical axis; 0 faces the viewer
     * @param headYaw   degrees the head is turned further than the body
     * @param headPitch degrees the head looks down
     * @param seconds   a running clock, for the arms' slow sway
     */
    static void draw(ResourceLocation skin, boolean slim, ResourceLocation cape, float x, float top, float scale,
        float yaw, float headYaw, float headPitch, float seconds) {
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        Minecraft.getMinecraft()
            .getTextureManager()
            .bindTexture(skin);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(true);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glColor4f(1F, 1F, 1F, 1F);
        GL11.glPushMatrix();
        // Model space as in the game: y down, the face towards -z. The menu's z points at the viewer.
        GL11.glTranslatef(x, top + 8.5F * scale, 200F);
        GL11.glScalef(scale, scale, -scale);
        GL11.glRotatef(yaw, 0F, 1F, 0F);

        Tessellator t = Tessellator.instance;
        int arm = slim ? 3 : 4;
        // Each part: the inner layer, then the outer one a little bigger around it
        t.startDrawingQuads();
        box(t, yaw, -4, 0, -2, 8, 12, 4, 16, 16, 0F);
        box(t, yaw, -4, 0, -2, 8, 12, 4, 16, 32, 0.25F);
        box(t, yaw, -4, 12, -2, 4, 12, 4, 0, 16, 0F);
        box(t, yaw, 0, 12, -2, 4, 12, 4, 16, 48, 0F);
        box(t, yaw, -4, 12, -2, 4, 12, 4, 0, 32, 0.25F);
        box(t, yaw, 0, 12, -2, 4, 12, 4, 0, 48, 0.25F);
        t.draw();

        GL11.glPushMatrix();
        GL11.glRotatef(headYaw, 0F, 1F, 0F);
        GL11.glRotatef(headPitch, 1F, 0F, 0F);
        t.startDrawingQuads();
        box(t, yaw + headYaw, -4, -8, -4, 8, 8, 8, 0, 0, 0F);
        box(t, yaw + headYaw, -4, -8, -4, 8, 8, 8, 32, 0, 0.5F);
        t.draw();
        GL11.glPopMatrix();

        // The arms hang and sway from the shoulders, as on a player standing still in the game
        float out = 2.9F + 2.9F * (float) Math.cos(seconds * 1.8F), fore = 2.9F * (float) Math.sin(seconds * 1.34F);
        for (int side = -1; side <= 1; side += 2) {
            boolean left = side == 1;
            GL11.glPushMatrix();
            GL11.glTranslatef(side * 5F, 2F, 0F);
            GL11.glRotatef(-side * out, 0F, 0F, 1F);
            GL11.glRotatef(-side * fore, 1F, 0F, 0F);
            float from = left ? -1F : 1F - arm;
            t.startDrawingQuads();
            box(t, yaw, from, -2, -2, arm, 12, 4, left ? 32 : 40, left ? 48 : 16, 0F);
            box(t, yaw, from, -2, -2, arm, 12, 4, left ? 48 : 40, left ? 48 : 32, 0.25F);
            t.draw();
            GL11.glPopMatrix();
        }

        if (cape != null) {
            Minecraft.getMinecraft()
                .getTextureManager()
                .bindTexture(cape);
            // Where the game hangs it on a player standing still
            GL11.glTranslatef(0F, 0F, 2F);
            GL11.glRotatef(6F + fore * 0.4F, 1F, 0F, 0F);
            GL11.glRotatef(180F, 0F, 1F, 0F);
            pictureHeight = 32;
            t.startDrawingQuads();
            box(t, yaw + 180F, -5, 0, -1, 10, 16, 1, 0, 0, 0F);
            t.draw();
            pictureHeight = 64;
        }

        GL11.glPopMatrix();
        GL11.glColor4f(1F, 1F, 1F, 1F);
        if (cull) GL11.glEnable(GL11.GL_CULL_FACE);
        if (!depth) GL11.glDisable(GL11.GL_DEPTH_TEST);
    }

    /** A box of w x h x d skin pixels with its corner at (x, y, z), grown by g; its picture starts at (u, v). */
    private static void box(Tessellator t, float yaw, float x, float y, float z, int w, int h, int d, int u, int v,
        float g) {
        float x1 = x - g, y1 = y - g, z1 = z - g, x2 = x + w + g, y2 = y + h + g, z2 = z + d + g;
        float s = (float) Math.sin(Math.toRadians(yaw)), c = (float) Math.cos(Math.toRadians(yaw));
        int side = v + d, low = v + d + h;
        // Each side is lit by how much it faces the viewer
        shade(t, c);
        quad(t, x1, z1, x2, z1, y1, y2, u + d, u + d + w, side, low); // front
        shade(t, -c);
        quad(t, x2, z2, x1, z2, y1, y2, u + 2 * d + w, u + 2 * d + 2 * w, side, low); // back
        shade(t, -s);
        quad(t, x1, z2, x1, z1, y1, y2, u, u + d, side, low); // the player's right
        shade(t, s);
        quad(t, x2, z1, x2, z2, y1, y2, u + d + w, u + 2 * d + w, side, low); // the player's left
        t.setColorOpaque_F(1F, 1F, 1F);
        flat(t, x1, x2, z2, z1, y1, u + d, u + d + w, v, v + d); // top
        t.setColorOpaque_F(0.5F, 0.5F, 0.5F);
        flat(t, x1, x2, z2, z1, y2, u + d + w, u + d + 2 * w, v, v + d); // bottom
    }

    private static void shade(Tessellator t, float facing) {
        float light = 0.62F + 0.38F * Math.max(0F, facing);
        t.setColorOpaque_F(light, light, light);
    }

    /** An upright side from (xa, za) to (xb, zb). */
    private static void quad(Tessellator t, float xa, float za, float xb, float zb, float y1, float y2, int u1, int u2,
        int v1, int v2) {
        t.addVertexWithUV(xa, y1, za, u1 / 64.0, v1 / pictureHeight);
        t.addVertexWithUV(xa, y2, za, u1 / 64.0, v2 / pictureHeight);
        t.addVertexWithUV(xb, y2, zb, u2 / 64.0, v2 / pictureHeight);
        t.addVertexWithUV(xb, y1, zb, u2 / 64.0, v1 / pictureHeight);
    }

    /** A level side: v1 at za, v2 at zb. */
    private static void flat(Tessellator t, float x1, float x2, float za, float zb, float y, int u1, int u2, int v1,
        int v2) {
        t.addVertexWithUV(x1, y, za, u1 / 64.0, v1 / pictureHeight);
        t.addVertexWithUV(x1, y, zb, u1 / 64.0, v2 / pictureHeight);
        t.addVertexWithUV(x2, y, zb, u2 / 64.0, v2 / pictureHeight);
        t.addVertexWithUV(x2, y, za, u2 / 64.0, v1 / pictureHeight);
    }
}
