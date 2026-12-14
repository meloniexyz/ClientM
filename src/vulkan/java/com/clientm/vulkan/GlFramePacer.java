package com.clientm.vulkan;

import org.lwjgl.opengl.GL32C;

import me.eigenraven.lwjgl3ify.api.Lwjgl3Aware;

/**
 * OpenGL: keeps the game at most a few frames ahead of the graphics card. Frames that are not handed to Windows have no
 * swap to pace them, so on a light scene the game can run far ahead and then wait a whole millisecond at the next
 * shown frame; waiting a little at every frame instead keeps the frame times even.
 */
@Lwjgl3Aware
public final class GlFramePacer {

    private static long[] fences;
    private static int next;
    public static long waitNanos, frames, waits, pauses;

    private GlFramePacer() {}

    private static int count, doneStreak;
    private static long pausedUntil;
    /** Markers in a row that were already done before the pause starts (the game is the slower side). */
    private static final int STREAK = streak();

    private static int streak() {
        try {
            return Integer.parseInt(System.getenv("CLIENTM_PACE_STREAK"));
        } catch (Exception e) {
            return 24;
        }
    }

    private static final long PAUSE_NANOS = pauseMs() * 1_000_000L;

    private static long pauseMs() {
        try {
            return Long.parseLong(System.getenv("CLIENTM_PACE_PAUSE_MS"));
        } catch (Exception e) {
            return 10;
        }
    }

    /**
     * At the end of every frame, shown or not. Every {@code every} frames a marker goes into the graphics card's queue,
     * after waiting for the marker from two markers back: at most about 2 x every frames ahead. Markers cost the driver
     * real time, so while they keep turning out already done, pacing pauses for 10 ms at a time
     * (CLIENTM_PACE_PAUSE_MS).
     */
    public static void frame(int every) {
        if (fences == null) fences = new long[2];
        if (++count < every) return;
        count = 0;
        if (pausedUntil != 0) {
            if (System.nanoTime() - pausedUntil < 0) return;
            pausedUntil = 0;
        }
        long old = fences[next];
        if (old != 0) {
            // Usually already done when the game is the slower side: then nothing is flushed or waited for.
            if (GL32C.glClientWaitSync(old, 0, 0L) == GL32C.GL_TIMEOUT_EXPIRED) {
                long t = System.nanoTime();
                GL32C.glClientWaitSync(old, GL32C.GL_SYNC_FLUSH_COMMANDS_BIT, 100_000_000L);
                waitNanos += System.nanoTime() - t;
                waits++;
                doneStreak = 0;
            } else if (++doneStreak >= STREAK) {
                doneStreak = 0;
                GL32C.glDeleteSync(old);
                fences[next] = 0;
                long other = fences[next ^ 1];
                if (other != 0) GL32C.glDeleteSync(other);
                fences[next ^ 1] = 0;
                pausedUntil = System.nanoTime() + PAUSE_NANOS;
                pauses++;
                return;
            }
            GL32C.glDeleteSync(old);
        }
        fences[next] = GL32C.glFenceSync(GL32C.GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
        next ^= 1;
        frames++;
    }
}
