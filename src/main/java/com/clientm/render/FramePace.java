package com.clientm.render;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

import com.clientm.ClientM;

/**
 * "Even out frame times" (Fast Frame Submit): see com.clientm.vulkan.GlFramePacer. CLIENTM_GL_PACE=N forces a marker
 * every N frames (0: off).
 */
public final class FramePace {

    private static final int DEPTH = depth();
    private static MethodHandle frame;
    private static boolean looked, broken;

    private FramePace() {}

    /** A marker every 3 frames: tested against 2, 4 and 8 on the fight, walk and fly routes. */
    private static final int DEFAULT_EVERY = 3;
    /** While OBS is open: a marker every frame, so at most about two frames wait in the graphics card's queue. */
    private static final int OBS_EVERY = 1;
    private static int lastEvery = -1;

    private static int depth() {
        try {
            return Integer.parseInt(System.getenv("CLIENTM_GL_PACE"));
        } catch (Exception e) {
            return -1;
        }
    }

    /** At the end of every frame in a world, shown or not. */
    public static void frame() {
        int every = DEPTH >= 0 ? DEPTH
            : com.clientm.module.impl.FrameSubmitModule.makeRoomForObs() ? OBS_EVERY
                : com.clientm.module.impl.FrameSubmitModule.evenFrames() ? DEFAULT_EVERY : 0;
        if (every <= 0 || broken || !GlFastFrame.inWorld()) return;
        try {
            if (!looked) {
                looked = true;
                frame = MethodHandles.publicLookup()
                    .findStatic(
                        Class.forName("com.clientm.vulkan.GlFramePacer"),
                        "frame",
                        MethodType.methodType(void.class, int.class));
            }
            if (every != lastEvery) {
                lastEvery = every;
                ClientM.LOG.info("Frames are paced against the graphics card every {} frames", every);
            }
            frame.invokeExact(every);
        } catch (Throwable t) {
            broken = true;
            ClientM.LOG.warn("Frame pacing stopped: {}", t.toString());
        }
    }
}
