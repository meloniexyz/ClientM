package com.clientm.module.impl;

import com.clientm.compat.AngelicaBridge;
import com.clientm.module.Category;
import com.clientm.module.Module;
import com.clientm.setting.IntSetting;

/**
 * Switches on Angelica's HUD caching: the HUD is drawn into an off-screen image a few times a second and that image
 * is reused on every frame in between, instead of redrawing every HUD element every frame.
 */
public class HudCachingModule extends Module {

    private static final String CONFIG = "com.gtnewhorizons.angelica.config.AngelicaConfig";

    private final IntSetting rate = add(new IntSetting("rate", "HUD updates per second", 30, 5, 60));

    /**
     * Pasting the cached HUD back costs the graphics card a full-screen read every frame (about 28 us at 1080p). When
     * the graphics card is what limits the frame rate, drawing the HUD directly is faster (2026-12-10, fight benchmark,
     * GTX 1660 SUPER at its power limit: 2956 -> 3030 FPS with caching off); when the CPU is the limit, caching wins
     * (about 6% more FPS). With this on, the module watches how long the game waits for the graphics card and picks.
     */
    private final com.clientm.setting.BoolSetting auto = add(
        new com.clientm.setting.BoolSetting("auto", "Off when the graphics card is the limit", true));

    /**
     * Share of the frame spent waiting for the graphics card above which caching is switched off, and below which it
     * goes back on. With caching off the card has less to do, so its wait drops to about 1% even when it is still the
     * limit; only a near-zero wait means the CPU is the limit.
     */
    private static final double GPU_BOUND = 0.04, CPU_BOUND = 0.002;
    /** How long a reading lasts, and how long a switch is kept at least (so it cannot flip back and forth). */
    private static final long WINDOW_NS = 2_000_000_000L, HOLD_NS = 20_000_000_000L;

    private static java.lang.reflect.Method gpuWait;
    private static boolean gpuWaitLooked;
    private long windowStart, windowWait, lastSwitch;
    private boolean cachingOn = true;

    public HudCachingModule() {
        super("hudcaching", "HUD Caching", Category.PERFORMANCE, true);
    }

    @Override
    public String description() {
        return AngelicaBridge.available() ? "Redraws the HUD a few times a second instead of every frame"
            : "Needs Angelica installed";
    }

    @Override
    public void onEnable() {
        apply();
    }

    @Override
    public void onDisable() {
        AngelicaBridge.setStatic(CONFIG, "hudCachingActive", false);
    }

    @Override
    public void onSettingsChanged() {
        if (enabled) apply();
    }

    private void apply() {
        AngelicaBridge.setStatic(CONFIG, "hudCachingFPS", rate.value);
        cachingOn = true;
        windowStart = 0;
        AngelicaBridge.setStatic(CONFIG, "hudCachingActive", true);
    }

    @Override
    public void onTick() {
        if (!auto.value) {
            if (!cachingOn) apply();
            return;
        }
        if (cheapPaste()) {
            // The paste costs almost nothing on ClientM's Vulkan renderer, so caching is always the faster choice
            // (2026-12-10, fight benchmark: old full paste with auto switching 2909 FPS, cheap paste with caching
            // kept on 2982 FPS, three pairs).
            if (!cachingOn) apply();
            return;
        }
        long waited = gpuWaitNanos();
        if (waited < 0) return; // not on Vulkan: keep caching
        long now = System.nanoTime();
        if (windowStart == 0) {
            windowStart = now;
            windowWait = waited;
            return;
        }
        long span = now - windowStart;
        if (span < WINDOW_NS) return;
        double share = (double) (waited - windowWait) / span;
        windowStart = now;
        windowWait = waited;
        if (now - lastSwitch < HOLD_NS) return;
        boolean want = cachingOn ? share < GPU_BOUND : share < CPU_BOUND;
        if (want == cachingOn) return;
        cachingOn = want;
        lastSwitch = now;
        com.clientm.ClientM.LOG.info(
            "HUD caching {}: the game waited for the graphics card {}% of the time",
            want ? "back on" : "off",
            String.format("%.1f", share * 100));
        AngelicaBridge.setStatic(CONFIG, "hudCachingActive", want);
    }

    private static Boolean cheap;

    private static boolean cheapPaste() {
        if (cheap == null) {
            try {
                cheap = (Boolean) Class.forName("com.clientm.vulkan.VulkanGate")
                    .getMethod("cheapHudPaste")
                    .invoke(null);
            } catch (Throwable t) {
                cheap = false;
            }
        }
        return cheap;
    }

    /** The Vulkan renderer's total wait for the graphics card, or -1 when it is not running. */
    private static long gpuWaitNanos() {
        if (!gpuWaitLooked) {
            gpuWaitLooked = true;
            try {
                gpuWait = Class.forName("com.clientm.vulkan.VulkanGate")
                    .getMethod("gpuWaitNanos");
                if (!Boolean.TRUE.equals(
                    Class.forName("com.clientm.vulkan.VulkanGate")
                        .getMethod("isEngaged")
                        .invoke(null)))
                    gpuWait = null;
            } catch (Throwable t) {
                gpuWait = null;
            }
        }
        if (gpuWait == null) return -1;
        try {
            return (Long) gpuWait.invoke(null);
        } catch (Throwable t) {
            gpuWait = null;
            return -1;
        }
    }
}
