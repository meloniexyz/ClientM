package com.clientm.module.impl;

import net.minecraft.client.entity.EntityPlayerSP;

import com.clientm.module.Category;
import com.clientm.module.Module;

/**
 * 1.8 finds what you are aiming at with the head's yaw, which only follows the mouse once per game tick. A click was
 * therefore checked against where you looked up to 50 ms earlier, left to right only; up and down was always current.
 * With this on, both are current, as in 1.7. See MixinEntityLivingBase_AimDelay.
 */
public class AimDelayModule extends Module {

    private static AimDelayModule instance;

    public AimDelayModule() {
        super("aimdelay", "No Aim Delay", Category.MOVEMENT, true);
        instance = this;
    }

    @Override
    public String description() {
        return "Hits land where your crosshair is now, not up to 50 ms ago";
    }

    /** Whether this entity's look should follow the mouse right away: only ever your own player. */
    public static boolean appliesTo(Object entity) {
        AimDelayModule m = instance;
        return m != null && m.enabled && entity instanceof EntityPlayerSP;
    }
}
