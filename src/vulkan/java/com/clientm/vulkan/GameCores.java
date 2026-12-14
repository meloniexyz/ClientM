package com.clientm.vulkan;

import static org.lwjgl.system.MemoryUtil.*;

import java.nio.ByteBuffer;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.system.JNI;
import org.lwjgl.system.Platform;
import org.lwjgl.system.windows.WindowsLibrary;

import me.eigenraven.lwjgl3ify.api.Lwjgl3Aware;

/**
 * Keeps the game's two busiest threads (the one that plays the game and the one that hands frames to the graphics
 * card) on cores that share a cache.
 *
 * Many Ryzens are made of groups of cores, each with its own large (L3) cache. Windows moves busy threads between the
 * groups, and after every move a thread has to fetch all its data again. Other programs make that happen more. In the
 * fight benchmark on a Ryzen 5 3600 (two groups of three cores) staying in one group took 1% lows from 404 to 880 FPS
 * and the average from 2707 to 3174 (2026-12-11). On processors with one shared cache, nothing is changed.
 *
 * Everything else (the built-in server, chunk building, sound) may still run anywhere. CLIENTM_CORES=0 turns this off.
 */
@Lwjgl3Aware
public final class GameCores {

    private static final Logger LOG = LogManager.getLogger("ClientM/Cores");

    /** The cores to stay on, one bit each; 0: anywhere. */
    private static long cores;
    private static boolean looked, broken;
    private static long setThreadMask, currentThread;

    private GameCores() {}

    /** Keeps the calling thread on the chosen cores. On OpenGL, com.clientm.render.GlFastFrame calls it by name. */
    public static synchronized void keepThisThread() {
        if (broken || Platform.get() != Platform.WINDOWS) return;
        try {
            if (!looked) {
                looked = true;
                look();
            }
            if (cores == 0) return;
            // The handle means "the calling thread".
            long old = JNI.invokePPP(JNI.invokeP(currentThread), cores, setThreadMask);
            LOG.info(
                "{} stays on cores 0x{}{}",
                Thread.currentThread()
                    .getName(),
                Long.toHexString(cores),
                old == 0 ? " (Windows refused)" : "");
        } catch (Throwable t) {
            broken = true;
            LOG.info("Could not choose processor cores", t);
        }
    }

    private static void look() {
        WindowsLibrary kernel = new WindowsLibrary("kernel32"); // kept loaded
        if ("0".equals(System.getenv("CLIENTM_CORES"))) return;
        currentThread = kernel.getFunctionAddress("GetCurrentThread");
        setThreadMask = kernel.getFunctionAddress("SetThreadAffinityMask");
        long processMask = kernel.getFunctionAddress("GetProcessAffinityMask");
        long processorInfo = kernel.getFunctionAddress("GetLogicalProcessorInformation");
        if (currentThread == 0 || setThreadMask == 0 || processMask == 0 || processorInfo == 0) return;
        ByteBuffer small = memCalloc(16);
        ByteBuffer info = null;
        try {
            if (JNI.invokePPPI(-1L, memAddress(small), memAddress(small) + 8, processMask) == 0) return;
            long allowed = small.getLong(0);
            small.putInt(0, 0);
            JNI.invokePPI(NULL, memAddress(small), processorInfo); // asks how many bytes
            int bytes = small.getInt(0);
            if (bytes < 32) return;
            info = memCalloc(bytes);
            if (JNI.invokePPI(memAddress(info), memAddress(small), processorInfo) == 0) return;
            cores = choose(info, allowed);
        } finally {
            memFree(small);
            if (info != null) memFree(info);
        }
    }

    /**
     * The group with the largest L3 cache (some Ryzens have extra on one group), of equals the last one: Windows
     * gives core 0 much of its own work. 0 when there is only one group, or the groups are too small.
     */
    private static long choose(ByteBuffer info, long allowed) {
        long best = 0;
        int bestSize = 0, groups = 0;
        // SYSTEM_LOGICAL_PROCESSOR_INFORMATION, 32 bytes: cores (8), kind (4), -, cache level (1), ., ., size (4)
        for (int at = 0; at + 32 <= info.capacity(); at += 32) {
            if (info.getInt(at + 8) != 2 || info.get(at + 16) != 3) continue; // an L3 cache
            long mask = info.getLong(at);
            int size = info.getInt(at + 20);
            groups++;
            if (Long.bitCount(mask & allowed) < 4 || (mask & allowed) != mask) continue;
            if (size >= bestSize) {
                bestSize = size;
                best = mask;
            }
        }
        return groups > 1 ? best : 0;
    }
}
