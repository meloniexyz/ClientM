package com.clientm.module.impl;

import com.clientm.module.Category;
import com.clientm.module.Module;
import com.clientm.setting.IntSetting;

/**
 * Moves the fire drawn over the screen while you burn up or down. Only its position changes: the picture and its
 * animation stay the resource pack's own. See MixinItemRenderer_FireHeight.
 */
public class FireHeightModule extends Module {

    /** How far 1% moves the fire, in the units it is drawn in: at 0% its top is just below the screen. */
    private static final float PER_PERCENT = 0.006F;

    private static FireHeightModule instance;

    /** 100 is where the game draws it. Above 160 its lower edge would come into view. */
    private final IntSetting height = add(new IntSetting("height", "Height %", 60, 0, 160));

    public FireHeightModule() {
        super("fireheight", "Fire Height", Category.VISUAL, false);
        instance = this;
        addToggleKey();
    }

    @Override
    public String description() {
        return "Fire on your screen: 100% is its normal height";
    }

    /** The fire's vertical position, given the game's own. */
    public static float position(float normal) {
        FireHeightModule m = instance;
        return m != null && m.enabled ? normal + (m.height.value - 100) * PER_PERCENT : normal;
    }
}
