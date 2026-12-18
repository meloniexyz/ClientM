package com.clientm.vulkan.meclipse;

import org.lwjgl.system.APIUtil;
import org.lwjgl.system.JNI;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.SharedLibrary;

import me.eigenraven.lwjgl3ify.api.Lwjgl3Aware;

/**
 * Asks Windows to leave the memory the game is using where it is. Otherwise it moves parts that were not used for a
 * moment to the disk, and while a video is being written there, getting them back can take a second, in which the game
 * stands still.
 */
@Lwjgl3Aware
final class GameMemory {

    private static final int MIN_ENABLE = 1, MIN_DISABLE = 2, MAX_DISABLE = 8;
    private static int users;
    private static long held;

    private GameMemory() {}

    /** @return what was done, for the log */
    static synchronized String hold() {
        return users++ == 0 ? set(true) : "already held";
    }

    /** Holds what the game has needed since, too: a world takes far more than the menu. */
    static synchronized void refresh() {
        if (users > 0) set(true);
    }

    static synchronized void release() {
        if (--users == 0) set(false);
    }

    private static String set(boolean hold) {
        if (org.lwjgl.system.Platform.get() != org.lwjgl.system.Platform.WINDOWS) return "not Windows";
        long info = MemoryUtil.nmemCalloc(1, 80);
        try {
            SharedLibrary kernel = APIUtil.apiCreateLibrary("kernel32");
            long self = -1;
            MemoryUtil.memPutInt(info, 72);
            if (JNI.callPPPI(self, info, 72, kernel.getFunctionAddress("K32GetProcessMemoryInfo")) == 0)
                return "unknown size";
            long used = MemoryUtil.memGetAddress(info + 16);
            if (hold && used < held + (64L << 20)) return held >> 20 == 0 ? "nothing" : (held >> 20) + " MB";
            held = hold ? used : 0;
            long least = hold ? used : 1 << 20;
            int ok = JNI.callPPPPI(
                self,
                least,
                Math.max(used * 2, 64L << 20),
                (hold ? MIN_ENABLE : MIN_DISABLE) | MAX_DISABLE,
                kernel.getFunctionAddress("SetProcessWorkingSetSizeEx"));
            return ok != 0 ? (used >> 20) + " MB" : "refused by Windows";
        } catch (Throwable t) {
            return t.toString();
        } finally {
            MemoryUtil.nmemFree(info);
        }
    }
}
