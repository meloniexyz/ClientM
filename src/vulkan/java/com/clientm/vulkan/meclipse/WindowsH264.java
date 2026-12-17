package com.clientm.vulkan.meclipse;

import java.nio.ByteBuffer;

import org.lwjgl.system.APIUtil;
import org.lwjgl.system.JNI;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.SharedLibrary;

import me.eigenraven.lwjgl3ify.api.Lwjgl3Aware;

/** Windows' own H.264 encoder, which runs on the processor: NV12 pictures in, one finished picture each out. */
@Lwjgl3Aware
final class WindowsH264 {

    private static final String VIDEO = "73646976-0000-0010-8000-00AA00389B71",
        NV12 = "3231564E-0000-0010-8000-00AA00389B71", H264 = "34363248-0000-0010-8000-00AA00389B71",
        MAJOR = "48eba18e-f8c9-4687-bf11-0a74c9f96a8f", SUB = "f7e34c9a-42e8-4714-b74b-cb29d72c35e5",
        BITRATE = "20332624-fb0d-4d9e-bd0d-cbf6786c102e", RATE = "c459a2e8-3d2c-4e44-b132-fee5156c7bb0",
        SIZE = "1652c33d-d6b2-4012-b834-72030849a37d", INTERLACE = "e2724bb8-e676-4806-b4b2-a8d6efb44ccd",
        PROFILE = "ad76a80b-2d5c-4e0b-b375-64e520137036";
    private static final int NEED_MORE = 0xC00D6D72;

    private final SharedLibrary mf = APIUtil.apiCreateLibrary("mfplat");
    private final int fps, pictureBytes;
    private final long transform, settings, in, inBuffer, out, outBuffer, ask, box;

    /** @param quality 1 to 100, or 0 to use the bitrate */
    WindowsH264(int width, int height, int fps, long bitrate, int quality, boolean constant, boolean high,
        int keyframeEvery) {
        this.fps = fps;
        pictureBytes = width * height * 3 / 2;
        box = MemoryUtil.nmemCalloc(4, 8);
        ask = MemoryUtil.nmemCalloc(1, 32);
        Com.check(JNI.callPPI(0x20070L, 0L, mf.getFunctionAddress("MFStartup")), "start Windows' media functions");
        transform = Com.create("6CA50344-051A-4DED-9779-A43305165E35", "bf94c121-5b05-4e6f-8000-ba598961414d");
        long id = Com.guid("901db4c7-31ce-41a2-85dc-8fa0bf41b8da");
        Com.check(Com.call(transform, 0, id, box), "set up the processor's encoder");
        MemoryUtil.nmemFree(id);
        settings = MemoryUtil.memGetAddress(box);
        option("1c0608e9-370c-4710-8a58-cb6181c42423", quality > 0 ? 3 : constant ? 0 : 2);
        if (quality > 0) option("fcbf57a3-7ea5-4b0c-9644-69b40c39c391", quality);
        option("95f31b26-95a4-41aa-9303-246a7fc6eef1", keyframeEvery);
        option("8d390aac-dc5c-4200-b57f-814d04babab2", 0);
        // Fastest.
        option("98332df8-03cd-476b-89fa-3f9e442dec9f", 0);
        flag("9c27891a-ed7a-40e1-88e8-b22727a024ee", true);

        long type = type(H264, width, height);
        set(type, BITRATE, (int) Math.min(Integer.MAX_VALUE, bitrate));
        set(type, PROFILE, high ? 100 : 66);
        Com.check(Com.call(transform, 16, 0, type, 0), "use this size and framerate on the processor");
        Com.release(type);
        type = type(NV12, width, height);
        Com.check(Com.call(transform, 15, 0, type, 0), "use this size and framerate on the processor");
        Com.release(type);
        inBuffer = buffer(pictureBytes);
        in = sample(inBuffer);
        outBuffer = buffer(Math.max(1 << 20, pictureBytes * 2));
        out = sample(outBuffer);
        Com.call(transform, 23, 0x10000000, 0);
        Com.call(transform, 23, 0x10000003, 0);
    }

    /** A VARIANT is a type, three empty fields and the value. */
    private int option(String name, int value) {
        return option(name, 19, value);
    }

    private int flag(String name, boolean value) {
        return option(name, 11, value ? 0xFFFF : 0);
    }

    private int option(String name, int kind, int value) {
        long id = Com.guid(name), variant = MemoryUtil.nmemCalloc(1, 24);
        MemoryUtil.memPutShort(variant, (short) kind);
        MemoryUtil.memPutInt(variant + 8, value);
        int r = Com.call(settings, 9, id, variant);
        MemoryUtil.nmemFree(variant);
        MemoryUtil.nmemFree(id);
        return r;
    }

    private long buffer(int bytes) {
        Com.check(JNI.callPPI((long) bytes, box, mf.getFunctionAddress("MFCreateMemoryBuffer")), "make a buffer");
        return MemoryUtil.memGetAddress(box);
    }

    private long sample(long buffer) {
        Com.check(JNI.callPPI(box, 0L, mf.getFunctionAddress("MFCreateSample")), "make a picture");
        long s = MemoryUtil.memGetAddress(box);
        Com.call(s, 42, buffer);
        return s;
    }

    private long type(String sub, int width, int height) {
        Com.check(JNI.callPPI(box, 0L, mf.getFunctionAddress("MFCreateMediaType")), "describe the video");
        long t = MemoryUtil.memGetAddress(box);
        long k = Com.guid(MAJOR), v = Com.guid(VIDEO);
        Com.call(t, 24, k, v);
        MemoryUtil.nmemFree(k);
        MemoryUtil.nmemFree(v);
        k = Com.guid(SUB);
        v = Com.guid(sub);
        Com.call(t, 24, k, v);
        MemoryUtil.nmemFree(k);
        MemoryUtil.nmemFree(v);
        set(t, SIZE, (long) width << 32 | height);
        set(t, RATE, (long) fps << 32 | 1);
        set(t, INTERLACE, 2);
        return t;
    }

    private static void set(long type, String key, int value) {
        long k = Com.guid(key);
        Com.call(type, 21, k, value);
        MemoryUtil.nmemFree(k);
    }

    private static void set(long type, String key, long value) {
        long k = Com.guid(key);
        Com.call(type, 22, k, value);
        MemoryUtil.nmemFree(k);
    }

    void requestKey() {
        option("398c1b98-8353-475a-9ef2-8f265d260345", 1);
    }

    /**
     * Encodes a picture.
     *
     * @return the finished one with start codes, valid until the next call; null when the encoder wants more first
     */
    ByteBuffer encode(long pixels, long frame) {
        Com.check(Com.call(inBuffer, 3, box, 0, 0), "use a picture buffer");
        MemoryUtil.memCopy(pixels, MemoryUtil.memGetAddress(box), pictureBytes);
        Com.call(inBuffer, 4);
        Com.call(inBuffer, 6, pictureBytes);
        Com.call(in, 36, frame * 10_000_000L / fps);
        Com.call(in, 38, 10_000_000L / fps);
        Com.check(Com.call(transform, 24, 0, in, 0), "encode a picture");
        Com.call(outBuffer, 6, 0);
        MemoryUtil.memSet(ask, 0, 32);
        MemoryUtil.memPutAddress(ask + 8, out);
        int r = Com.call(transform, 25, 0, 1, ask, box);
        if (r == NEED_MORE) return null;
        Com.check(r, "encode a picture");
        Com.check(Com.call(outBuffer, 3, box, 0, box + 8), "read the encoded picture");
        ByteBuffer data = MemoryUtil.memByteBuffer(MemoryUtil.memGetAddress(box), MemoryUtil.memGetInt(box + 8));
        Com.call(outBuffer, 4);
        return data;
    }

    void destroy() {
        Com.release(in);
        Com.release(inBuffer);
        Com.release(out);
        Com.release(outBuffer);
        Com.release(settings);
        Com.release(transform);
        JNI.callP(mf.getFunctionAddress("MFShutdown"));
        MemoryUtil.nmemFree(box);
        MemoryUtil.nmemFree(ask);
    }
}
