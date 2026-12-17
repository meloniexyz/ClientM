package com.clientm.vulkan.meclipse;

import java.nio.ByteBuffer;

import org.lwjgl.system.MemoryUtil;

import me.eigenraven.lwjgl3ify.api.Lwjgl3Aware;

/**
 * Encoded pictures in one block of memory outside the Java heap. New pictures push out the oldest, which makes it the
 * replay buffer; a running recording is written from it too, so a slow moment of the disk does not stop the encoder.
 *
 * Pictures are numbered from 0. Whoever writes pictures to a file pins the first one it still needs; pinned pictures
 * are never overwritten (the new picture is refused instead).
 */
@Lwjgl3Aware
final class PacketRing {

    static final long NONE = Long.MAX_VALUE;

    private final long base, capacity;
    private final boolean startCodes;
    private final int mask;
    private final long[] position, tags;
    private final int[] sizes;
    private final boolean[] keys;
    /** Where the next picture goes; grows forever, its place in memory is this modulo the capacity. */
    private long writeAt;
    private long first, next;
    private final long[] pins = { NONE, NONE };

    /** @param startCodes whether pictures come as units with start codes (not AV1) */
    PacketRing(long capacity, int maxPictures, boolean startCodes) {
        this.startCodes = startCodes;
        this.capacity = capacity;
        base = MemoryUtil.nmemAlloc(capacity);
        if (base == 0)
            throw new IllegalStateException("Not enough free memory for a " + (capacity >> 20) + " MB buffer");
        int n = Integer.highestOneBit(Math.max(1024, Math.min(1 << 20, maxPictures)) * 2 - 1);
        mask = n - 1;
        position = new long[n];
        tags = new long[n];
        sizes = new int[n];
        keys = new boolean[n];
    }

    /**
     * Stores a picture, turning the encoder's start codes into the lengths MP4 wants.
     *
     * @param oldest pictures with a smaller tag are too old to keep
     * @return false when there is no room because a file is still being written from the oldest pictures
     */
    synchronized boolean put(ByteBuffer data, boolean key, long tag, long oldest) {
        int n = data.remaining();
        // Every start code becomes 4 bytes; they are 3 or 4 bytes long, and there are only a few.
        int room = n + 64;
        if (room > capacity) return false;
        long at = writeAt;
        long inBlock = at % capacity;
        // Start over at the front when the end is reached, or sooner when a good part of it is free again: memory is
        // only used as far as the pictures that are kept need it.
        boolean sooner = first < next && writeAt / capacity == position[(int) (first & mask)] / capacity
            && position[(int) (first & mask)] % capacity > Math.max(room, inBlock / 3);
        if (inBlock + room > capacity || sooner) at += (capacity - inBlock) % capacity;
        long pinned = Math.min(pins[0], pins[1]);
        while (first < next && (at + room - position[(int) (first & mask)] > capacity || next - first > mask
            || tags[(int) (first & mask)] < oldest)) {
            if (first >= pinned) {
                boolean needed = at + room - position[(int) (first & mask)] > capacity || next - first > mask;
                if (needed) return false;
                break;
            }
            first++;
        }
        // Nothing is kept or waiting: start over at the front, so memory is only used as far as it is needed.
        if (first == next) at += (capacity - at % capacity) % capacity;
        int i = (int) (next & mask);
        position[i] = at;
        sizes[i] = startCodes ? store(data, base + at % capacity) : copy(data, base + at % capacity);
        tags[i] = tag;
        keys[i] = key;
        writeAt = at + sizes[i];
        next++;
        notifyAll();
        return true;
    }

    /** Copies an AV1 picture, without the delimiter before it, which MP4 does not want. */
    private static int copy(ByteBuffer data, long to) {
        long from = MemoryUtil.memAddress(data);
        int n = data.remaining();
        if (n > 2 && MemoryUtil.memGetByte(from) == 0x12 && MemoryUtil.memGetByte(from + 1) == 0) {
            from += 2;
            n -= 2;
        }
        MemoryUtil.memCopy(from, to, n);
        return n;
    }

    /** Copies start-code separated units as length-prefixed ones; returns the bytes written. */
    private static int store(ByteBuffer data, long to) {
        long from = MemoryUtil.memAddress(data);
        int n = data.remaining(), out = 0;
        int unit = startCode(from, n, 0, 8);
        if (unit < 0) throw new IllegalStateException("The encoder returned no start code");
        while (unit < n) {
            // Small units (if any) come first; the picture itself is the last one and is not searched.
            int after = startCode(from, n, unit, 64);
            int end = after < 0 ? n : after - 3;
            if (after >= 0 && end > unit && MemoryUtil.memGetByte(from + end - 1) == 0) end--;
            int size = end - unit;
            MemoryUtil.memPutInt(to + out, Integer.reverseBytes(size));
            MemoryUtil.memCopy(from + unit, to + out + 4, size);
            out += 4 + size;
            if (after < 0) break;
            unit = after;
        }
        return out;
    }

    /** The position just after the next 00 00 01, looking at most {@code range} bytes ahead, or -1. */
    private static int startCode(long from, int n, int at, int range) {
        for (int i = at; i + 3 <= n && i < at + range; i++) {
            if (MemoryUtil.memGetByte(from + i) == 0 && MemoryUtil.memGetByte(from + i + 1) == 0
                && MemoryUtil.memGetByte(from + i + 2) == 1) return i + 3;
        }
        return -1;
    }

    synchronized void pin(int who, long number) {
        pins[who] = number;
    }

    /** The number the next picture will get. */
    synchronized long next() {
        return next;
    }

    /** Waits for a picture to exist; false when it did not appear in time. */
    synchronized boolean await(long number, long millis) throws InterruptedException {
        if (number >= next) wait(millis);
        return number < next;
    }

    /**
     * Pins and returns the key frame a saved replay starts at: the last one at or before the wanted tag, else the
     * oldest one there is. NONE when there is no key frame.
     */
    synchronized long pinFrom(int who, long tag) {
        long found = NONE;
        for (long i = first; i < next; i++) {
            int k = (int) (i & mask);
            if (!keys[k]) continue;
            if (found != NONE && tags[k] > tag) break;
            found = i;
        }
        pins[who] = found;
        return found;
    }

    synchronized boolean key(long number) {
        return keys[(int) (number & mask)];
    }

    synchronized long tag(long number) {
        return tags[(int) (number & mask)];
    }

    /** A pinned picture's bytes. */
    synchronized ByteBuffer data(long number) {
        int i = (int) (number & mask);
        return MemoryUtil.memByteBuffer(base + position[i] % capacity, sizes[i]);
    }

    /** Bytes per frame of the chosen rate, over all pictures there are; 0 while there are too few to tell. */
    synchronized double bytesPerFrame(int atLeast) {
        if (next - first < 2) return 0;
        long frames = tags[(int) (next - 1 & mask)] - tags[(int) (first & mask)];
        if (frames < atLeast) return 0;
        long bytes = 0;
        for (long i = first; i < next - 1; i++) bytes += sizes[(int) (i & mask)];
        return (double) bytes / frames;
    }

    synchronized long usedBytes() {
        return first == next ? 0 : writeAt - position[(int) (first & mask)];
    }

    /** How many pictures wait to be written by the one holding this pin. */
    synchronized long behind(int who) {
        return pins[who] == NONE ? 0 : next - pins[who];
    }

    void free() {
        MemoryUtil.nmemFree(base);
    }
}
