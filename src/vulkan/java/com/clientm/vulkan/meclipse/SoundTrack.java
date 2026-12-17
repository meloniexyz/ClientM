package com.clientm.vulkan.meclipse;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

import org.lwjgl.system.MemoryUtil;

import me.eigenraven.lwjgl3ify.api.Lwjgl3Aware;

/**
 * One track of sound from the start of the session on: sources add their samples at the moment they belong to, and what
 * is old enough is encoded. Packets are numbered from 0, so a packet's number says what time it is for; moments in
 * which
 * nothing plays are silence.
 */
@Lwjgl3Aware
final class SoundTrack {

    /** How long to wait for sources before a moment is encoded, in samples, and the room for what is not yet. */
    private static final int WAIT = AacEncoder.RATE / 5, ROOM = 1 << 17;

    private final AacEncoder encoder;
    private final int[] mix = new int[ROOM * 2];
    private final short[] block = new short[AacEncoder.PACKET * 2];
    private long encoded;
    private final ArrayDeque<byte[]> packets = new ArrayDeque<>();
    private long first;

    SoundTrack(int kbps) {
        encoder = new AacEncoder(kbps);
    }

    /** One source's place in the track. */
    @Lwjgl3Aware
    final class Input implements SoundSource.Sink {

        private final long start;
        private final float volume;
        private long next = -1;

        /** @param start the time of sample 0 */
        Input(long start, float volume) {
            this.start = start;
            this.volume = volume;
        }

        @Override
        public void samples(long address, int count, boolean silent, long nanos) {
            long at = Math.floorDiv((nanos - start) * 3, 62500L);
            // The times jitter a little: samples follow each other unless there really was a gap.
            if (next >= 0 && Math.abs(at - next) < AacEncoder.RATE / 25) at = next;
            next = at + count;
            if (silent) return;
            for (int i = 0; i < count; i++, at++) {
                if (at < encoded || at >= encoded + ROOM) continue;
                int to = (int) (at & ROOM - 1) * 2;
                mix[to] += (int) (MemoryUtil.memGetShort(address + 4L * i) * volume);
                mix[to + 1] += (int) (MemoryUtil.memGetShort(address + 4L * i + 2) * volume);
            }
        }
    }

    /** @param now the sample it is time for */
    void encode(long now) {
        while (encoded + AacEncoder.PACKET <= now - WAIT) {
            for (int i = 0; i < block.length; i++) {
                int at = (int) (encoded + i / 2 & ROOM - 1) * 2 + (i & 1);
                block[i] = (short) Math.max(-32768, Math.min(32767, mix[at]));
                mix[at] = 0;
            }
            encoder.encode(block, this::add);
            encoded += AacEncoder.PACKET;
        }
    }

    private synchronized void add(byte[] packet) {
        packets.add(packet);
        notifyAll();
    }

    synchronized void forget(long before) {
        while (first < before && !packets.isEmpty()) {
            packets.remove();
            first++;
        }
    }

    /** The packets from one number up to (not including) another, waiting a moment for them; fewer if they are late. */
    synchronized List<byte[]> packets(long from, long to, long millis) throws InterruptedException {
        long end = System.currentTimeMillis() + millis;
        while (first + packets.size() < to) {
            long left = end - System.currentTimeMillis();
            if (left <= 0) break;
            wait(left);
        }
        List<byte[]> found = new ArrayList<>();
        long n = first;
        for (byte[] p : packets) {
            if (n >= to) break;
            // What is already gone is replaced by the first one there is, so the rest keeps its place.
            if (n == first) for (long missing = from; missing < Math.min(n, to); missing++) found.add(p);
            if (n >= from) found.add(p);
            n++;
        }
        return found;
    }

    void destroy() {
        encoder.destroy();
    }
}
