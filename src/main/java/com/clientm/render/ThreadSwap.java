package com.clientm.render;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL11;

import com.clientm.ClientM;
import com.clientm.module.impl.FrameSubmitModule;

/**
 * "Hand frames over on a helper thread" (Fast Frame Submit; CLIENTM_GL_SWAPTHREAD=1 forces it on, =0 off): frames that
 * are shown go to Windows from com.clientm.vulkan.GlSwapThread, and the next frame waits for that only right before
 * it draws into the window. If the helper fails or stalls, the normal window update takes over for the rest of the
 * session.
 */
public final class ThreadSwap {

    private static final String FORCE = System.getenv("CLIENTM_GL_SWAPTHREAD");
    private static MethodHandle start, swap, waitDone;
    private static boolean started, broken, active;
    private static long frames;

    private ThreadSwap() {}

    private static boolean wanted() {
        if ("1".equals(FORCE)) return true;
        if ("0".equals(FORCE)) return false;
        return FrameSubmitModule.helperSwap();
    }

    /** Instead of the window update, on frames that are shown. False: do the normal update. */
    public static boolean swap() {
        if (broken || !wanted() || !GlFastFrame.inWorld()) return false;
        try {
            if (!started) {
                started = true;
                Class<?> c = Class.forName("com.clientm.vulkan.GlSwapThread");
                MethodHandles.Lookup l = MethodHandles.publicLookup();
                start = l.findStatic(c, "start", MethodType.methodType(boolean.class));
                swap = l.findStatic(c, "swap", MethodType.methodType(boolean.class));
                waitDone = l.findStatic(c, "waitDone", MethodType.methodType(void.class));
                if (!(boolean) start.invokeExact()) {
                    broken = true;
                    ClientM.LOG.info("Helper-thread swap: the window's device context was not found");
                    return false;
                }
                ClientM.LOG.info("Frames are handed to Windows from a helper thread");
            }
            GL11.glFlush();
            Display.processMessages();
            if (!(boolean) swap.invokeExact()) {
                broken = true;
                ClientM.LOG.warn("Helper-thread swap failed; back to the normal window update");
                return false;
            }
            active = true;
            if (++frames % 20000 == 0) log();
            return true;
        } catch (Throwable t) {
            broken = true;
            ClientM.LOG.warn("Helper-thread swap stopped: {}", t.toString());
            return false;
        }
    }

    private static void log() throws Exception {
        Class<?> c = Class.forName("com.clientm.vulkan.GlSwapThread");
        long s = c.getField("swapNanos")
            .getLong(null),
            w = c.getField("waitNanos")
                .getLong(null),
            n = c.getField("swaps")
                .getLong(null);
        if (n > 0) ClientM.LOG.info("Helper swap: {} us per swap, {} us waited per swap", s / n / 1000, w / n / 1000);
    }

    /** Before anything is drawn into the window again (and before the normal update takes over). */
    public static void waitDone() {
        if (!active) return;
        try {
            waitDone.invokeExact();
        } catch (Throwable t) {
            broken = true;
        }
    }
}
