package com.clientm.vulkan.meclipse;

import java.util.function.Consumer;

import org.lwjgl.system.APIUtil;
import org.lwjgl.system.JNI;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.SharedLibrary;

import me.eigenraven.lwjgl3ify.api.Lwjgl3Aware;

/** Windows' own AAC encoder: 48 kHz stereo in, packets of 1024 samples out. Used by one thread. */
@Lwjgl3Aware
final class AacEncoder {

    static final int RATE = 48000, PACKET = 1024;
    /** What a player needs to know: AAC-LC, 48 kHz, stereo. */
    static final byte[] CONFIG = { 0x11, (byte) 0x90 };

    private static final String AUDIO = "73647561-0000-0010-8000-00AA00389B71",
        PCM = "00000001-0000-0010-8000-00AA00389B71", AAC = "00001610-0000-0010-8000-00AA00389B71",
        MAJOR = "48eba18e-f8c9-4687-bf11-0a74c9f96a8f", SUB = "f7e34c9a-42e8-4714-b74b-cb29d72c35e5",
        BITS = "f2deb57f-40fa-4764-aa33-ed4f2d1ff669", PER_SECOND = "5faeeae7-0290-4c31-9e8a-c534f68d9dba",
        CHANNELS = "37e48bf5-645e-4c5b-89de-ada9e29b696a", BYTES = "1aab75c8-cfef-451c-ab95-ac034b8e1731",
        ALIGN = "322de230-9eeb-43bd-ab7a-ff412251541d";
    private static final int NEED_MORE = 0xC00D6D72;

    private final SharedLibrary mf = APIUtil.apiCreateLibrary("mfplat");
    private final long transform;
    /** One sample each way, used again and again, and the structure that asks for output. */
    private final long in, inBuffer, out, outBuffer, ask, box;
    private long time;

    /** @param kbps 96, 128, 160 or 192 */
    AacEncoder(int kbps) {
        box = MemoryUtil.nmemCalloc(4, 8);
        ask = MemoryUtil.nmemCalloc(1, 32);
        Com.check(JNI.callPPI(0x20070L, 0L, mf.getFunctionAddress("MFStartup")), "start Windows' media functions");
        transform = Com.create("93AF0C51-2275-45d2-A35B-F2BA21CAED00", "bf94c121-5b05-4e6f-8000-ba598961414d");
        long type = type(PCM, RATE * 4, 4);
        Com.check(Com.call(transform, 15, 0, type, 0), "set up the sound encoder's input");
        Com.release(type);
        type = type(AAC, kbps * 125, 1);
        Com.check(Com.call(transform, 16, 0, type, 0), "set up the sound encoder");
        Com.release(type);
        inBuffer = buffer(PACKET * 4);
        in = sample(inBuffer);
        outBuffer = buffer(8192);
        out = sample(outBuffer);
        Com.call(transform, 23, 0x10000000, 0);
        Com.call(transform, 23, 0x10000003, 0);
    }

    private long make(String function) {
        Com.check(JNI.callPPI(box, 0L, mf.getFunctionAddress(function)), "use " + function);
        return MemoryUtil.memGetAddress(box);
    }

    private long buffer(int bytes) {
        Com.check(JNI.callPPI((long) bytes, box, mf.getFunctionAddress("MFCreateMemoryBuffer")), "make a buffer");
        return MemoryUtil.memGetAddress(box);
    }

    private long sample(long buffer) {
        long s = make("MFCreateSample");
        Com.call(s, 42, buffer);
        return s;
    }

    private long type(String sub, int bytes, int align) {
        long t = make("MFCreateMediaType");
        set(t, MAJOR, AUDIO);
        set(t, SUB, sub);
        set(t, BITS, 16);
        set(t, PER_SECOND, RATE);
        set(t, CHANNELS, 2);
        set(t, BYTES, bytes);
        set(t, ALIGN, align);
        return t;
    }

    private static void set(long type, String key, String value) {
        long k = Com.guid(key), v = Com.guid(value);
        Com.call(type, 24, k, v);
        MemoryUtil.nmemFree(k);
        MemoryUtil.nmemFree(v);
    }

    private static void set(long type, String key, int value) {
        long k = Com.guid(key);
        Com.call(type, 21, k, value);
        MemoryUtil.nmemFree(k);
    }

    /** Encodes 1024 samples, left and right taking turns; whatever is finished goes to {@code to}. */
    void encode(short[] samples, Consumer<byte[]> to) {
        Com.check(Com.call(inBuffer, 3, box, 0, 0), "use a sound buffer");
        long at = MemoryUtil.memGetAddress(box);
        for (int i = 0; i < PACKET * 2; i++) MemoryUtil.memPutShort(at + 2L * i, samples[i]);
        Com.call(inBuffer, 4);
        Com.call(inBuffer, 6, PACKET * 4);
        Com.call(in, 36, time);
        long next = time + PACKET * 10_000_000L / RATE;
        Com.call(in, 38, next - time);
        time = next;
        Com.check(Com.call(transform, 24, 0, in, 0), "encode sound");
        while (true) {
            Com.call(outBuffer, 6, 0);
            MemoryUtil.memSet(ask, 0, 32);
            MemoryUtil.memPutAddress(ask + 8, out);
            int r = Com.call(transform, 25, 0, 1, ask, box);
            if (r == NEED_MORE) return;
            Com.check(r, "encode sound");
            Com.check(Com.call(outBuffer, 3, box, 0, box + 8), "read the encoded sound");
            byte[] packet = new byte[MemoryUtil.memGetInt(box + 8)];
            at = MemoryUtil.memGetAddress(box);
            for (int i = 0; i < packet.length; i++) packet[i] = MemoryUtil.memGetByte(at + i);
            Com.call(outBuffer, 4);
            if (packet.length > 0) to.accept(packet);
        }
    }

    void destroy() {
        Com.release(in);
        Com.release(inBuffer);
        Com.release(out);
        Com.release(outBuffer);
        Com.release(transform);
        JNI.callP(mf.getFunctionAddress("MFShutdown"));
        MemoryUtil.nmemFree(box);
        MemoryUtil.nmemFree(ask);
    }
}
