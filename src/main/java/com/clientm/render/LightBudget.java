package com.clientm.render;

import java.util.Iterator;
import java.util.LinkedHashSet;

import net.minecraft.client.Minecraft;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;

/**
 * Spreads a burst of light updates over several frames. When many blocks change at once (explosions, flowing water,
 * trees growing in new chunks), Minecraft works out the new light for all of them in one frame, which was seen to
 * take up to 34 ms. Here the first millisecond's worth is done at once, as always, and the rest a millisecond per
 * frame. CLIENTM_LIGHT_BUDGET_US sets another limit (0: none).
 *
 * One update alone can take that long, so one that makes things brighter may also stop in the middle: the places it
 * has not reached are then updated later. One that makes things darker is never stopped, as it first sets
 * everything around to black.
 */
public final class LightBudget {

    private static final long BUDGET = budget();
    /** Updates waiting, packed; each once, oldest first. */
    private static final LinkedHashSet<Long> waiting = new LinkedHashSet<>();
    private static World world;
    private static Thread game;
    private static long spent, started;
    private static boolean inside, mayStop, stopped;

    private LightBudget() {}

    private static long budget() {
        try {
            String v = System.getenv("CLIENTM_LIGHT_BUDGET_US");
            return v == null ? 1_000_000L : Long.parseLong(v.trim()) * 1000L;
        } catch (NumberFormatException e) {
            return 1_000_000L;
        }
    }

    /** Once per frame, on the game thread. */
    public static void frame() {
        if (BUDGET <= 0) return;
        game = Thread.currentThread();
        spent = 0;
        inside = false;
        World now = Minecraft.getMinecraft().theWorld;
        if (now != world) {
            world = now;
            waiting.clear();
        }
        while (!waiting.isEmpty() && spent < BUDGET) {
            Iterator<Long> it = waiting.iterator();
            long p = it.next();
            it.remove();
            world.updateLightByType(
                (p & 0x800) != 0 ? EnumSkyBlock.Sky : EnumSkyBlock.Block,
                (int) (p >> 38),
                (int) (p & 0xFF),
                (int) (p << 26 >> 38));
        }
    }

    private static boolean mine(World w) {
        return BUDGET > 0 && w == world && Thread.currentThread() == game;
    }

    private static void wait(EnumSkyBlock type, int x, int y, int z) {
        waiting.add((long) x << 38 | ((long) z & 0x3FFFFFF) << 12 | (type == EnumSkyBlock.Sky ? 0x800 : 0) | y & 0xFF);
    }

    /** Before a light update. True when it is left for a later frame. */
    public static boolean later(World w, EnumSkyBlock type, int x, int y, int z) {
        if (!mine(w) || inside) return false;
        if (spent >= BUDGET && y >= 0 && y < 256) {
            wait(type, x, y, z);
            return true;
        }
        inside = true;
        mayStop = stopped = false;
        started = System.nanoTime();
        return false;
    }

    /** The place the update starts at has been looked at. */
    public static void start(World w, int before, int after) {
        if (inside && mine(w)) mayStop = after > before;
    }

    /** Whether the update under way has to stop, leaving this place for a later frame. */
    public static boolean stop(World w, EnumSkyBlock type, int x, int y, int z) {
        if (!inside || !mayStop || y < 0 || y > 255 || !mine(w)) return false;
        if (!stopped && System.nanoTime() - started < BUDGET - spent) return false;
        stopped = true;
        wait(type, x, y, z);
        return true;
    }

    public static void done(World w) {
        if (!inside || !mine(w)) return;
        inside = false;
        spent += System.nanoTime() - started;
    }
}
