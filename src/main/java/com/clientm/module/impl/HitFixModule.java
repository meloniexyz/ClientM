package com.clientm.module.impl;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

// #if MC189
// #else
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.network.NetworkManager;

import com.clientm.ClientM;
import com.clientm.mixins.AccessorNetworkManager_Received;
// #endif
import com.clientm.module.Category;
import com.clientm.module.Module;
import com.clientm.setting.ActionSetting;
import com.clientm.setting.BoolSetting;
import com.clientm.setting.DetailLine;
import com.clientm.setting.InfoSetting;
import com.clientm.setting.Setting;
import com.google.gson.JsonObject;

/**
 * Fixes for hits the game itself loses or shows late in PvP, as numbered versions that work together and can be switched off one by one. The numbers mean
 * the same in both games; a version the game does not need is listed as already in it. The menu shows
 * {@link #rows}: each version with one simple line and a "See details" that expands.
 * <ul>
 * <li>v1 (1.7.10): 1.7 handles what the server sends once per game tick (every 50 ms); 1.8 handles it on every
 * rendered frame. Every frame runs the game's own packet handling (NetworkManager.processReceivedPackets) right before
 * it is put on screen, the same way the tick does it. See MixinMinecraft_HitFix.</li>
 * <li>v2 (1.8.9): after a click that hits nothing, 1.8 ignores the attack button for up to 10 ticks in survival and
 * adventure mode. See MixinMinecraft_HitDelay.</li>
 * <li>v3 (1.8.9): 1.8 finds what you are aiming at with the head's yaw, which follows the mouse once per game tick, so
 * clicks were checked against where you looked up to 50 ms earlier, left to right only. See
 * MixinEntityLivingBase_AimDelay.</li>
 * <li>v4: see FreshAim.</li>
 * <li>v5: see HotkeyOrder.</li>
 * </ul>
 */
public class HitFixModule extends Module {

    private static HitFixModule instance;

    // #if MC189
    // $$ private static final boolean MC189 = true;
    // #else
    private static final boolean MC189 = false;
    // #endif

    private static final class Version {

        final BoolSetting on;
        final boolean needed;
        final String summary, details;
        boolean open;

        Version(BoolSetting on, boolean needed, String summary, String details) {
            this.on = on;
            this.needed = needed;
            this.summary = summary;
            this.details = details;
        }
    }

    private final List<Version> versions = new ArrayList<>();

    // Both games keep all of these: the launcher copies this mod's settings between them as a whole.
    private final BoolSetting packets = version(
        "packets",
        !MC189,
        "Hits and knockback show right away",
        "1.7 looks at what the server sent only 20 times a second, so hits, knockback and where players are could show up "
            + "to 50 ms late. With this on, it looks on every frame, as 1.8 does. You react to a hit sooner and aim at "
            + "where the player really is.");
    private final BoolSetting hitDelay = version(
        "hitdelay",
        MC189,
        "A missed swing no longer blocks your next hit",
        "In 1.8, a swing that misses makes the game ignore your next clicks for up to half a second, which breaks combos. "
            + "With this on, every click counts, as in 1.7. It does not click for you or change your reach.");
    private final BoolSetting aimDelay = version(
        "aimdelay",
        MC189,
        "Flicks hit the player under your crosshair",
        "1.8 checks a hit against where you looked left or right up to 50 ms ago, so a quick flick onto a player, or "
            + "following one who strafes, could miss. With this on, it uses where you aim right now, as in 1.7. Reach and "
            + "hitboxes stay the same.");
    private final BoolSetting freshAim = version(
        "freshaim",
        true,
        "Hits use your very latest mouse movement",
        "The game checks a hit with the aim of the last frame it drew. With this on, it reads the mouse once more just "
            + "before the check, so a moving player is easier to stay on. That is up to one frame newer: about 16 ms at 60 "
            + "FPS, 2 ms at 500 FPS.");
    private final BoolSetting hitsAfterBlock = version(
        "afterblock",
        true,
        "Block-hitting no longer loses hits",
        "If you stop blocking and hit within the same 50 ms, the game throws that hit away. With this on, it goes out on "
            + "the next tick, right after the block has ended. Hits while you are still blocking do nothing, as always, so "
            + "servers see normal block-hitting.");
    private final BoolSetting hurtCamera17 = add(new BoolSetting("hurtcam17", "1.7 hurt camera", false));

    public HitFixModule() {
        super("hitfix", "Hit Fix", Category.MOVEMENT, true);
        instance = this;
    }

    private BoolSetting version(String id, boolean needed, String summary, String details) {
        BoolSetting on = add(new BoolSetting(id, "Hit Fix v" + (versions.size() + 1), true));
        versions.add(new Version(on, needed, summary, details));
        return on;
    }

    @Override
    public String description() {
        return "Land your PvP hits: v1 to v5";
    }

    /** The menu's rows. The width of a text and the room for one decide where the details break into lines. */
    public List<Setting> rows(ToIntFunction<String> textWidth, int room) {
        List<Setting> rows = new ArrayList<>();
        for (Version v : versions) {
            if (v.needed) rows.add(v.on);
            else rows.add(new InfoSetting("", v.on.name, () -> MC189 ? "Already in 1.8.9" : "Already in 1.7.10"));
            rows.add(new ActionSetting("", v.summary, v.open ? "Hide details" : "See details", () -> v.open = !v.open));
            if (!v.open) continue;
            StringBuilder line = new StringBuilder();
            for (String word : v.details.split(" ")) {
                if (line.length() > 0 && textWidth.applyAsInt(line + " " + word) > room) {
                    rows.add(new DetailLine(line.toString()));
                    line.setLength(0);
                }
                if (line.length() > 0) line.append(' ');
                line.append(word);
            }
            rows.add(new DetailLine(line.toString()));
        }
        // On 1.8.9 the 1.7 Animations module has the hurt camera.
        if (!MC189) rows.add(hurtCamera17);
        return rows;
    }

    /**
     * Settings saved up to 0.15.0: Hit Fix was only v1, and v2 was a mod of its own ("hitdelay"). Whichever was
     * switched off stays off, without taking the other versions with it.
     */
    public static void migrate(JsonObject root) {
        JsonObject old = root.has("hitfix") ? root.getAsJsonObject("hitfix") : new JsonObject();
        JsonObject settings = old.has("settings") ? old.getAsJsonObject("settings") : new JsonObject();
        if (settings.has("packets")) return;
        if (old.has("enabled")) settings.add("packets", old.get("enabled"));
        if (root.has("hitdelay")) settings.add(
            "hitdelay",
            root.getAsJsonObject("hitdelay")
                .get("enabled"));
        old.addProperty("enabled", true);
        old.add("settings", settings);
        root.add("hitfix", old);
    }

    private static boolean on(BoolSetting version) {
        return instance.enabled && version.value;
    }

    /** v2: how many ticks a missed click blocks the next ones, given the game's own number. */
    public static int afterMiss(int vanilla) {
        return instance != null && on(instance.hitDelay) ? 0 : vanilla;
    }

    /** v3: whether your own look follows the mouse right away. */
    public static boolean currentAim() {
        return instance != null && on(instance.aimDelay);
    }

    /** v4: whether the mouse is read again before hits are checked. */
    public static boolean freshAim() {
        return instance != null && on(instance.freshAim);
    }

    /** v5: whether hits made after letting go of a block, but before the game noticed, count on the next tick. */
    public static boolean hitsAfterBlock() {
        return instance != null && on(instance.hitsAfterBlock);
    }

    /** Whether the hurt camera should keep its 1.7 look; see MixinEntityRenderer_HurtCam17. */
    public static boolean hurtCamera17() {
        return instance != null && on(instance.packets) && instance.hurtCamera17.value;
    }

    // #if MC189
    // #else
    private boolean logged;
    private boolean errorLogged;

    /** v1, called right before each frame is put on screen; see MixinMinecraft_HitFix. */
    public static void frame() {
        if (instance != null && on(instance.packets)) instance.run();
    }

    private void run() {
        try {
            if (mc.theWorld == null || mc.thePlayer == null) return;
            // A paused singleplayer game handles nothing until it is unpaused.
            if (mc.currentScreen != null && mc.isSingleplayer() && mc.currentScreen.doesGuiPauseGame()) return;
            NetHandlerPlayClient handler = mc.getNetHandler();
            if (handler == null) handler = mc.thePlayer.sendQueue;
            if (handler == null) return;
            NetworkManager network = handler.getNetworkManager();
            if (network == null || !network.isChannelOpen()) return;
            // Most frames have nothing waiting; the full handling would still flush the connection every frame.
            if (((AccessorNetworkManager_Received) network).clientm$getReceivedPackets()
                .isEmpty()) return;
            network.processReceivedPackets();
            if (!logged) {
                logged = true;
                ClientM.LOG.info("Hit Fix is active");
            }
        } catch (Throwable t) {
            // A failed frame is skipped; the next frame tries again.
            if (!errorLogged) {
                errorLogged = true;
                ClientM.LOG.warn("Hit Fix frame failed", t);
            }
        }
    }
    // #endif
}
