package com.kangetsulyrics.port;

import net.minecraft.entity.Entity;
import net.minecraft.util.Vec3;

/** 1.8.9 entity helpers that 1.7.10 lacks. */
public final class Compat {

    private Compat() {}

    /** Entity.getPositionEyes(partialTicks): interpolated feet position plus eye height. */
    public static Vec3 getPositionEyes(Entity e, float pt) {
        double x = e.prevPosX + (e.posX - e.prevPosX) * pt;
        double y = e.prevPosY + (e.posY - e.prevPosY) * pt;
        double z = e.prevPosZ + (e.posZ - e.prevPosZ) * pt;
        // 1.7.10 keeps the local player's posY at eye level, other entities at the feet
        double feet = y - (e.posY - e.boundingBox.minY);
        double eye = e instanceof net.minecraft.entity.player.EntityPlayer ? 1.62 : e.getEyeHeight();
        return Vec3.createVectorHelper(x, feet + eye, z);
    }

    /** FontRenderer.drawString(String, float, float, int, boolean): 1.7.10 only takes int positions, so translate by the float. */
    public static int drawString(net.minecraft.client.gui.FontRenderer fr, String text, float x, float y, int color, boolean shadow) {
        org.lwjgl.opengl.GL11.glPushMatrix();
        org.lwjgl.opengl.GL11.glTranslatef(x, y, 0.0F);
        int end = fr.drawString(text, 0, 0, color, shadow);
        org.lwjgl.opengl.GL11.glPopMatrix();
        return (int) x + end;
    }
}
