package com.clientm.vulkan.meclipse;

import org.lwjgl.system.APIUtil;
import org.lwjgl.system.JNI;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.SharedLibrary;

import me.eigenraven.lwjgl3ify.api.Lwjgl3Aware;

/** Calls to Windows' sound interfaces: COM objects, whose methods are found by their place in a table. */
@Lwjgl3Aware
final class Com {

    private static final SharedLibrary OLE = APIUtil.apiCreateLibrary("ole32");

    private Com() {}

    /** Every thread that uses these objects has to do this first. */
    static void enter() {
        JNI.callPPI(0L, 0L, OLE.getFunctionAddress("CoInitializeEx"));
    }

    static void leave() {
        JNI.callP(OLE.getFunctionAddress("CoUninitialize"));
    }

    static long create(String type, String as) {
        long t = guid(type), a = guid(as), out = MemoryUtil.nmemCalloc(1, 8);
        try {
            check(JNI.callPPPPPI(t, 0L, 1L, a, out, OLE.getFunctionAddress("CoCreateInstance")), "create an object");
            return MemoryUtil.memGetAddress(out);
        } finally {
            MemoryUtil.nmemFree(t);
            MemoryUtil.nmemFree(a);
            MemoryUtil.nmemFree(out);
        }
    }

    static void freeTask(long memory) {
        JNI.callPP(memory, OLE.getFunctionAddress("CoTaskMemFree"));
    }

    /** The 16 bytes of an id like "A95664D2-9614-4F35-A746-DE8DB63617E6"; the caller frees them. */
    static long guid(String id) {
        String h = id.replace("-", "");
        long p = MemoryUtil.nmemAlloc(16);
        MemoryUtil.memPutInt(p, (int) Long.parseLong(h.substring(0, 8), 16));
        MemoryUtil.memPutShort(p + 4, (short) Integer.parseInt(h.substring(8, 12), 16));
        MemoryUtil.memPutShort(p + 6, (short) Integer.parseInt(h.substring(12, 16), 16));
        for (int i = 0; i < 8; i++)
            MemoryUtil.memPutByte(p + 8 + i, (byte) Integer.parseInt(h.substring(16 + 2 * i, 18 + 2 * i), 16));
        return p;
    }

    private static long method(long object, int place) {
        return MemoryUtil.memGetAddress(MemoryUtil.memGetAddress(object) + 8L * place);
    }

    static int call(long o, int place) {
        return JNI.callPI(o, method(o, place));
    }

    static int call(long o, int place, long a) {
        return JNI.callPPI(o, a, method(o, place));
    }

    static int call(long o, int place, long a, long b) {
        return JNI.invokePPPI(o, a, b, method(o, place));
    }

    static int call(long o, int place, long a, long b, long c) {
        return JNI.callPPPPI(o, a, b, c, method(o, place));
    }

    static int call(long o, int place, long a, long b, long c, long d) {
        return JNI.callPPPPPI(o, a, b, c, d, method(o, place));
    }

    static int call(long o, int place, long a, long b, long c, long d, long e) {
        return JNI.callPPPPPPI(o, a, b, c, d, e, method(o, place));
    }

    static int call(long o, int place, long a, long b, long c, long d, long e, long f) {
        return JNI.invokePPPPPPPI(o, a, b, c, d, e, f, method(o, place));
    }

    static void release(long object) {
        if (object != 0) call(object, 2);
    }

    static void check(int result, String what) {
        if (result < 0) throw new IllegalStateException(
            "Could not " + what + " (Windows error " + Integer.toHexString(result) + ")");
    }
}
