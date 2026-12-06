package com.clientm.render;

import java.lang.reflect.Field;

import net.minecraft.client.Minecraft;

import com.clientm.ClientM;

import cpw.mods.fml.common.Loader;

/**
 * Practice servers (PotPvP and similar) move players between duels with a "dimension swap": the client is sent to the
 * Nether and straight back, often several times in a row, and the server then sends every chunk again. Each swap tears
 * down and rebuilds the terrain renderer. Players saw single chunks stay invisible after a duel started; walking away
 * or F3+A brought them back. So once the swaps stop (no new one for 1.5 seconds), the terrain is rebuilt once, as
 * F3+A does, and any chunk whose drawing got lost on the way is drawn again.
 *
 * Other servers (Minemen) send only an arena's own chunks, none of the void around it. By default Angelica draws a
 * chunk only once all eight chunks around it have arrived, so the arena's outer ring was never drawn, and its entity
 * culling hid the players standing there. Angelica's "vanilla chunk tracking" draws a chunk as soon as it arrives,
 * like vanilla does. It is off by default and kept in a config Angelica may read again, so ClientM keeps it on.
 */
public final class ChunkSafetyNet {

    private static final long SETTLE_MS = 1500;

    private static volatile long lastRespawn;
    private static int ticks;
    /** AngelicaConfig.useVanillaChunkTracking, or null once it turned out to be missing. */
    private static Field vanillaTracking;
    private static boolean trackingResolved;

    private ChunkSafetyNet() {}

    /** A respawn packet (a dimension change or swap) was handled (MixinNetHandlerPlayClient_Respawn). */
    public static void respawned() {
        lastRespawn = System.currentTimeMillis();
    }

    /** Called every client tick. */
    public static void tick() {
        if (ticks++ % 20 == 0) keepVanillaChunkTracking();
        long at = lastRespawn;
        if (at == 0 || System.currentTimeMillis() - at < SETTLE_MS) return;
        lastRespawn = 0;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null || mc.renderGlobal == null) return;
        mc.renderGlobal.loadRenderers();
        ClientM.LOG.info("Terrain rebuilt after a dimension change");
    }

    /**
     * Turns Angelica's vanilla chunk tracking on, and back on if its config was read again. Angelica reads it every
     * frame.
     */
    private static void keepVanillaChunkTracking() {
        if (!trackingResolved) {
            trackingResolved = true;
            if (!Loader.isModLoaded("angelica")) return;
            try {
                vanillaTracking = Class.forName("com.gtnewhorizons.angelica.config.AngelicaConfig")
                    .getField("useVanillaChunkTracking");
            } catch (Throwable t) {
                ClientM.LOG.warn("Angelica's vanilla chunk tracking option was not found: {}", t.toString());
            }
        }
        if (vanillaTracking == null) return;
        try {
            if (!vanillaTracking.getBoolean(null)) {
                vanillaTracking.setBoolean(null, true);
                ClientM.LOG
                    .info("Turned on Angelica's vanilla chunk tracking (chunks draw before their neighbours arrive)");
            }
        } catch (Throwable t) {
            vanillaTracking = null;
            ClientM.LOG.warn("Could not turn on Angelica's vanilla chunk tracking: {}", t.toString());
        }
    }
}
