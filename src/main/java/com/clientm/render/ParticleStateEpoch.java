package com.clientm.render;

/**
 * Angelica reads the graphics state (texture, blending, depth writes) again for every particle it batches, although it
 * only changes at a few places: when a particle layer starts or ends, when a batch is drawn, when a particle that
 * Angelica cannot describe draws itself, and when a run of see-through particles starts or ends. Those places bump
 * this counter; while it is unchanged, the last reading is reused (MixinParticleRenderState_Cache).
 *
 * Fight benchmark (2026-12-12): the reading went from 2.3% to 0.2% of the game thread. Four alternating runs: average
 * 3326 vs 3343 FPS (within noise), 1% low 1069 vs 1041, 0.1% low 611 vs 551.
 */
public final class ParticleStateEpoch {

    /** CLIENTM_PARTICLE_CACHE=0 reads the state for every particle, as Angelica does. */
    public static final boolean OFF = "0".equals(System.getenv("CLIENTM_PARTICLE_CACHE"));

    /** Bumped wherever the graphics state may have changed between two particles. */
    public static int epoch;

    private ParticleStateEpoch() {}

    public static void changed() {
        epoch++;
    }
}
