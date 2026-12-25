package com.clientm.vulkan;

import java.io.File;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;

import com.clientm.vulkan.meclipse.Recorder;
import com.clientm.vulkan.meclipse.VideoEncoder;

import me.eigenraven.lwjgl3ify.api.Lwjgl3Aware;

/**
 * MeClipse, ClientM's own recorder, as the main mod sees it (com.clientm.meclipse.MeClipseModule, which calls these by
 * name because it is compiled without Vulkan). All of it is called on the game thread.
 *
 * While MeClipse is switched off, or on with neither a recording nor the replay buffer running, there is no session:
 * no thread, no memory, and one null check per frame.
 */
@Lwjgl3Aware
public final class MeClipse {

    /** The running session, or null. Read once per frame by VulkanDevice.endFrame. */
    static volatile Recorder session;

    /** What the menus say, and the same plus the window's size where the video depends on it. */
    private static Map<String, Object> settled = new HashMap<>(), wanted = settled;
    private static Map<String, Object> running;
    private static final ConcurrentLinkedQueue<String> messages = new ConcurrentLinkedQueue<>();

    private static final boolean WINDOWS = System.getProperty("os.name", "")
        .startsWith("Windows");
    /** The encoder choice after the graphics card's own ones. */
    private static final int CPU = VideoEncoder.Codec.values().length + 1;

    private MeClipse() {}

    /** Why recording is not possible here, or null when it is. */
    public static String problem() {
        VulkanDevice d = VulkanGate.device();
        if (!VulkanGate.isEngaged() || d == null) return "MeClipse needs ClientM's Vulkan renderer";
        if (d.encoder() == null && !WINDOWS) return "This graphics card or its driver cannot record from Vulkan";
        return null;
    }

    /** The settings as they are now. Takes effect at once, or after the running recording. */
    public static void configure(Map<String, Object> settings) {
        settled = new HashMap<>(settings);
        wanted = settled;
    }

    /** Called every tick: starts, restarts or ends the session as the settings ask. */
    public static void tick() {
        Recorder s = session;
        boolean on = flag("enabled") && problem() == null;
        if (on && (number("canvasWidth") == 0 || number("canvasHeight") == 0)) {
            int[] window = VulkanGate.device()
                .windowPixels();
            // A minimized window has no size: keep the last one.
            if (window[0] >= 160 && window[1] >= 64) {
                wanted = new HashMap<>(settled);
                wanted.put("window", keepsSize(window) ? running.get("window") : window[0] + "x" + window[1]);
            }
        }
        if (s != null && s.isClosed()) {
            // It ended by itself (an error): stay off until the settings change or a key is pressed.
            session = null;
            return;
        }
        if (s != null && !on) {
            stop();
        } else if (s != null && !s.isRecording() && (!flag("replay") || !wanted.equals(running))) {
            stop();
        } else if (s == null && on && flag("replay") && !wanted.equals(running)) {
            start(false);
        }
    }

    /** Since when the window is smaller than the video, or 0. */
    private static long smallerSince;

    /**
     * Whether the video keeps its size although the window is smaller now. Leaving fullscreen for a moment must not
     * cost the replay buffer, which a new session starts without; the smaller picture is scaled up meanwhile.
     */
    private static boolean keepsSize(int[] window) {
        Object size = session == null || running == null ? null : running.get("window");
        if (size == null) return false;
        String[] video = ((String) size).split("x");
        int w = Integer.parseInt(video[0]), h = Integer.parseInt(video[1]);
        if (window[0] > w || window[1] > h || window[0] == w && window[1] == h) {
            smallerSince = 0;
            return false;
        }
        long now = System.nanoTime();
        if (smallerSince == 0) smallerSince = now;
        if (now - smallerSince < 300_000_000_000L || Recorder.isWriting()) return true;
        smallerSince = 0;
        return false;
    }

    private static void start(boolean record) {
        VulkanDevice d = VulkanGate.device();
        int[] window = d.windowPixels();
        Recorder.Settings s = new Recorder.Settings();
        s.canvasWidth = number("canvasWidth");
        s.canvasHeight = number("canvasHeight");
        int cw = s.canvasWidth > 0 ? s.canvasWidth : window[0], ch = s.canvasHeight > 0 ? s.canvasHeight : window[1];
        int w = number("outputWidth"), h = number("outputHeight");
        // Video needs even sizes.
        s.video.width = Math.max(160, w > 0 ? w : cw) & ~1;
        s.video.height = Math.max(64, h > 0 ? h : ch) & ~1;
        s.video.fps = Math.max(1, number("fps"));
        s.cpu = WINDOWS && (d.encoder() == null || number("encoder") == CPU);
        if (!s.cpu) s.video.codec = codec(number("encoder"), d.encoder());
        s.video.rate = VideoEncoder.Rate.values()[number("rate")];
        s.video.qp = number("cq");
        s.video.bitrate = number("bitrate") * 1_000_000L;
        s.video.high = number("profile") == 1;
        s.video.qualityLevel = number("preset");
        s.video.keyframeEvery = Math.max(1, number("keyframes")) * s.video.fps;
        s.video.yuv444 = number("format") == 1;
        s.video.bt601 = number("space") == 1;
        s.video.srgb = number("space") == 2;
        s.video.fullRange = number("range") == 1;
        s.video.gamma = number("gamma");
        s.video.contrast = number("contrast");
        s.video.brightness = number("brightness");
        s.video.saturation = number("saturation");
        s.video.hue = number("hue");
        s.filter = number("filter");
        s.replay = flag("replay");
        s.replaySeconds = number("replaySeconds");
        // 0: by length
        s.replayBytes = number("replayLimit") == 1 ? (long) number("replayMb") << 20 : 0;
        s.dot = flag("dot");
        s.saveQuality = flag("slowDisk");
        s.sound.pc = number("pcSound") > 0;
        s.sound.gameOnly = number("pcSound") == 2;
        s.stopSeconds = number("stopAfter") == 1 ? number("stopSeconds") : 0;
        s.stopBytes = number("stopAfter") == 2 ? (long) number("stopMb") << 20 : 0;
        s.sound.pcVolume = number("pcVolume");
        s.sound.microphone = number("microphone");
        s.sound.microphoneVolume = number("microphoneVolume");
        s.sound.kbps = new int[] { 96, 128, 160, 192 }[number("soundRate")];
        s.folder = new File((String) wanted.get("folder"));
        running = wanted;
        session = new Recorder(
            d.physicalDevice(),
            d.vk(),
            d.queueFamily(),
            d.encoder() == null ? d.queueFamily() : d.encoder().family,
            s.cpu ? -1 : d.encoder().copyFamily,
            s.cpu ? -1 : d.encoder().computeFamily,
            VulkanDevice.DEVICE_LOCK,
            s,
            record,
            messages::add);
    }

    /** The chosen format, or the best one this card has when it was left to us or the card does not have it. */
    private static VideoEncoder.Codec codec(int choice, VideoEncoder.Support can) {
        VideoEncoder.Codec best = can.codecs.iterator()
            .next();
        if (choice == 0 || choice == CPU) return best;
        VideoEncoder.Codec wish = VideoEncoder.Codec.values()[choice - 1];
        if (can.codecs.contains(wish)) return wish;
        messages.add("This graphics card cannot encode " + wish.label + ", so " + best.label + " is used");
        return best;
    }

    /** For the menus: what this card can encode. */
    public static String encoders() {
        String problem = problem();
        if (problem != null) return problem;
        if (VulkanGate.device()
            .encoder() == null) return "None (the CPU is used)";
        StringBuilder all = new StringBuilder();
        for (VideoEncoder.Codec c : VulkanGate.device()
            .encoder().codecs)
            all.append(all.length() == 0 ? "" : ", ")
                .append(c.label);
        return all.toString();
    }

    private static String measuredFor;
    private static double measuredRate;

    /** For the menus: how big a recording of the set length gets, or how long one of the set size. */
    public static String stopEstimate() {
        if (problem() != null) return "-";
        double rate = rate();
        String about = measuredRate == rate ? "About " : "Roughly ";
        switch (number("stopAfter")) {
            case 1:
                return about + size(rate * number("stopSeconds"));
            case 2:
                return about + length(((long) number("stopMb") << 20) / rate);
            default:
                return about + size(rate * 60) + " per minute";
        }
    }

    /** Bytes per second: measured while something ran with these settings, else guessed. */
    private static double rate() {
        // Everything that changes the bitrate; a measurement only counts for the same settings.
        StringBuilder key = new StringBuilder();
        for (String name : new String[] { "encoder", "rate", "cq", "bitrate", "profile", "preset", "keyframes", "fps",
            "canvasWidth", "canvasHeight", "outputWidth", "outputHeight", "format" })
            key.append(number(name))
                .append(' ');
        String now = key.toString();
        Recorder s = session;
        double live = s == null || !wanted.equals(running) ? 0 : s.bytesPerSecond();
        if (!now.equals(measuredFor)) {
            measuredFor = now;
            measuredRate = 0;
        }
        // The busiest moment so far: standing still or a menu needs next to nothing and says little about a fight.
        measuredRate = Math.max(measuredRate, live);
        double guess = guessRate();
        return measuredRate > guess / 4 ? measuredRate : guess;
    }

    private static long usableMemory() {
        VulkanDevice d = VulkanGate.device();
        boolean card = d.encoder() != null && number("encoder") != CPU && d.encoder().copyFamily >= 0;
        return Recorder.usableMemory(card ? d.physicalDevice() : null);
    }

    /** For the menus: how big a replay of the set length gets, or how long one of the set size. */
    public static String replayEstimate() {
        if (problem() != null) return "-";
        double rate = rate();
        boolean measured = rate == measuredRate;
        Recorder s = session;
        long most = s != null && s.bufferSize() > 0 && flag("replay") ? s.bufferSize() : usableMemory();
        String about = measured ? "About " : "Roughly ";
        if (number("replayLimit") == 1) {
            long bytes = Math.min((long) number("replayMb") << 20, most);
            return about + length(bytes / rate) + (bytes == most ? " (all free memory)" : "");
        }
        double bytes = rate * number("replaySeconds");
        if (bytes <= most) return about + size(bytes);
        // With CQP the quality is lowered until it fits, but not endlessly.
        boolean lower = number("rate") == 0 && flag("slowDisk");
        double least = lower ? rate / Math.pow(2, Recorder.MOST_FITTING / 5.5) : rate;
        return least * number("replaySeconds") <= most ? about + size(most) + " (quality lowered to fit memory)"
            : "Only " + length(most / least) + " fits in memory";
    }

    /** Bytes per second of a fight in 1.7.10, before anything was measured: 120 MB/s at 1080p, 600 FPS and CQ 20. */
    private static double guessRate() {
        if (number("rate") != 0) return number("bitrate") * 125_000.0;
        int[] window = VulkanGate.device()
            .windowPixels();
        int w = number("outputWidth"), h = number("outputHeight");
        if (w == 0 || h == 0) {
            w = number("canvasWidth");
            h = number("canvasHeight");
        }
        double pixels = w == 0 || h == 0 ? (double) window[0] * window[1] : (double) w * h;
        double rate = 120e6 * pixels
            / (1920 * 1080)
            * Math.pow(number("fps") / 600.0, 0.7)
            * Math.pow(2, (20 - number("cq")) / 5.5);
        return Math.max(1e5, rate);
    }

    private static String length(double seconds) {
        long s = Math.max(1, Math.round(seconds));
        return s < 120 ? s + " seconds" : String.format("%d:%02d minutes", s / 60, s % 60);
    }

    private static String size(double bytes) {
        double mb = bytes / (1 << 20);
        return mb < 1000 ? Math.max(1, Math.round(mb)) + " MB"
            : String.format(java.util.Locale.ROOT, "%.1f GB", mb / 1024);
    }

    private static void stop() {
        Recorder s = session;
        session = null;
        running = null;
        if (s != null) s.close();
    }

    /**
     * Before the Vulkan device goes away.
     *
     * @param meanwhile keeps the window answering Windows while videos are still being written, which can take a
     *                  minute; without it Windows takes the game for frozen and ends it, and the videos are cut off
     */
    static void shutdown(Runnable meanwhile) {
        Recorder s = session;
        session = null;
        if (s != null) s.close();
        Recorder.waitForAll(meanwhile);
    }

    public static void toggleRecording() {
        if (!usable()) return;
        Recorder s = session;
        if (s != null && s.isRecording()) {
            s.stopRecording();
        } else {
            if (s == null) start(true);
            else s.startRecording();
            if (!flag("dot")) messages.add("Recording started");
        }
    }

    public static void saveReplay() {
        if (!usable()) return;
        Recorder s = session;
        if (s == null || !flag("replay")) messages.add("The replay buffer is off (MeClipse > Replay Buffer)");
        else s.saveReplay();
    }

    private static boolean usable() {
        String problem = flag("enabled") ? problem() : "MeClipse is switched off";
        if (problem != null) messages.add(problem);
        return problem == null;
    }

    /** One line for the menus. */
    public static String status() {
        if (!flag("enabled")) return "Off";
        String problem = problem();
        if (problem != null) return problem;
        Recorder s = session;
        return s == null ? "Ready" : s.status();
    }

    /** The next thing to tell the player, or null. */
    public static String message() {
        return messages.poll();
    }

    /** Whether a video is being written to the disk right now. */
    public static boolean writing() {
        return Recorder.isWriting();
    }

    private static boolean flag(String name) {
        return Boolean.TRUE.equals(wanted.get(name));
    }

    private static int number(String name) {
        Object v = wanted.get(name);
        return v instanceof Integer ? (Integer) v : 0;
    }
}
