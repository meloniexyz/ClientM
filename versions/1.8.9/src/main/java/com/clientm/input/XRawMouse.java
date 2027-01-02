package com.clientm.input;

import com.sun.jna.Library;
import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.NativeLong;
import com.sun.jna.Pointer;
import com.sun.jna.ptr.IntByReference;

/**
 * Raw mouse movement on Linux, for {@link RawMouse}: the X server's "raw motion" events (XInput 2), which carry what
 * the mouse measured before pointer speed and acceleration. Needs no special rights, and also works on Wayland
 * desktops, where the game runs through XWayland.
 *
 * It has its own connection to the X server, read by its own thread, so the game's window is not involved.
 */
final class XRawMouse {

    /** The JNA library 1.8.9 comes with (3.4.0) is enough. */
    private interface X11 extends Library {

        Pointer XOpenDisplay(String name);

        NativeLong XDefaultRootWindow(Pointer display);

        int XQueryExtension(Pointer display, String name, IntByReference opcode, IntByReference event,
            IntByReference error);

        int XNextEvent(Pointer display, Pointer event);

        int XGetEventData(Pointer display, Pointer cookie);

        void XFreeEventData(Pointer display, Pointer cookie);

        int XFlush(Pointer display);

        int XCloseDisplay(Pointer display);
    }

    private interface XInput extends Library {

        int XIQueryVersion(Pointer display, IntByReference major, IntByReference minor);

        int XISelectEvents(Pointer display, NativeLong window, Pointer masks, int count);
    }

    private static final int GENERIC_EVENT = 35, RAW_MOTION = 17, ALL_MASTER_DEVICES = 1;

    private double x, y;
    private volatile boolean closed;

    private XRawMouse() {}

    /** Connects, or says why not by throwing. */
    static XRawMouse open() {
        X11 x11 = (X11) Native.loadLibrary("X11", X11.class);
        XInput xi = (XInput) Native.loadLibrary("Xi", XInput.class);
        Pointer display = x11.XOpenDisplay(null);
        if (display == null) throw new IllegalStateException("no X server");
        IntByReference opcode = new IntByReference();
        // From version 2.1 on, raw events also arrive while a window (the game's) holds the pointer.
        IntByReference major = new IntByReference(2), minor = new IntByReference(2);
        if (x11.XQueryExtension(display, "XInputExtension", opcode, new IntByReference(), new IntByReference()) == 0
            || xi.XIQueryVersion(display, major, minor) != 0
            || major.getValue() == 2 && minor.getValue() < 1) {
            x11.XCloseDisplay(display);
            throw new IllegalStateException("the X server has no XInput 2.1");
        }
        // XIEventMask { int deviceid; int mask_len; unsigned char *mask; }, one bit for each kind of event
        Memory bits = new Memory(4);
        bits.clear();
        bits.setByte(RAW_MOTION >> 3, (byte) (1 << (RAW_MOTION & 7)));
        Memory mask = new Memory(8 + Pointer.SIZE);
        mask.setInt(0, ALL_MASTER_DEVICES);
        mask.setInt(4, (int) bits.size());
        mask.setPointer(8, bits);
        xi.XISelectEvents(display, x11.XDefaultRootWindow(display), mask, 1);
        x11.XFlush(display);

        XRawMouse mouse = new XRawMouse();
        Thread thread = new Thread(() -> mouse.run(x11, display, opcode.getValue()), "ClientM raw mouse");
        thread.setDaemon(true);
        thread.start();
        return mouse;
    }

    private void run(X11 x11, Pointer display, int opcode) {
        Memory event = new Memory(24 * 8); // XEvent
        // The offsets below are those of 64-bit Linux, the only one the launcher runs on.
        while (!closed) {
            x11.XNextEvent(display, event);
            if (event.getInt(0) != GENERIC_EVENT || event.getInt(32) != opcode) continue;
            if (x11.XGetEventData(display, event) == 0) continue;
            try {
                if (event.getInt(36) == RAW_MOTION) add(event.getPointer(48));
            } finally {
                x11.XFreeEventData(display, event);
            }
        }
        x11.XCloseDisplay(display);
    }

    /** XIRawEvent: the mask says which axes moved (0 is x, 1 is y, more are wheels), raw_values only holds those. */
    private void add(Pointer raw) {
        if (raw.getInt(64) < 1) return;
        int axes = raw.getPointer(72)
            .getByte(0);
        Pointer values = raw.getPointer(88);
        double dx = 0, dy = 0;
        int at = 0;
        if ((axes & 1) != 0) dx = values.getDouble(8L * at++);
        if ((axes & 2) != 0) dy = values.getDouble(8L * at);
        synchronized (this) {
            x += dx;
            y += dy;
        }
    }

    /** The whole pixels moved since the last call, in out[0] and out[1]; what is left over counts next time. */
    synchronized void take(float[] out) {
        out[0] = (float) (long) x;
        out[1] = (float) (long) y;
        x -= out[0];
        y -= out[1];
    }

    /** The thread ends with the next movement. */
    void close() {
        closed = true;
    }
}
