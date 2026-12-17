package com.clientm.vulkan.meclipse;

import java.lang.invoke.MethodHandles;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.lwjgl.system.APIUtil;
import org.lwjgl.system.Callback;
import org.lwjgl.system.CallbackI;
import org.lwjgl.system.JNI;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.libffi.LibFFI;

import me.eigenraven.lwjgl3ify.api.Lwjgl3Aware;

/**
 * Opens the sound of the game alone (Windows 10 version 2004 and newer). Windows hands it over by calling an object of
 * ours, which is built here by hand: a table with its four methods.
 */
@Lwjgl3Aware
final class ProcessSound {

    /** A method of the object. Methods with fewer arguments are given meaningless extra ones. */
    @Lwjgl3Aware
    @FunctionalInterface
    interface Method extends CallbackI {

        Callback.Descriptor DESCRIPTOR = new Callback.Descriptor(
            Method.class,
            MethodHandles.lookup(),
            APIUtil.apiCreateCIF(
                LibFFI.ffi_type_pointer,
                LibFFI.ffi_type_pointer,
                LibFFI.ffi_type_pointer,
                LibFFI.ffi_type_pointer));

        @Override
        default Callback.Descriptor getDescriptor() {
            return DESCRIPTOR;
        }

        @Override
        default void callback(long result, long arguments) {
            APIUtil.apiClosureRetP(
                result,
                call(
                    MemoryUtil.memGetAddress(MemoryUtil.memGetAddress(arguments)),
                    MemoryUtil.memGetAddress(MemoryUtil.memGetAddress(arguments + 8)),
                    MemoryUtil.memGetAddress(MemoryUtil.memGetAddress(arguments + 16))));
        }

        long call(long self, long a, long b);
    }

    private static final long NO_INTERFACE = 0x80004002L;
    private static volatile CountDownLatch done;
    /** Made once and kept: Windows may still look at it after the answer. */
    private static long object;

    private static boolean worked, failed;

    private ProcessSound() {}

    /** Whether this Windows cannot do it at all; one that did it before only has a problem for the moment. */
    static synchronized boolean unsupported() {
        return failed && !worked;
    }

    private static long object() {
        if (object != 0) return object;
        long[] known = { Com.guid("00000000-0000-0000-C000-000000000046"),
            Com.guid("41D949AB-9862-444A-80F6-C261334DA5EB"), Com.guid("94EA2B94-E9CC-49E0-C0FF-EE64CA8F5B90") };
        Method query = (self, id, out) -> {
            for (long k : known) if (MemoryUtil.memGetLong(k) == MemoryUtil.memGetLong(id)
                && MemoryUtil.memGetLong(k + 8) == MemoryUtil.memGetLong(id + 8)) {
                    MemoryUtil.memPutAddress(out, self);
                    return 0;
                }
            MemoryUtil.memPutAddress(out, 0);
            return NO_INTERFACE;
        };
        Method count = (self, a, b) -> 1;
        Method completed = (self, operation, b) -> {
            CountDownLatch d = done;
            if (d != null) d.countDown();
            return 0;
        };
        long o = MemoryUtil.nmemAlloc(40);
        MemoryUtil.memPutAddress(o, o + 8);
        MemoryUtil.memPutAddress(o + 8, query.address());
        MemoryUtil.memPutAddress(o + 16, count.address());
        MemoryUtil.memPutAddress(o + 24, count.address());
        MemoryUtil.memPutAddress(o + 32, completed.address());
        return object = o;
    }

    /** An audio client that hears this process and the ones it started. */
    static synchronized long open() {
        long box = MemoryUtil.nmemCalloc(16, 8), iid = Com.guid("1CB9AD4C-DBFA-4c32-B178-C2F568A703B2");
        java.nio.ByteBuffer name = MemoryUtil.memUTF16("VAD\\Process_Loopback");
        try {
            // What to listen to: this process, with its children.
            long what = box + 32;
            MemoryUtil.memPutInt(what, 1);
            MemoryUtil.memPutInt(
                what + 4,
                JNI.callI(
                    APIUtil.apiCreateLibrary("kernel32")
                        .getFunctionAddress("GetCurrentProcessId")));
            long variant = box + 64;
            MemoryUtil.memPutShort(variant, (short) 65);
            MemoryUtil.memPutInt(variant + 8, 12);
            MemoryUtil.memPutAddress(variant + 16, what);
            done = new CountDownLatch(1);
            Com.check(
                JNI.callPPPPPI(
                    MemoryUtil.memAddress(name),
                    iid,
                    variant,
                    object(),
                    box,
                    APIUtil.apiCreateLibrary("Mmdevapi")
                        .getFunctionAddress("ActivateAudioInterfaceAsync")),
                "listen to the game alone");
            long operation = MemoryUtil.memGetAddress(box);
            try {
                if (!done.await(3, TimeUnit.SECONDS)) throw new IllegalStateException("Windows did not answer");
                Com.check(Com.call(operation, 3, box + 8, box + 16), "listen to the game alone");
                Com.check(MemoryUtil.memGetInt(box + 8), "listen to the game alone");
                worked = true;
                return MemoryUtil.memGetAddress(box + 16);
            } finally {
                Com.release(operation);
            }
        } catch (InterruptedException e) {
            throw new IllegalStateException("Interrupted");
        } catch (RuntimeException | LinkageError e) {
            failed = true;
            throw e;
        } finally {
            MemoryUtil.memFree(name);
            MemoryUtil.nmemFree(iid);
            MemoryUtil.nmemFree(box);
        }
    }
}
