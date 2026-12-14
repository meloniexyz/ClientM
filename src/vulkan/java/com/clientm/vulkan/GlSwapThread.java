package com.clientm.vulkan;

import java.util.concurrent.locks.LockSupport;

import org.lwjgl.sdl.SDLProperties;
import org.lwjgl.sdl.SDLVideo;
import org.lwjgl.system.windows.GDI32;
import org.lwjglx.opengl.Display;

import me.eigenraven.lwjgl3ify.api.Lwjgl3Aware;

/** Experiment (OpenGL, Windows): hands finished frames to Windows from a helper thread. */
@Lwjgl3Aware
public final class GlSwapThread {

    private static long hdc;
    private static Thread thread, game;
    private static volatile boolean requested, busy;
    /** Set when the helper failed or stalled: callers go back to the normal window update. */
    public static volatile boolean failed;
    private static final java.nio.IntBuffer lastError = org.lwjgl.BufferUtils.createIntBuffer(1);
    public static long swapNanos, waitNanos, swaps;

    private GlSwapThread() {}

    /** False when the window's device context cannot be found. */
    public static boolean start() {
        if (thread != null) return true;
        hdc = SDLProperties
            .SDL_GetPointerProperty(SDLVideo.SDL_GetWindowProperties(Display.getWindow()), "SDL.window.win32.hdc", 0L);
        if (hdc == 0) return false;
        game = Thread.currentThread();
        thread = new Thread(GlSwapThread::run, "ClientM swap");
        thread.setDaemon(true);
        thread.setPriority(Thread.MAX_PRIORITY);
        thread.start();
        return true;
    }

    private static void run() {
        while (true) {
            while (!requested) LockSupport.park();
            requested = false;
            long t = System.nanoTime();
            try {
                GDI32.SwapBuffers(lastError, hdc);
            } catch (Throwable e) {
                failed = true;
                busy = false;
                LockSupport.unpark(game);
                return;
            }
            swapNanos += System.nanoTime() - t;
            swaps++;
            busy = false;
            LockSupport.unpark(game);
        }
    }

    /** The frame's commands must already be flushed. */
    public static boolean swap() {
        waitDone();
        if (failed) return false;
        busy = true;
        requested = true;
        LockSupport.unpark(thread);
        return true;
    }

    /** Before anything is drawn into the window again. */
    public static void waitDone() {
        if (!busy) return;
        long t = System.nanoTime();
        int spins = 0;
        // The wait is a few hundred microseconds at most; sleeping instead could oversleep by milliseconds on Windows.
        while (busy) {
            if ((++spins & 1023) == 0) {
                long waited = System.nanoTime() - t;
                if (waited > 100_000_000L) {
                    failed = true;
                    busy = false;
                } else if (waited > 1_000_000L) Thread.yield();
            }
        }
        waitNanos += System.nanoTime() - t;
    }
}
