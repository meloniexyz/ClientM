package com.clientm.module.impl;

import com.clientm.module.Category;
import com.clientm.module.Module;

/**
 * The game moves the inventory to the right whenever a potion effect is active. This keeps it in the middle of the
 * screen, so slots are always in the same place. See MixinInventoryEffectRenderer_Centred: 1.7.10 moves it once when
 * the inventory opens, 1.8.9 again on every tick.
 */
public class CentredInventoryModule extends Module {

    private static CentredInventoryModule instance;

    public CentredInventoryModule() {
        super("centredinventory", "Centred Inventory", Category.VISUAL, true);
        instance = this;
    }

    @Override
    public String description() {
        return "Potion effects no longer shift the inventory";
    }

    public static boolean active() {
        return instance != null && instance.enabled;
    }
}
