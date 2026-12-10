package com.clientm.module.impl;

import com.clientm.module.Category;
import com.clientm.module.Module;
import com.clientm.setting.IntSetting;

/**
 * Shows only part of the particles the game spawns. Each particle costs CPU time every frame while it lives, and a
 * fight keeps a few hundred alive (crits mostly): at 50% that is about 3.5% more frames per second. The kept ones are
 * spread evenly, so every hit still shows its crits. The hook is in {@code MixinEffectRenderer_Amount}.
 */
public class ParticlesModule extends Module {

    private static ParticlesModule instance;

    private final IntSetting amount = add(new IntSetting("amount", "Particle amount (%)", 50, 10, 100));

    /** Bench aid: CLIENTM_PARTICLE_AMOUNT overrides the setting. */
    private static final int AMOUNT_OVERRIDE = parseOverride();

    /** Every new particle adds the amount; one is kept per 100. */
    private static int owed;

    public ParticlesModule() {
        super("particles", "Particles", Category.PERFORMANCE, false);
        instance = this;
    }

    @Override
    public String description() {
        return "Show fewer particles for more FPS in fights";
    }

    /** Whether a new particle should be shown. */
    public static boolean keepParticle() {
        ParticlesModule m = instance;
        int pct = AMOUNT_OVERRIDE > 0 ? AMOUNT_OVERRIDE : m != null && m.enabled ? m.amount.value : 100;
        if (pct >= 100) return true;
        owed += pct;
        if (owed < 100) return false;
        owed -= 100;
        return true;
    }

    private static int parseOverride() {
        try {
            return Math.max(1, Math.min(100, Integer.parseInt(System.getenv("CLIENTM_PARTICLE_AMOUNT"))));
        } catch (Exception e) {
            return 0;
        }
    }
}
