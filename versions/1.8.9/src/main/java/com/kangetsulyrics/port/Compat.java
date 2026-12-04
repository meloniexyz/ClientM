package com.kangetsulyrics.port;

import net.minecraft.entity.Entity;
import net.minecraft.util.Vec3;

/** 1.8.9: these exist on the game's own classes. */
public final class Compat {

    private Compat() {}

    public static Vec3 getPositionEyes(Entity e, float pt) {
        return e.getPositionEyes(pt);
    }

    public static int drawString(net.minecraft.client.gui.FontRenderer fr, String text, float x, float y, int color, boolean shadow) {
        return fr.drawString(text, x, y, color, shadow);
    }
}
