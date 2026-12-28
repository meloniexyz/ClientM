package com.clientm.module.impl;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.ToIntFunction;

import com.clientm.ClientM;
import com.clientm.module.Category;
import com.clientm.module.Module;
import com.clientm.setting.ActionSetting;
import com.clientm.setting.BoolSetting;
import com.clientm.setting.ChoiceSetting;
import com.clientm.setting.DetailLine;
import com.clientm.setting.HelpBoolSetting;
import com.clientm.setting.InfoSetting;
import com.clientm.setting.PickSetting;
import com.clientm.setting.Setting;
import com.google.gson.JsonObject;

/**
 * Fixes for hits the game itself loses or shows late in PvP. There are four versions, G, K1, K2 and K3, of which one is
 * in use. The menu shows {@link #rows}: each version with one simple line and a "See details" that expands, and
 * under them the options of the one in use.
 * <p>
 * K1 to K3 handle what the server sent at more points of a frame; see com.clientm.input.FramePackets. Their options
 * have a help text each.
 * <p>
 * G is a set of numbered fixes that work together and can be switched off one by one. All but v1 also work with K1 to
 * K3. The numbers mean the same in both games; a fix the game does not need is listed as already in it:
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

    public static final int G = 0, K1 = 1, K2 = 2, K3 = 3;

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

    /** One of G, K1, K2 and K3, with its texts. */
    private static final class Choice {

        final String name, summary, details;
        boolean open;

        Choice(String name, String summary, String details) {
            this.name = name;
            this.summary = summary;
            this.details = details;
        }
    }

    private static final String CHECKS = MC189 ? "1.8.9 itself looks at what the server sent once per frame. "
        : "1.7.10 itself looks at what the server sent only 20 times a second. ";

    private final Choice[] choices = { new Choice(
        "Hit Fix G",
        "ClientM's own, without extra looks",
        "The one ClientM always had: v1 to v5 below. The click fixes v2 to v5 also work with K1, K2 and K3. What differs is "
            + "how often the game looks at what the server sent: "
            + (MC189 ? "G leaves that to 1.8.9, once per frame." : "with v1, G looks once per frame.")),
        new Choice(
            "Hit Fix K1",
            "Looks for new hits around the end of a frame",
            CHECKS
                + "K1 also looks right before and right after each frame is put on screen. The simplest K version. In our tests "
                + "hits did not show noticeably sooner than with G."),
        new Choice(
            "Hit Fix K2",
            "Looks for new hits right before drawing",
            CHECKS
                + "K2 also looks right after a frame is put on screen, and again right before the next one is drawn, not at "
                + "the end of it like K1. In our tests hits showed about as soon as with K1."
                + (MC189 ? ""
                    : " It also makes the connection send your hits without waiting, which ClientM's Hodgepodge mod normally "
                        + "does already.")),
        new Choice(
            "Hit Fix K3",
            "K2, but looks even more often",
            CHECKS
                + "K3 does all that K2 does. With Multi Drain it also looks between the parts of a frame and right before the "
                + "frame is put on screen. In our tests hits showed about as soon as with K2."
                + (MC189 ? ""
                    : " With Network Thread, other players' movement does not wait for a look at all, but the game still only "
                        + "moves them 20 times a second.")
                + " With its options off it is the same as K2.") };

    private final ChoiceSetting version = add(new ChoiceSetting("version", "Version", G, "G", "K1", "K2", "K3"));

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

    private static final String HITREG = "Checks once more which player is under your crosshair, on every frame after the new "
        + "data is in. Normal reach and hitboxes. The game also checks this itself right before each click, so expect a "
        + "small difference at most.";
    private static final String MASK = "Your own hurt effect (the screen tilt) can start in the middle of the game's movement "
        + "and look like a glitch. This holds it back until the next game tick, at most 50 ms. Only the picture changes.";
    private final BoolSetting k1Hitreg = option("k1hitreg", "Better Hitreg", false, HITREG);
    private final BoolSetting k1Sprint = option(
        "k1sprint",
        "Better Sprint",
        false,
        "Stops your sprint and slows you down a little (to 80%) when you start to swing at a player or mob while still "
            + "sprinting.");
    private final BoolSetting k2Mask = option("k2mask", "Render Mask", true, MASK);
    private final BoolSetting k3Mask = option("k3mask", "Render Mask", true, MASK);
    private final BoolSetting k3Drain = option(
        "k3drain",
        "Multi Drain",
        true,
        "Also looks at what the server sent between drawing the world, your hand and the HUD, if the last look was at least "
            + "1 ms ago, and once more right before the frame is put on screen.");
    private final BoolSetting k3Thread = option(
        "k3thread",
        "Network Thread",
        false,
        "Other players' movement is applied the moment it arrives, if nothing else is waiting and nothing came in the last "
            + "2 ms. You will not see them move sooner, and the game may be using that player at the same time: turn it "
            + "off if players jitter or the game crashes.");
    private final BoolSetting k3Hitreg = option("k3hitreg", "Better Hitreg", false, HITREG);

    public HitFixModule() {
        super("hitfix", "Hit Fix", Category.MOVEMENT, true);
        instance = this;
    }

    private BoolSetting option(String id, String name, boolean on, String help) {
        return add(new HelpBoolSetting(id, name, on, help));
    }

    private BoolSetting version(String id, boolean needed, String summary, String details) {
        BoolSetting on = add(new BoolSetting(id, "Hit Fix v" + (versions.size() + 1), true));
        versions.add(new Version(on, needed, summary, details));
        return on;
    }

    @Override
    public String description() {
        return "Land your PvP hits. In use: " + version.label();
    }

    /** The menu's rows. The width of a text and the room for one decide where the details break into lines. */
    public List<Setting> rows(ToIntFunction<String> textWidth, int room) {
        List<Setting> rows = new ArrayList<>();
        for (int i = 0; i < choices.length; i++) {
            Choice c = choices[i];
            int index = i;
            rows.add(new PickSetting(c.name, () -> version.value == index, () -> version.set(index)));
            rows.add(new ActionSetting("", c.summary, c.open ? "Hide details" : "See details", () -> c.open = !c.open));
            if (c.open) details(rows, c.details, textWidth, room);
        }
        // Under all four, so that switching does not move them.
        rows.add(new DetailLine("Options of " + choices[version.value].name + ":"));
        if (version.value == G) fixes(rows, textWidth, room);
        else if (version.value == K1) Collections.addAll(rows, k1Hitreg, k1Sprint);
        else if (version.value == K2) rows.add(k2Mask);
        else {
            Collections.addAll(rows, k3Drain, k3Mask);
            rows.add(MC189 ? new InfoSetting("", k3Thread.name, () -> "Only on 1.7.10") : k3Thread);
            rows.add(k3Hitreg);
        }
        if (version.value != G) {
            rows.add(new DetailLine("Click fixes, the same as in G:"));
            fixes(rows, textWidth, room);
        }
        // On 1.8.9 the 1.7 Animations module has the hurt camera.
        if (!MC189) rows.add(hurtCamera17);
        return rows;
    }

    /** The numbered fixes; v1 only with G. */
    private void fixes(List<Setting> rows, ToIntFunction<String> textWidth, int room) {
        for (Version v : versions) {
            if (v.on == packets && version.value != G) continue;
            if (v.needed) rows.add(v.on);
            else rows.add(new InfoSetting("", v.on.name, () -> MC189 ? "Already in 1.8.9" : "Already in 1.7.10"));
            rows.add(new ActionSetting("", v.summary, v.open ? "Hide details" : "See details", () -> v.open = !v.open));
            if (v.open) details(rows, v.details, textWidth, room);
        }
    }

    private static void details(List<Setting> rows, String text, ToIntFunction<String> textWidth, int room) {
        for (String line : wrap(text, textWidth, room)) rows.add(new DetailLine(line));
    }

    /** Breaks a text into lines that fit. */
    public static List<String> wrap(String text, ToIntFunction<String> textWidth, int room) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            if (line.length() > 0 && textWidth.applyAsInt(line + " " + word) > room) {
                lines.add(line.toString());
                line.setLength(0);
            }
            if (line.length() > 0) line.append(' ');
            line.append(word);
        }
        lines.add(line.toString());
        return lines;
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

    /** The version in use, or -1 while Hit Fix is off. */
    public static int version() {
        return instance != null && instance.enabled ? instance.version.value : -1;
    }

    /** One of the click fixes v2 to v5, which work with every version. */
    private static boolean on(BoolSetting fix) {
        return version() >= G && fix.value;
    }

    /** v1, which is G's alone: K1 to K3 have their own times to look at what the server sent. */
    private static boolean packetsEachFrame() {
        return version() == G && instance.packets.value;
    }

    public static boolean betterHitreg() {
        int v = version();
        return v == K1 && instance.k1Hitreg.value || v == K3 && instance.k3Hitreg.value;
    }

    public static boolean betterSprint() {
        return version() == K1 && instance.k1Sprint.value;
    }

    public static boolean renderMask() {
        int v = version();
        return v == K2 && instance.k2Mask.value || v == K3 && instance.k3Mask.value;
    }

    public static boolean multiDrain() {
        return version() == K3 && instance.k3Drain.value;
    }

    public static boolean networkThread() {
        return version() == K3 && instance.k3Thread.value;
    }

    @Override
    public void onTick() {
        com.clientm.input.FramePackets.tick();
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
        return (packetsEachFrame() || version() >= K1) && instance.hurtCamera17.value;
    }

    // #if MC189
    // #else
    private boolean logged;
    private boolean errorLogged;

    /** v1, called right before each frame is put on screen; see MixinMinecraft_HitFix. */
    public static void frame() {
        if (packetsEachFrame()) instance.run();
    }

    private void run() {
        try {
            if (mc.theWorld == null || mc.thePlayer == null) return;
            // A paused singleplayer game handles nothing until it is unpaused.
            if (mc.currentScreen != null && mc.isSingleplayer() && mc.currentScreen.doesGuiPauseGame()) return;
            net.minecraft.client.network.NetHandlerPlayClient handler = mc.getNetHandler();
            if (handler == null) handler = mc.thePlayer.sendQueue;
            if (handler == null) return;
            net.minecraft.network.NetworkManager network = handler.getNetworkManager();
            if (network == null || !network.isChannelOpen()) return;
            // Most frames have nothing waiting; the full handling would still flush the connection every frame.
            if (((com.clientm.mixins.AccessorNetworkManager_Received) network).clientm$getReceivedPackets()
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
