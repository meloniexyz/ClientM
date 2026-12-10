package com.clientm.module.impl;

import com.clientm.module.Category;
import com.clientm.module.Module;

/**
 * Draws players and their armour as GPU instances, all of them in a few draws per frame, instead of vanilla's model
 * walk one part at a time. See com.clientm.render.players.NativePlayers.
 */
public class NativePlayersModule extends Module {

    private static NativePlayersModule instance;

    public NativePlayersModule() {
        super("nativeplayers", "Fast Player Rendering", Category.PERFORMANCE, true);
        instance = this;
    }

    @Override
    public String description() {
        return "Draws players and armour in a few batched draws instead of one model part at a time";
    }

    /** Development aid for A/B benchmarks: CLIENTM_NATIVE_PLAYERS=0 forces vanilla's path. */
    private static final boolean FORCED_OFF = "0".equals(System.getenv("CLIENTM_NATIVE_PLAYERS"));

    public static boolean on() {
        NativePlayersModule m = instance;
        return m != null && m.enabled && !FORCED_OFF;
    }
}
