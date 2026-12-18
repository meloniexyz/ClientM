package com.clientm.vulkan.meclipse;

import java.nio.ByteBuffer;

import org.lwjgl.system.MemoryUtil;

import me.eigenraven.lwjgl3ify.api.Lwjgl3Aware;

/**
 * Encoded pictures, on the graphics card or in one block of memory outside the Java heap. New pictures push out the
 * oldest, which makes it the
 * replay buffer; a running recording is written from it too, so a slow moment of the disk does not stop the encoder.
 *
 * Pictures are numbered from 0. Whoever writes pictures to a file pins the first one it still needs; pinned pictures
 * are never overwritten (the new picture is refused instead).
 */
@Lwjgl3Aware
final class PacketRing {

    static final long NONE = Long.MAX_VALUE;

    /** The memory is handed out in pieces of this size, in any order; a picture is always in one piece. */
    static final int CHUNK = 16 << 20;
    /** Chunks in the PC's memory when the rest is on the card: the one being filled, and those being copied over. */
    private static final int TRANSFERS = 4;

    private final long base;
    private int chunks;
    /** Up to how many chunks it may grow when the card gets memory back, and when to ask for it again. */
    private final int limit;
    private long askAgain;
    /** Null when everything is in the PC's memory. */
    private final CardMemory card;
    /** How many chunks there is memory for; on the card it grows as far as it is needed. */
    private int there;
    private final CardMemory.Transfer[] transfers = new CardMemory.Transfer[TRANSFERS];
    /** The chunk each transfer holds, or -1, and the transfer of the chunk being filled. */
    private final int[] holds = new int[TRANSFERS];
    private int filling;
    /** How often each chunk was started over. */
    private final int[] uses;
    private final java.util.BitSet free = new java.util.BitSet();
    private final int[] pictures;
    /** The chunk being filled, and how far. */
    private int current = -1, filled;
    /** Bytes of all pictures there are. */
    private long held;
    private final boolean startCodes, slices;
    private final int mask;
    private final long[] position, tags;
    private final int[] sizes;
    private final boolean[] keys;
    private long first, next;
    /** Who can hold pictures: one recording and a few replays being saved at once. */
    static final int PINS = 5;
    private final long[] pins = { NONE, NONE, NONE, NONE, NONE };

    /**
     * @param capacity   what there is room for now
     * @param limit      what it may grow to on the card, when more gets free
     * @param startCodes whether pictures come as units with start codes (not AV1)
     * @param slices     whether a picture can be in several units, so that all of it has to be searched
     * @param card       where to keep the pictures, or null for the PC's memory
     * @param now        whether to take all of the card's memory at once, as all of it will be needed
     */
    PacketRing(long capacity, long limit, int maxPictures, boolean startCodes, boolean slices, CardMemory card,
        boolean now) {
        this.slices = slices;
        this.startCodes = startCodes;
        chunks = (int) Math.max(4, capacity / CHUNK);
        capacity = (long) chunks * CHUNK;
        this.card = card;
        if (card != null) chunks = (chunks + CardMemory.BLOCK - 1) / CardMemory.BLOCK * CardMemory.BLOCK;
        this.limit = card == null ? chunks
            : Math.max(chunks, (int) (limit / CHUNK) / CardMemory.BLOCK * CardMemory.BLOCK);
        pictures = new int[this.limit];
        uses = new int[this.limit];
        java.util.Arrays.fill(holds, -1);
        if (card == null) {
            free.set(0, there = chunks);
            base = MemoryUtil.nmemAlloc(capacity);
            if (base == 0)
                throw new IllegalStateException("Not enough free memory for a " + (capacity >> 20) + " MB buffer");
        } else {
            base = 0;
            try {
                for (int i = 0; i < TRANSFERS; i++) transfers[i] = card.new Transfer();
                if (!grow()) throw new IllegalStateException("Not enough free memory on the graphics card");
                while (now && there < chunks && grow());
            } catch (RuntimeException e) {
                free();
                throw e;
            }
        }
        int n = Integer.highestOneBit(Math.max(1024, Math.min(1 << 20, maxPictures)) * 2 - 1);
        mask = n - 1;
        position = new long[n];
        tags = new long[n];
        sizes = new int[n];
        keys = new boolean[n];
    }

    /** Gets more memory on the card; when there is none, the buffer stays as big as it is and asks again later. */
    private boolean grow() {
        if (there == limit) return false;
        long time = System.nanoTime();
        if (askAgain != 0 && time - askAgain < 0) return false;
        if (!card.grow()) {
            if (there > 0) chunks = there;
            askAgain = time + 1_000_000_000L;
            return false;
        }
        free.set(there, there += CardMemory.BLOCK);
        // It was too small before: tell how big it can get now.
        if (there > chunks || askAgain != 0)
            chunks = (int) Math.min(limit, there + card.room() / CHUNK / CardMemory.BLOCK * CardMemory.BLOCK);
        askAgain = 0;
        return true;
    }

    /** Sends the full chunk to the card and picks a transfer for the new one. */
    private void exchange(int old, int fresh) {
        if (old >= 0) transfers[filling].start(true, old, pictures[old] == 0 ? 0 : filled);
        int next = -1;
        for (int i = 0; i < TRANSFERS && next < 0; i++) if (i != filling && transfers[i].done()) next = i;
        if (next < 0) {
            // All on their way: the one after the last is the oldest.
            next = (filling + 1) % TRANSFERS;
            transfers[next].finish();
        }
        // A chunk that is used again soon may still be in an earlier transfer, with its old pictures.
        for (int i = 0; i < TRANSFERS; i++) if (holds[i] == fresh) holds[i] = -1;
        holds[next] = fresh;
        filling = next;
    }

    /** The transfer that still holds a chunk, or null when it is only on the card. */
    private CardMemory.Transfer holding(int chunk) {
        for (int i = 0; i < TRANSFERS; i++) if (holds[i] == chunk) return transfers[i];
        return null;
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
        int room = n + (slices ? 1024 : 64);
        if (room > CHUNK) return false;
        long pinned = NONE;
        for (long p : pins) pinned = Math.min(pinned, p);
        while (first < next && first < pinned && (tags[(int) (first & mask)] < oldest || next - first > mask)) drop();
        if (next - first > mask) return false;
        if (current < 0 || filled + room > CHUNK) {
            if (free.isEmpty() && card != null) grow();
            while (free.isEmpty() && first < next && first < pinned) drop();
            if (free.isEmpty()) return false;
            int old = current;
            // The lowest one, so memory is only touched as far as it is needed.
            current = free.nextSetBit(0);
            free.clear(current);
            uses[current]++;
            if (card != null) exchange(old, current);
            filled = 0;
            if (old >= 0 && pictures[old] == 0) free.set(old);
        }
        int i = (int) (next & mask);
        position[i] = (long) current * CHUNK + filled;
        long to = card == null ? base + position[i] : transfers[filling].address + filled;
        sizes[i] = startCodes ? store(data, to, slices) : copy(data, to);
        tags[i] = tag;
        keys[i] = key;
        filled += sizes[i];
        held += sizes[i];
        pictures[current]++;
        next++;
        notifyAll();
        return true;
    }

    /** Forgets the oldest picture; its chunk can be used again once all pictures in it are gone. */
    private void drop() {
        int i = (int) (first & mask), chunk = (int) (position[i] / CHUNK);
        held -= sizes[i];
        first++;
        if (--pictures[chunk] == 0 && chunk != current) free.set(chunk);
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
    private static int store(ByteBuffer data, long to, boolean slices) {
        long from = MemoryUtil.memAddress(data);
        int n = data.remaining(), out = 0;
        int unit = startCode(from, n, 0, 8);
        if (unit < 0) throw new IllegalStateException("The encoder returned no start code");
        while (unit < n) {
            // Small units (if any) come first; the picture itself is the last one and is not searched.
            int after = startCode(from, n, unit, slices ? n : 64);
            int end = after < 0 ? n : after - 3;
            if (after >= 0 && end > unit && MemoryUtil.memGetByte(from + end - 1) == 0) end--;
            int size = end - unit, type = MemoryUtil.memGetByte(from + unit) & 31;
            if (slices && type >= 7 && type <= 9) {
                // Headers are in the file's own table.
                unit = after;
                if (after < 0) break;
                continue;
            }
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

    /** The same for a replay of a set size: the first key frame after which no more than that many bytes follow. */
    synchronized long pinLast(int who, long most) {
        long found = NONE, bytes = 0;
        for (long i = next - 1; i >= first; i--) {
            int k = (int) (i & mask);
            bytes += sizes[k];
            if (bytes > most && found != NONE) break;
            if (keys[k]) found = i;
        }
        pins[who] = found;
        return found;
    }

    synchronized boolean key(long number) {
        return keys[(int) (number & mask)];
    }

    synchronized int size(long number) {
        return sizes[(int) (number & mask)];
    }

    synchronized long tag(long number) {
        return tags[(int) (number & mask)];
    }

    synchronized long capacity() {
        return (long) chunks * CHUNK;
    }

    boolean onCard() {
        return card != null;
    }

    /** Gives one thread the pictures it has pinned, best in their order. */
    @Lwjgl3Aware
    final class Reader implements java.io.Closeable {

        private CardMemory.Transfer from;
        private int chunk = -1, use;
        private long copy, copySize;

        /** A pinned picture's bytes, valid until the next call. */
        ByteBuffer data(long number) {
            int c, at, size;
            synchronized (PacketRing.this) {
                int i = (int) (number & mask);
                size = sizes[i];
                if (card == null) return MemoryUtil.memByteBuffer(base + position[i], size);
                c = (int) (position[i] / CHUNK);
                at = (int) (position[i] % CHUNK);
                CardMemory.Transfer t = holding(c);
                if (t != null) {
                    // Copied, as the transfer is used for other pictures at any time.
                    if (copySize < size) {
                        MemoryUtil.nmemFree(copy);
                        copy = MemoryUtil.nmemAlloc(copySize = Math.max(1 << 20, size * 2L));
                        if (copy == 0) throw new IllegalStateException("Not enough free memory");
                    }
                    MemoryUtil.memCopy(t.address + at, copy, size);
                    return MemoryUtil.memByteBuffer(copy, size);
                }
                if (c == chunk && uses[c] == use) return MemoryUtil.memByteBuffer(from.address + at, size);
                chunk = c;
                use = uses[c];
            }
            // Pinned, so nothing new is written there meanwhile.
            if (from == null) from = card.new Transfer();
            from.start(false, c, CHUNK);
            from.finish();
            return MemoryUtil.memByteBuffer(from.address + at, size);
        }

        @Override
        public void close() {
            if (from != null) from.destroy();
            from = null;
            MemoryUtil.nmemFree(copy);
            copy = copySize = 0;
        }
    }

    /** The time of the oldest picture, or -1. */
    synchronized long oldest() {
        return first == next ? -1 : tags[(int) (first & mask)];
    }

    /** Bytes per frame of the chosen rate over the last pictures. */
    synchronized double recent(int pictures) {
        long from = Math.max(first, next - pictures), bytes = 0;
        if (next - from < 2) return 0;
        for (long i = from; i < next; i++) bytes += sizes[(int) (i & mask)];
        return (double) bytes / (tags[(int) (next - 1 & mask)] - tags[(int) (from & mask)] + 1);
    }

    /** How much of the memory is taken by pictures that still have to be written by the one holding this pin. */
    synchronized double waiting(int who) {
        if (pins[who] == NONE || first == next) return 0;
        return (double) held * Math.min(next - first, next - pins[who]) / (next - first) / ((long) chunks * CHUNK);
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
        return held;
    }

    /** How many pictures wait to be written by the one holding this pin. */
    synchronized long behind(int who) {
        return pins[who] == NONE ? 0 : next - pins[who];
    }

    void free() {
        for (CardMemory.Transfer t : transfers) if (t != null) t.destroy();
        if (card != null) card.destroy();
        MemoryUtil.nmemFree(base);
    }
}
