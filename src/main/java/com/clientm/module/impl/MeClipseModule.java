package com.clientm.module.impl;

import java.io.File;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import net.minecraft.client.gui.GuiGameOver;
import net.minecraft.client.gui.GuiIngameMenu;
import net.minecraft.client.gui.GuiRepair;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.inventory.GuiContainerCreative;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import com.clientm.ClientM;
import com.clientm.module.Module;
import com.clientm.module.ModuleManager;
import com.clientm.setting.ActionSetting;
import com.clientm.setting.BoolSetting;
import com.clientm.setting.ChoiceSetting;
import com.clientm.setting.InfoSetting;
import com.clientm.setting.IntSetting;
import com.clientm.setting.KeySetting;
import com.clientm.setting.NumberSetting;
import com.clientm.setting.Setting;

/**
 * MeClipse, ClientM's own recorder: its settings, hotkeys and on/off switch. The recording itself is
 * com.clientm.vulkan.MeClipse, reached by name because this code is compiled without Vulkan. The settings are shown in
 * two places, ClientM's menu and the video settings (com.clientm.vulkan.MeClipsePages), both built from {@link #TABS}
 * and {@link #tab}. It has no category: it is not a tile among the other mods but has its own place in the menu.
 */
public class MeClipseModule extends Module {

    /** The first one is MeClipse's own page; the others are listed under it. */
    public static final String[] TABS = { "MeClipse", "Output", "Video", "Color", "Audio", "Replay Buffer", "Hotkeys" };

    private static final int[][] SIZES = { { 0, 0 }, { 1280, 720 }, { 1440, 1080 }, { 1600, 900 }, { 1728, 1080 },
        { 1920, 1080 }, { 2560, 1440 }, { 3840, 2160 } };
    private static final String RECORDER = "com.clientm.vulkan.MeClipse";
    private static final Map<String, Method> METHODS = new HashMap<>();

    private static MeClipseModule instance;

    private final List<List<Setting>> tabs = new ArrayList<>();
    private final Map<Setting, String> tips = new IdentityHashMap<>();
    private final KeySetting recordKey, replayKey;
    private final NumberSetting canvasWidth, canvasHeight, outputWidth, outputHeight;
    private final ChoiceSetting canvas, output;

    /** The settings changed since the recorder last heard of them. */
    private boolean changed = true;
    /** The recorder was told to be on, so it still has to hear that it is off. */
    private boolean running;
    private boolean recordDown, replayDown, mouseWasUp;
    /** The key setting waiting for a key in the video settings. */
    private static KeySetting waitingForKey;

    public MeClipseModule() {
        super("meclipse", "MeClipse", null, false);
        instance = this;
        for (int i = 0; i < TABS.length; i++) tabs.add(new ArrayList<>());

        tab(0, new InfoSetting("status", "Status", MeClipseModule::status), "What MeClipse is doing right now.");
        tab(
            0,
            new ActionSetting("record", "Recording", "Start / stop", MeClipseModule::toggleRecording),
            "Starts or stops a recording, like the hotkey.");
        tab(
            0,
            new BoolSetting("dot", "Red dot while recording", true),
            "A small red dot in the corner of your screen. It is not in the video.");
        tab(
            0,
            new ActionSetting("folder", "Saved in Videos\\MeClipse", "Open folder", MeClipseModule::open),
            "Opens the folder with your recordings and replays.");

        tab(
            1,
            new ChoiceSetting("encoder", "Encoder", 0, "Automatic", "H.264", "H.265", "AV1"),
            "All of them run on the graphics card. H.264 is the fastest and opens everywhere. H.265 and AV1 make "
                + "smaller files, but need a newer card and some programs cannot open them.");
        tab(
            1,
            new InfoSetting("encoders", "Your graphics card has", MeClipseModule::encoders),
            "Automatic picks the first of these. An encoder your card does not have is not used.");
        tab(
            1,
            new ChoiceSetting("rate", "Rate control", 0, "CQP", "CBR", "VBR"),
            "CQP: same quality all the time, the file gets as big as it needs. CBR: same bitrate all the time. "
                + "VBR: the bitrate below on average, more in busy moments.");
        tab(
            1,
            new IntSetting("cq", "CQ level (CQP)", 20, 0, 51),
            "Lower is better quality and a bigger file. 16 to 23 is the useful range.");
        tab(
            1,
            new NumberSetting("bitrate", "Bitrate (CBR, VBR)", 200, 1, 800, "Mbps"),
            "Higher is better quality and a bigger file. High framerates need a lot: 200 or more at 600 FPS.");
        tab(
            1,
            new ChoiceSetting("profile", "Profile (H.264)", 0, "Baseline", "High"),
            "Baseline is the fastest. High makes smaller files but reaches fewer FPS.");
        tab(
            1,
            new ChoiceSetting("preset", "Encoder preset", 0, "Fastest", "Fast", "Medium", "Slow", "Slowest"),
            "Slower presets look a little better at the same size. At high framerates keep Fastest.");
        tab(
            1,
            new IntSetting("keyframes", "Keyframe every (seconds)", 1, 1, 10),
            "More often makes the video quicker to jump around in while editing.");
        tab(
            1,
            new BoolSetting("slowDisk", "Help a slow disk (CQP)", true),
            "When the disk cannot keep up with a recording, compress more until it can, instead of losing frames.");

        tab(
            2,
            new NumberSetting("fps", "Framerate", 600, 1, 1000, "FPS"),
            "Any number from 1 to 1000. The game has to reach it too.");
        canvas = tab(
            2,
            new ChoiceSetting("canvas", "Canvas resolution", 0, sizes("Game window")),
            "The shape the game is fitted into, as in OBS. What the game does not fill stays black.");
        canvasWidth = tab(
            2,
            new NumberSetting("canvasWidth", "Custom canvas width", 1920, 160, 4096, "px"),
            "Used when the canvas is Custom.");
        canvasHeight = tab(
            2,
            new NumberSetting("canvasHeight", "Custom canvas height", 1080, 64, 4096, "px"),
            "Used when the canvas is Custom.");
        output = tab(
            2,
            new ChoiceSetting("output", "Output resolution", 0, sizes("Canvas size")),
            "The size of the finished video. The canvas is scaled to it.");
        outputWidth = tab(
            2,
            new NumberSetting("outputWidth", "Custom output width", 1920, 160, 4096, "px"),
            "Used when the output is Custom.");
        outputHeight = tab(
            2,
            new NumberSetting("outputHeight", "Custom output height", 1080, 64, 4096, "px"),
            "Used when the output is Custom.");
        tab(
            2,
            new ChoiceSetting("filter", "Scaling filter", 1, "Bilinear", "Area", "Sharp pixels"),
            "How the picture is resized. Area is best for making it smaller. Without resizing they look the same.");

        tab(
            3,
            new ChoiceSetting("format", "Color format", 0, "NV12 (4:2:0)", "4:4:4"),
            "4:4:4 keeps every pixel's full color, but reaches fewer FPS, and some players and editors cannot open it.");
        tab(
            3,
            new ChoiceSetting("space", "Color space", 0, "Rec. 709", "Rec. 601"),
            "Rec. 709 is the right one for HD video.");
        tab(
            3,
            new ChoiceSetting("range", "Color range", 0, "Limited", "Full"),
            "Limited looks right everywhere. Full has slightly finer shades, but some players show it too dark.");

        tab(
            4,
            new BoolSetting("pcSound", "PC sound", true),
            "Everything you hear: the game, but also music and voice chats.");
        tab(4, new IntSetting("pcVolume", "PC sound volume (%)", 100, 0, 200), "Only in the video.");
        tab(
            4,
            new ChoiceSetting("microphone", "Microphone", 0, "Off", "Mixed in", "Own track"),
            "Mixed in: heard everywhere. Own track: can be changed separately while editing, but most players only "
                + "play the first track.");
        tab(4, new IntSetting("microphoneVolume", "Microphone volume (%)", 100, 0, 200), "Only in the video.");
        tab(
            4,
            new ChoiceSetting("soundRate", "Sound quality", 3, "96 kbps", "128 kbps", "160 kbps", "192 kbps"),
            "Sound is tiny next to the video: 192 kbps is 1.4 MB per minute.");

        tab(
            5,
            new BoolSetting("replay", "Replay buffer", false),
            "Always keeps the last moments in memory, so a key saves what just happened.");
        tab(
            5,
            new ChoiceSetting("replayLimit", "Limit by", 0, "Length", "Size"),
            "Length: a replay covers the seconds below, however big it gets. Size: it covers as much as fits in the "
                + "size below.");
        tab(
            5,
            new NumberSetting("replaySeconds", "Length", 30, 5, 600, "seconds"),
            "How far back a saved replay goes. Used when the limit is Length.");
        tab(
            5,
            new NumberSetting("replayMb", "Size", 2048, 64, 16384, "MB"),
            "How big a saved replay can get; 1024 MB is 1 GB. Used when the limit is Size.");
        tab(
            5,
            new InfoSetting("replayEstimate", "Estimate", MeClipseModule::replayEstimate),
            "The size of a replay of that length, or the length of one of that size. It gets exact once the replay "
                + "buffer has run for a few seconds. Busy fights need more than standing still.");
        tab(
            5,
            new ActionSetting("saveReplay", "Save the last moments", "Save replay", MeClipseModule::saveReplay),
            "Saves the replay buffer to a file, like the hotkey.");

        recordKey = tab(
            6,
            new KeySetting("recordKey", "Start / stop recording", "MeClipse: record", Keyboard.KEY_F9),
            "Works while playing and in inventories. Click, then press a key; Esc for none.");
        replayKey = tab(
            6,
            new KeySetting("replayKey", "Save replay", "MeClipse: save replay", Keyboard.KEY_F10),
            "Works while playing and in inventories. Click, then press a key; Esc for none.");
    }

    private <T extends Setting> T tab(int tab, T setting, String tip) {
        tabs.get(tab)
            .add(setting);
        tips.put(setting, tip);
        return add(setting);
    }

    private static String[] sizes(String first) {
        String[] labels = new String[SIZES.length + 1];
        for (int i = 1; i < SIZES.length; i++) labels[i] = SIZES[i][0] + "x" + SIZES[i][1];
        labels[0] = first;
        labels[SIZES.length] = "Custom";
        return labels;
    }

    /** The module, or null on versions without it. */
    public static MeClipseModule get() {
        return instance;
    }

    public List<Setting> tab(int tab) {
        return tabs.get(tab);
    }

    public String tip(Setting s) {
        return tips.get(s);
    }

    @Override
    public String description() {
        return enabled ? status() : "ClientM's own recorder. Switched off: nothing of it runs.";
    }

    @Override
    public void onEnable() {
        changed = true;
    }

    @Override
    public void onDisable() {
        changed = true;
    }

    @Override
    public void onSettingsChanged() {
        changed = true;
    }

    // ---------------------------------------------------------------- every tick

    /** Also runs outside a world and while switched off. */
    public static void tick() {
        MeClipseModule m = instance;
        if (m != null) m.update();
    }

    private void update() {
        // A click anywhere finishes a number that is being typed, in either menu.
        if (NumberSetting.typing == null) mouseWasUp = false;
        else if (!Mouse.isButtonDown(0)) mouseWasUp = true;
        else if (mouseWasUp) finishTyping();
        if (mc.currentScreen == null) {
            if (NumberSetting.typing != null) finishTyping();
            waitingForKey = null;
        }
        if (changed) {
            changed = false;
            send();
        }
        // The key's state is looked at as well: in inventories the game does not pass keys on to key bindings.
        boolean record = recordKey.key.isPressed(), down = isDown(recordKey);
        record |= down && !recordDown;
        recordDown = down;
        boolean replay = replayKey.key.isPressed();
        down = isDown(replayKey);
        replay |= down && !replayDown;
        replayDown = down;
        if (enabled && keysWork(mc.currentScreen)) {
            if (record) toggleRecording();
            if (replay) saveReplay();
        }
        if (enabled || running) {
            call("tick");
            boolean writing = Boolean.TRUE.equals(call("writing"));
            com.clientm.compat.BackgroundLog.background(writing);
            // A video may still be on its way to the disk after the switch is off.
            running = enabled || writing;
            for (Object text; (text = call("message")) != null;) ModuleManager.chat("MeClipse: " + text);
        }
    }

    /** Takes over the number that is being typed, if any. */
    public static void finishTyping() {
        NumberSetting.finishTyping();
        if (instance == null) return;
        instance.mouseWasUp = false;
        instance.changed = true;
        ClientM.modules.save();
    }

    /** Not in screens where one types, nor in the settings the keys are picked in. */
    private static boolean keysWork(GuiScreen s) {
        return s == null || s instanceof GuiIngameMenu
            || s instanceof GuiGameOver
            || s instanceof GuiContainer && !(s instanceof GuiContainerCreative) && !(s instanceof GuiRepair);
    }

    private static boolean isDown(KeySetting k) {
        int code = k.key.getKeyCode();
        if (code == 0) return false;
        return code < 0 ? Mouse.isButtonDown(code + 100) : Keyboard.isKeyDown(code);
    }

    private void send() {
        Map<String, Object> all = new HashMap<>();
        for (Setting s : settings) {
            if (s instanceof BoolSetting) all.put(s.id, ((BoolSetting) s).value);
            else if (s instanceof IntSetting) all.put(s.id, ((IntSetting) s).value);
        }
        size(all, "canvas", canvas, canvasWidth, canvasHeight);
        size(all, "output", output, outputWidth, outputHeight);
        all.put("enabled", enabled);
        all.put("folder", folder().getPath());
        try {
            Class.forName(RECORDER)
                .getMethod("configure", Map.class)
                .invoke(null, all);
        } catch (Throwable t) {
            ClientM.LOG.warn("MeClipse is not available: {}", t.toString());
        }
    }

    private static void size(Map<String, Object> all, String name, ChoiceSetting choice, IntSetting w, IntSetting h) {
        boolean custom = choice.value == SIZES.length;
        all.put(name + "Width", custom ? w.value : SIZES[choice.value][0]);
        all.put(name + "Height", custom ? h.value : SIZES[choice.value][1]);
    }

    // ---------------------------------------------------------------- the recorder

    public static void toggleRecording() {
        call("toggleRecording");
    }

    public static void saveReplay() {
        call("saveReplay");
    }

    private static Object call(String name) {
        try {
            Method m = METHODS.get(name);
            if (m == null) {
                m = Class.forName(RECORDER)
                    .getMethod(name);
                METHODS.put(name, m);
            }
            return m.invoke(null);
        } catch (Throwable t) {
            return null;
        }
    }

    public static String status() {
        Object s = call("status");
        return s == null ? "MeClipse needs ClientM's Vulkan renderer" : (String) s;
    }

    private static String replayEstimate() {
        Object s = call("replayEstimate");
        return s == null ? "-" : (String) s;
    }

    private static String encoders() {
        Object s = call("encoders");
        return s == null ? "Unknown" : (String) s;
    }

    private static File folder() {
        return new File(System.getProperty("user.home"), "Videos" + File.separator + "MeClipse");
    }

    private static void open() {
        File f = folder();
        f.mkdirs();
        try {
            java.awt.Desktop.getDesktop()
                .open(f);
        } catch (Throwable t) {
            ClientM.LOG.warn("Could not open {}: {}", f, t.toString());
        }
    }

    // ---------------------------------------------------------------- for the video settings

    /**
     * One tab's rows in plain Java types, for com.clientm.vulkan.MeClipsePages: kind, name, tip, getter, setter,
     * smallest, largest, labels, text, click.
     */
    public static List<Object[]> rows(int tab) {
        List<Object[]> rows = new ArrayList<>();
        MeClipseModule m = instance;
        if (m == null) return rows;
        if (tab == 0) rows.add(
            value(
                "bool",
                "MeClipse",
                "The main switch. Off means off: nothing of MeClipse runs.",
                () -> m.enabled ? 1 : 0,
                v -> m.setEnabled(v != 0),
                0,
                1,
                null));
        for (Setting s : m.tab(tab)) {
            String tip = m.tip(s);
            if (s instanceof BoolSetting) {
                BoolSetting b = (BoolSetting) s;
                rows.add(value("bool", s.name, tip, () -> b.value ? 1 : 0, v -> b.value = v != 0, 0, 1, null));
            } else if (s instanceof NumberSetting) {
                NumberSetting n = (NumberSetting) s;
                rows.add(text("text", s.name, tip, n::label, () -> {
                    finishTyping();
                    waitingForKey = null;
                    n.startTyping();
                }));
            } else if (s instanceof IntSetting) {
                IntSetting n = (IntSetting) s;
                String[] labels = s instanceof ChoiceSetting ? ((ChoiceSetting) s).labels : null;
                String kind = labels == null ? "slider" : "choice";
                rows.add(value(kind, s.name, tip, () -> n.value, n::set, n.min, n.max, labels));
            } else if (s instanceof KeySetting) {
                KeySetting k = (KeySetting) s;
                rows.add(
                    text(
                        "text",
                        s.name,
                        tip,
                        () -> waitingForKey == k ? "Press a key" : k.label(),
                        () -> waitingForKey = k));
            } else if (s instanceof ActionSetting) {
                ActionSetting a = (ActionSetting) s;
                rows.add(text("text", s.name, tip, () -> a.button, a.action));
            } else if (s instanceof InfoSetting) {
                rows.add(text("info", s.name, tip, ((InfoSetting) s).text, null));
            }
        }
        return rows;
    }

    private static Object[] value(String kind, String name, String tip, IntSupplier get, IntConsumer set, int min,
        int max, String[] labels) {
        IntConsumer change = v -> {
            set.accept(v);
            instance.changed = true;
            ClientM.modules.save();
        };
        return new Object[] { kind, name, tip, get, change, min, max, labels, null, null };
    }

    private static Object[] text(String kind, String name, String tip, Supplier<String> text, Runnable click) {
        return new Object[] { kind, name, tip, null, null, 0, 0, null, text, click };
    }

    /** A key pressed in the video settings; true when it was meant for a MeClipse setting. */
    public static boolean videoSettingsKey(char c, int key) {
        if (waitingForKey != null) {
            waitingForKey.bind(key == Keyboard.KEY_ESCAPE ? Keyboard.KEY_NONE : key);
            waitingForKey = null;
            return true;
        }
        return typingKey(c, key);
    }

    /** A key while a number is being typed; false when none is. */
    public static boolean typingKey(char c, int key) {
        if (NumberSetting.typing == null) return false;
        if (NumberSetting.key(c, key)) finishTyping();
        return true;
    }
}
