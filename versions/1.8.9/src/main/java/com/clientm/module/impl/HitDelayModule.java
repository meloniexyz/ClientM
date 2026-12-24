package com.clientm.module.impl;

import com.clientm.module.Category;
import com.clientm.module.Module;

/**
 * After a click that hits nothing, 1.8 ignores the attack button for up to 10 ticks (half a second), in survival and
 * adventure mode. With this on, a missed click blocks nothing. See MixinMinecraft_HitDelay.
 */
public class HitDelayModule extends Module {

    private static HitDelayModule instance;

    public HitDelayModule() {
        super("hitdelay", "No Hit Delay", Category.MOVEMENT, true);
        instance = this;
    }

    @Override
    public String description() {
        return "Missing a swing no longer blocks your next clicks";
    }

    /** How many ticks a missed click blocks the next ones, given the game's own number. */
    public static int afterMiss(int vanilla) {
        HitDelayModule m = instance;
        return m != null && m.enabled ? 0 : vanilla;
    }
}
