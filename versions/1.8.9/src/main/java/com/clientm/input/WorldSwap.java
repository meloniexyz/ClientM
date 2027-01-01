package com.clientm.input;

import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.client.Minecraft;

/** Whether a packet that swaps the world (joining, changing dimension) has arrived and waits for the game's thread. */
public final class WorldSwap {

    private static final AtomicInteger WAITING = new AtomicInteger();

    private WorldSwap() {}

    /** The start of the packet's handler: first on the network thread, which queues it, then on the game's thread. */
    public static void handler() {
        if (!Minecraft.getMinecraft()
            .isCallingFromMinecraftThread()) WAITING.incrementAndGet();
        else if (WAITING.get() > 0) WAITING.decrementAndGet();
    }

    /** Between two servers: forgets one that a closed connection left behind. */
    static void reset() {
        WAITING.set(0);
    }

    public static boolean waiting() {
        return WAITING.get() > 0;
    }
}
