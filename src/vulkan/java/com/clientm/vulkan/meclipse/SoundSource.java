package com.clientm.vulkan.meclipse;

import org.lwjgl.system.MemoryUtil;

import me.eigenraven.lwjgl3ify.api.Lwjgl3Aware;

/**
 * What the PC plays, or what the microphone hears, from Windows. When the player changes the default device it moves
 * over to the new one.
 */
@Lwjgl3Aware
final class SoundSource {

    interface Sink {

        /** @param nanos when the first sample was played or heard, as System.nanoTime() */
        void samples(long address, int count, boolean silent, long nanos);
    }

    private static final long RETRY = 2_000_000_000L;

    private final boolean microphone;
    private final long box = MemoryUtil.nmemCalloc(8, 8);
    private long devices, client, capture, lastLook;
    private String device = "";

    SoundSource(boolean microphone) {
        this.microphone = microphone;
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
            long format = MemoryUtil.nmemCalloc(1, 18);
            MemoryUtil.memPutShort(format, (short) 1);
            MemoryUtil.memPutShort(format + 2, (short) 2);
            MemoryUtil.memPutInt(format + 4, AacEncoder.RATE);
            MemoryUtil.memPutInt(format + 8, AacEncoder.RATE * 4);
            MemoryUtil.memPutShort(format + 12, (short) 4);
            MemoryUtil.memPutShort(format + 14, (short) 16);
            // Shared with other programs, converted to our format by Windows; half a second of room.
            long flags = 0x88000000L | (microphone ? 0 : 0x20000L);
            r = Com.call(client, 3, 0, flags, 5_000_000, 0, format, 0);
            MemoryUtil.nmemFree(format);
            Com.check(r, "listen to the sound device");
            iid = Com.guid("C8ADBD64-E71E-48a0-A4DE-185C395CD317");
            r = Com.call(client, 14, iid, box);
            MemoryUtil.nmemFree(iid);
            Com.check(r, "read from the sound device");
            capture = MemoryUtil.memGetAddress(box);
            Com.check(Com.call(client, 10), "start the sound device");
            device = id;
        } finally {
            Com.release(d);
        }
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
            } catch (IllegalStateException e) {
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
            to.samples(MemoryUtil.memGetAddress(box), count, (flags & 2) != 0, at);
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
        device = "";
    }

    void destroy() {
        close();
        Com.release(devices);
        MemoryUtil.nmemFree(box);
    }
}
