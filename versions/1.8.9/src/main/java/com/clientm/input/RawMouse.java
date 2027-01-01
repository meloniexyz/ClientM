package com.clientm.input;

import net.java.games.input.Controller;
import net.java.games.input.Mouse;
import net.java.games.input.RawInputEnvironmentPlugin;

import com.clientm.ClientM;

/**
 * Mouse movement straight from Windows' raw input, through the JInput library 1.8.9 comes with: what the mouse itself
 * measured, before Windows' pointer speed and acceleration. Whenever raw input gives nothing usable, the game's own
 * movement is used.
 *
 * On Linux the movement comes from the X server instead, see {@link XRawMouse}.
 */
public final class RawMouse {

    /** Movement the mouse may have made between two reads: a quarter second at 8000 reports a second. */
    private static final int QUEUE = 2048;
    /** After a longer pause (a screen, another window) what has piled up is old and thrown away. */
    private static final long PAUSE_NS = 250_000_000L;
    /** The game saw this many pixels of movement and raw input none: the mouse is not one of those found. */
    private static final int MISSED = 200;
    /** No mouse moves this far in one frame: a tablet or remote desktop, which reports positions, not movement. */
    private static final int TOO_FAR = 20_000;
    private static final long RESCAN_NS = 10_000_000_000L;

    private static final boolean WINDOWS = System.getProperty("os.name", "")
        .startsWith("Windows");

    private volatile Mouse[] mice = new Mouse[0];
    /** Linux: in place of the mice, and the movement last taken from it. */
    private volatile XRawMouse xMouse;
    private final float[] taken = new float[2];
    private volatile boolean scanning;
    private long lastScan = System.nanoTime() - RESCAN_NS;
    private long lastRead;
    private int missed;
    private volatile boolean unusable;

    public int x, y;

    /** Looks for mice again; also after one was plugged in. */
    public void start() {
        unusable = false;
        scan();
    }

    public void stop() {
        mice = new Mouse[0];
        XRawMouse x = xMouse;
        xMouse = null;
        if (x != null) x.close();
    }

    /** On its own thread: finding the devices takes a moment, and the game must not wait for it. */
    private void scan() {
        if (scanning) return;
        scanning = true;
        lastScan = System.nanoTime();
        Thread thread = new Thread(() -> {
            try {
                if (!WINDOWS) {
                    if (xMouse == null) {
                        xMouse = XRawMouse.open();
                        ClientM.LOG.info("Raw Mouse Input: reading the X server's raw movement");
                    }
                    return;
                }
                java.util.List<Mouse> found = new java.util.ArrayList<>();
                for (Controller c : new RawInputEnvironmentPlugin().getControllers()) {
                    if (!(c instanceof Mouse)) continue;
                    c.setEventQueueSize(QUEUE);
                    found.add((Mouse) c);
                }
                mice = found.toArray(new Mouse[0]);
                ClientM.LOG.info("Raw Mouse Input: {} mice found", found.size());
            } catch (Throwable t) {
                ClientM.LOG.warn("Raw Mouse Input is not available, using the normal mouse", t);
                if (!WINDOWS) unusable = true; // trying again would not change it
            } finally {
                scanning = false;
            }
        }, "ClientM raw mouse search");
        thread.setDaemon(true);
        thread.start();
    }

    /**
     * Reads the movement since the last call into x and y (up is positive, as in the game).
     *
     * @param normalX what the game measured
     * @return false: use the game's own movement
     */
    public boolean read(int normalX, int normalY) {
        long now = System.nanoTime();
        boolean old = now - lastRead > PAUSE_NS;
        lastRead = now;
        if (unusable) return false;
        Mouse[] all = mice;
        float rawX = 0, rawY = 0;
        for (Mouse mouse : all) {
            if (!mouse.poll()) continue;
            rawX += mouse.getX()
                .getPollData();
            rawY += mouse.getY()
                .getPollData();
        }
        XRawMouse x11 = xMouse;
        if (x11 != null) {
            x11.take(taken);
            rawX += taken[0];
            rawY += taken[1];
        }
        if (old) return false;
        if (Math.abs(rawX) > TOO_FAR || Math.abs(rawY) > TOO_FAR) {
            unusable = true;
            ClientM.LOG.warn("Raw Mouse Input: this mouse reports positions, not movement; using the normal mouse");
            return false;
        }
        if (rawX != 0 || rawY != 0) missed = 0;
        else missed += Math.abs(normalX) + Math.abs(normalY);
        if (all.length == 0 && x11 == null || missed > MISSED) {
            if (now - lastScan > RESCAN_NS) scan();
            return false;
        }
        x = Math.round(rawX);
        y = -Math.round(rawY);
        return true;
    }
}
