package com.clientm.module.impl;

import com.clientm.module.Category;
import com.clientm.module.Module;
import com.clientm.setting.IntSetting;

/**
 * Lights up dark places: caves, night and unlit builds. It mixes white into the lightmap (the small picture the game
 * looks up every light level in): at 100% everything looks as bright as noon, lower keeps some of the shadows. The
 * brightness option in options.txt stays as the player set it, and lightmaps from resource packs are covered too. See
 * MixinEntityRenderer_Fullbright.
 */
public class FullbrightModule extends Module {

    private static FullbrightModule instance;

    private final IntSetting brightness = add(new IntSetting("brightness", "Brightness %", 100, 0, 100));

    public FullbrightModule() {
        super("fullbright", "Fullbright", Category.VISUAL, false);
        instance = this;
        addToggleKey();
    }

    @Override
    public String description() {
        return "See in the dark: how bright caves and night get";
    }

    /** True while the lightmap needs brightening. */
    public static boolean active() {
        FullbrightModule m = instance;
        return m != null && m.enabled && m.brightness.value > 0;
    }

    /** Mixes white into the finished lightmap's colours. */
    public static void brighten(int[] lightmapColors) {
        int percent = instance.brightness.value;
        for (int i = 0; i < lightmapColors.length; i++) {
            int c = lightmapColors[i];
            lightmapColors[i] = 0xFF000000 | lift(c >> 16 & 255, percent) << 16
                | lift(c >> 8 & 255, percent) << 8
                | lift(c & 255, percent);
        }
    }

    private static int lift(int channel, int percent) {
        return channel + (255 - channel) * percent / 100;
    }
}
