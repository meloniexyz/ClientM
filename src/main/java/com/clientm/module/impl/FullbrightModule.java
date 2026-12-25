package com.clientm.module.impl;

import java.util.Arrays;

import com.clientm.module.Category;
import com.clientm.module.Module;

/**
 * Shows everything at full light: caves, night and unlit builds look as bright as noon. It fills the lightmap (the
 * small picture the game looks up every light level in) with white, so the brightness option in options.txt stays as
 * the player set it, and custom lightmaps from resource packs are covered too. See MixinEntityRenderer_Fullbright.
 */
public class FullbrightModule extends Module {

    private static FullbrightModule instance;

    public FullbrightModule() {
        super("fullbright", "Fullbright", Category.VISUAL, false);
        instance = this;
        addToggleKey();
    }

    @Override
    public String description() {
        return "See in the dark: caves and night at full light";
    }

    /** Fills the lightmap's colours when Fullbright is on. False when the game should work them out as usual. */
    public static boolean fill(int[] lightmapColors) {
        FullbrightModule m = instance;
        if (m == null || !m.enabled) return false;
        Arrays.fill(lightmapColors, 0xFFFFFFFF);
        return true;
    }
}
