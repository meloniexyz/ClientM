package com.clientm.input;

import java.util.Arrays;
import java.util.Queue;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;
import net.minecraft.network.INetHandler;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S14PacketEntity;

import com.clientm.ClientM;
import com.clientm.mixins.AccessorS14PacketEntity;

/**
 * Hit Fix K3's Network Thread (1.7.10 only): other players' movement skips the queue and is applied on the network
 * thread the moment it arrives. Only when nothing else is waiting or being handled and no packet went to the queue in
 * the last 2 ms, so the order stays. The game's thread may be reading the same player meanwhile, which is why this is
 * off by default.
 */
public final class PlayerMoves {

    private static final long QUIET = 2_000_000L; // 2 ms
    private static final int[] NONE = {};

    /** Sorted entity ids of the other players near you; null while this is off. */
    private static volatile int[] ids;
    /** The game's thread is working through the queue. */
    private static volatile boolean busy;
    private static long lastQueued;
    private static boolean errorLogged;

    private PlayerMoves() {}

    /** On the game's thread, once per frame. */
    static void update(boolean on) {
        WorldClient world = on ? Minecraft.getMinecraft().theWorld : null;
        if (world == null) {
            ids = null;
            return;
        }
        int[] found = NONE;
        int n = 0;
        for (Object o : world.playerEntities) {
            if (!FramePackets.otherPlayer((Entity) o)) continue;
            if (n == found.length) found = Arrays.copyOf(found, Math.max(16, n * 2));
            found[n++] = ((Entity) o).getEntityId();
        }
        found = Arrays.copyOf(found, n);
        Arrays.sort(found);
        ids = found;
    }

    public static void busy(boolean on) {
        busy = on;
    }

    /**
     * On the network thread, for every packet of your connection.
     *
     * @return true if the packet is dealt with and must not go to the queue
     */
    public static boolean arrived(Packet packet, INetHandler handler, Queue<?> queue) {
        int[] players = ids;
        if (players == null) return false;
        long now = System.nanoTime();
        if (packet instanceof S14PacketEntity && !busy
            && queue.isEmpty()
            && now - lastQueued >= QUIET
            && Arrays.binarySearch(players, ((AccessorS14PacketEntity) packet).clientm$getEntityId()) >= 0) {
            try {
                packet.processPacket(handler);
            } catch (Throwable t) {
                // Not handed to the queue: the movement is relative, and may already have been added.
                if (!errorLogged) {
                    errorLogged = true;
                    ClientM.LOG.warn("Hit Fix could not move a player on the network thread", t);
                }
            }
            return true;
        }
        lastQueued = now;
        return false;
    }
}
