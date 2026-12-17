package com.clientm.vulkan.meclipse;

import org.lwjgl.system.MemoryUtil;

import me.eigenraven.lwjgl3ify.api.Lwjgl3Aware;

/**
 * What the PC plays, what the game alone plays, or what the microphone hears, from Windows. When the player changes the
 * default device it moves over to the new one.
 */
@Lwjgl3Aware
final class SoundSource {

    interface Sink {

        /** @param nanos when the first sample was played or heard, as System.nanoTime() */
        void samples(long address, int count, boolean silent, long nanos);
    }

    private static final long RETRY = 2_000_000_000L;

    enum Kind {
        PC,
        GAME,
        MICROPHONE
    }

    private final Kind kind;
    private final boolean microphone;
    private final long box = MemoryUtil.nmemCalloc(8, 8);
    private long devices, client, capture, lastLook;
    private String device = "";
    /** Null for the microphone, which comes as 16-bit stereo. */
    private StereoMix mix;

    SoundSource(Kind kind) {
        this.kind = kind;
        microphone = kind == Kind.MICROPHONE;
        devices = Com.create("BCDE0395-E52F-467C-8E3D-C4579291692E", "A95664D2-9614-4F35-A746-DE8DB63617E6");
    }

    private void open() {
        long d = find();
        if (d == 0) return;
        try {
            String id = id(d);
            if (id.equals(device) && capture != 0) return;
            close();
            long iid = Com.guid("1CB9AD4C-DBFA-4c32-B178-C2F568A703B2");
            int r = Com.call(d, 3, iid, 1, 0, box);
            MemoryUtil.nmemFree(iid);
            Com.check(r, "open the sound device");
            client = MemoryUtil.memGetAddress(box);
            if (!microphone) mix = layout();
            if (kind == Kind.GAME) {
                // The device was only needed for its speakers.
                Com.release(client);
                client = 0;
                client = ProcessSound.open();
            }
            listen();
            device = id;
        } finally {
            Com.release(d);
        }
    }

    /** The speakers of the device that was opened. */
    private StereoMix layout() {
        if (Com.call(client, 8, box) < 0) return new StereoMix(2, 3);
        long format = MemoryUtil.memGetAddress(box);
        int channels = MemoryUtil.memGetShort(format + 2);
        // Only the longer kind of description says which speakers they are.
        int mask = MemoryUtil.memGetShort(format) == (short) 0xFFFE ? MemoryUtil.memGetInt(format + 20) : 0;
        Com.freeTask(format);
        return new StereoMix(channels, mask);
    }

    /** Starts the client that was opened. */
    private void listen() {
        int channels = mix == null ? 2 : mix.channels, bytes = mix == null ? 2 : 4;
        long format = MemoryUtil.nmemCalloc(1, 40);
        MemoryUtil.memPutShort(format, (short) (mix == null ? 1 : 0xFFFE));
        MemoryUtil.memPutShort(format + 2, (short) channels);
        MemoryUtil.memPutInt(format + 4, AacEncoder.RATE);
        MemoryUtil.memPutInt(format + 8, AacEncoder.RATE * channels * bytes);
        MemoryUtil.memPutShort(format + 12, (short) (channels * bytes));
        MemoryUtil.memPutShort(format + 14, (short) (bytes * 8));
        if (mix != null) {
            MemoryUtil.memPutShort(format + 16, (short) 22);
            MemoryUtil.memPutShort(format + 18, (short) 32);
            MemoryUtil.memPutInt(format + 20, mix.mask);
            long floats = Com.guid("00000003-0000-0010-8000-00AA00389B71");
            MemoryUtil.memCopy(floats, format + 24, 16);
            MemoryUtil.nmemFree(floats);
        }
        // Shared with other programs, converted to our rate by Windows; half a second of room.
        long flags = 0x88000000L | (microphone ? 0 : 0x20000L);
        int r = Com.call(client, 3, 0, flags, 5_000_000, 0, format, 0);
        MemoryUtil.nmemFree(format);
        Com.check(r, "listen to the sound device");
        long iid = Com.guid("C8ADBD64-E71E-48a0-A4DE-185C395CD317");
        r = Com.call(client, 14, iid, box);
        MemoryUtil.nmemFree(iid);
        Com.check(r, "read from the sound device");
        capture = MemoryUtil.memGetAddress(box);
        Com.check(Com.call(client, 10), "start the sound device");
    }

    private long find() {
        int r = Com.call(devices, 4, microphone ? 1 : 0, microphone ? 2 : 0, box);
        return r < 0 ? 0 : MemoryUtil.memGetAddress(box);
    }

    private String id(long d) {
        if (Com.call(d, 5, box) < 0) return "?";
        long text = MemoryUtil.memGetAddress(box);
        String s = MemoryUtil.memUTF16(text);
        Com.freeTask(text);
        return s;
    }

    /** Passes on everything there is. */
    void read(Sink to) {
        long now = System.nanoTime();
        if (lastLook == 0 || now - lastLook > RETRY) {
            lastLook = now;
            try {
                open();
            } catch (RuntimeException | LinkageError e) {
                close();
                throw e;
            }
        }
        while (capture != 0) {
            int r = Com.call(capture, 3, box, box + 8, box + 16, 0, box + 24);
            if (r < 0) {
                // The device is gone; the next look finds another one.
                close();
                return;
            }
            int count = MemoryUtil.memGetInt(box + 8), flags = MemoryUtil.memGetInt(box + 16);
            if (r != 0 || count == 0) return;
            long at = MemoryUtil.memGetLong(box + 24) * 100;
            // Some drivers give no usable time.
            if ((flags & 4) != 0 || Math.abs(now - at) > 2_000_000_000L)
                at = System.nanoTime() - count * 1_000_000_000L / AacEncoder.RATE;
            boolean silent = (flags & 2) != 0;
            long data = MemoryUtil.memGetAddress(box);
            to.samples(mix == null || silent ? data : mix.mix(data, count), count, silent, at);
            Com.call(capture, 4, count);
        }
    }

    boolean found() {
        return capture != 0;
    }

    private void close() {
        if (client != 0) Com.call(client, 11);
        Com.release(capture);
        Com.release(client);
        capture = client = 0;
        if (mix != null) mix.destroy();
        mix = null;
        device = "";
    }

    void destroy() {
        close();
        Com.release(devices);
        MemoryUtil.nmemFree(box);
    }
}
