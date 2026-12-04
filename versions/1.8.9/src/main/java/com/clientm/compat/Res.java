package com.clientm.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;

/** 1.8.9: ScaledResolution reads the window size itself; the shared code's (mc, width, height) form lands here. */
public final class Res {

    private Res() {}

    public static ScaledResolution of(Minecraft mc, int width, int height) {
        return new ScaledResolution(mc);
    }
}
