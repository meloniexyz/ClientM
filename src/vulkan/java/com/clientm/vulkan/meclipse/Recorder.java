package com.clientm.vulkan.meclipse;

import static org.lwjgl.system.MemoryStack.stackPush;
import static org.lwjgl.vulkan.VK13.*;

import java.io.File;
import java.io.IOException;
import java.nio.LongBuffer;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkPhysicalDevice;
import org.lwjgl.vulkan.VkSemaphoreCreateInfo;
import org.lwjgl.vulkan.VkSemaphoreTypeCreateInfo;

import me.eigenraven.lwjgl3ify.api.Lwjgl3Aware;

/**
 * One running MeClipse session: the game hands over its finished pictures, a thread of its own encodes them into the
 * {@link PacketRing}, and recordings and saved replays are written from there. The game thread never waits for any of
 * it: when every input picture is still in use, the frame is simply not recorded.
 */
@Lwjgl3Aware
public final class Recorder {

    private static final Logger LOG = LogManager.getLogger("ClientM/MeClipse");
    private static final int RECORDING = 0;
    /** Memory that stays free for the game and everything else. */
    private static final long KEEP_MEMORY = 1L << 30;
    /** Room for the disk to fall behind while only recording; used only as far as it does. */
    private static final long WRITE_BUFFER = 1536L << 20;
    private static final long KEEP_FREE = 1L << 30;

    @Lwjgl3Aware
    public static final class Settings {

        public final VideoEncoder.Config video = new VideoEncoder.Config();
        public final Sound.Settings sound = new Sound.Settings();
        /** A recording ends by itself after this many seconds or bytes; 0 for never. */
        public int stopSeconds;
        public long stopBytes;
        /**
         * Compress more while the disk cannot keep up, instead of losing pictures, and when a replay of the wanted
         * length does not fit into the memory. CQP only.
         */
        public boolean saveQuality = false;
        public int canvasWidth, canvasHeight, filter;
        public boolean replay;
        /** Encode on the processor instead of the graphics card. */
        public boolean cpu;
        public int replaySeconds = 30;
        public long replayBytes = 512L << 20;
        public File folder;
        public boolean dot = true;
    }

    @Lwjgl3Aware
    private static final class Shot {

        final int input;
        /** The picture fills the frames from first on: the ones before tag the game was too late for. */
        final long first, tag, value;
        /** The frame to encode next. */
        long next;

        Shot(int input, long first, long tag, long value) {
            this.input = input;
            this.first = next = first;
            this.tag = tag;
            this.value = value;
        }
    }

    public final Settings settings;
    private final VkPhysicalDevice gpu;
    private final VkDevice device;
    private final int gameFamily, encodeFamily, copyFamily, computeFamily;
    /** Held while using the encoder's queue, and by the game while it waits for the whole device. */
    private final Object deviceLock;
    private final Consumer<String> say;
    private final Thread thread;

    private PictureEncoder encoder;
    private FrameConverter converter;
    private RecordingDot dot;
    private ScreenMessage message;
    /** Commands for converting on a queue beside the game's, or null when the game's queue does it. */
    private Aside aside;
    private PacketRing ring;
    private Sound sound;
    private long nextLook;
    private volatile int savedQuarters;
    private long timeline;

    private final ConcurrentLinkedQueue<Integer> free = new ConcurrentLinkedQueue<>();
    private final LinkedBlockingQueue<Shot> shots = new LinkedBlockingQueue<>();
    /** Pictures the game has recorded commands for and the encoder has not finished. */
    private final AtomicInteger outstanding = new AtomicInteger();
    private volatile boolean ready, closing;
    private volatile boolean keyWanted, startWanted;
    private volatile FileWriter recording;
    /** The replays being saved, by the pin each holds; 0 is the recording's. */
    private final boolean[] saving = new boolean[PacketRing.PINS];
    private long measuredAt;
    private double measured;
    private long startedAt, lastTag = -1, lastTaken = -1, busyTag = -1, dueFirst;
    /** Writes the pictures that repeat the last one, or null when this video needs the encoder for it. */
    private SkipPicture skip;
    private volatile long taken, missedBusy, droppedFull, filled;

    /**
     * Frames the game was too late for, or that found the encoder busy, repeat a picture like in OBS: editors take a
     * video for one with a steady frame rate, and render one with gaps unevenly. Where the encoder has to do that, a
     * longer stop than this stays a gap.
     */
    private static final int MOST_FILLED_SECONDS_PART = 4;

    public Recorder(VkPhysicalDevice gpu, VkDevice device, int gameFamily, int encodeFamily, int copyFamily,
        int computeFamily, Object deviceLock, Settings settings, boolean record, Consumer<String> say) {
        this.gpu = gpu;
        this.device = device;
        this.gameFamily = gameFamily;
        this.encodeFamily = encodeFamily;
        this.copyFamily = copyFamily;
        this.computeFamily = computeFamily;
        this.deviceLock = deviceLock;
        this.settings = settings;
        this.say = say;
        startWanted = record;
        thread = new Thread(this::run, "ClientM MeClipse");
        thread.setDaemon(true);
        thread.setPriority(Thread.NORM_PRIORITY + 2);
        ALIVE.add(thread);
        thread.start();
    }

    // ---------------------------------------------------------------- game thread

    /** The input picture to record this frame into, or -1 when this frame is not recorded. */
    public int due(long now) {
        if (!ready || closing) return -1;
        pace(now);
        long tag = (now - startedAt) * settings.video.fps / 1_000_000_000L;
        if (tag <= lastTag) return -1;
        Integer input = free.poll();
        if (input == null) {
            // The next frame of the game may still make it in time.
            if (tag != busyTag) missedBusy++;
            busyTag = tag;
            return -1;
        }
        if (tag == busyTag) missedBusy--;
        outstanding.incrementAndGet();
        if (closing) {
            outstanding.decrementAndGet();
            return -1;
        }
        lastTag = tag;
        // The encoder only repeats pictures where nothing else can, and while it has time to.
        dueFirst = skip != null || free.size() < encoder.inputs() / 2
            || lastTaken < 0
            || tag - lastTaken > settings.video.fps / MOST_FILLED_SECONDS_PART ? tag : lastTaken + 1;
        lastTaken = tag;
        taken++;
        return input;
    }

    private long secondAt, frameAt, secondLongest;
    private int secondFrames;
    private boolean paceSaving;
    private volatile int usualFps, savingFps, savingLowest, savingSeconds;
    private volatile long savingLongest;

    /** Measures the game's FPS, to tell in the log what saving a clip cost. */
    private void pace(long now) {
        if (secondAt == 0) secondAt = frameAt = now;
        secondFrames++;
        secondLongest = Math.max(secondLongest, now - frameAt);
        frameAt = now;
        if (now - secondAt < 1_000_000_000L) return;
        int fps = (int) (secondFrames * 1_000_000_000L / (now - secondAt));
        boolean saving = isWriting();
        if (saving && !paceSaving) {
            savingFps = savingSeconds = 0;
            savingLowest = Integer.MAX_VALUE;
            savingLongest = 0;
        }
        paceSaving = saving;
        if (saving) {
            savingFps += fps;
            savingSeconds++;
            savingLowest = Math.min(savingLowest, fps);
            savingLongest = Math.max(savingLongest, secondLongest);
        } else usualFps = fps;
        secondAt = now;
        secondFrames = 0;
        secondLongest = 0;
    }

    /** The time of the frame {@link #due} just accepted. */
    public long tag() {
        return lastTag;
    }

    public void record(VkCommandBuffer cmd, long view, int width, int height, boolean topDown, int input) {
        converter.record(cmd, view, width, height, topDown, input, false);
    }

    /** Whether pictures can be converted beside the game's own drawing: then {@link #recordAside} does it. */
    public boolean hasAside() {
        return aside != null;
    }

    /**
     * Like {@link #record}, into commands for the queue beside the game's. The caller ends them, and submits them
     * after the game's own: waiting for {@link #handover}, signalling {@link #timeline}.
     */
    public VkCommandBuffer recordAside(long view, int width, int height, int input) {
        VkCommandBuffer cmd = aside.begin(input);
        converter.record(cmd, view, width, height, true, input, true);
        return cmd;
    }

    /** Signalled by the game's submit when the picture for this input is drawn. */
    public long handover(int input) {
        return aside.drawn[input];
    }

    /** The semaphore the game's submit has to signal when it recorded a picture. */
    public long timeline() {
        return timeline;
    }

    /** The commands that fill the picture are on their way to the graphics card. */
    public void submitted(int input, long tag, long value) {
        shots.add(new Shot(input, tag == lastTag ? dueFirst : tag, tag, value));
    }

    /** On the screen but not in the video while that is possible, else in the chat. */
    private void tell(String text) {
        if (ready && !closing) message.show(text);
        else say.accept(text);
    }

    /** Draws the red dot and messages on the window only, after the picture was taken. */
    public void drawDot(VkCommandBuffer cmd, long image, int layout, boolean bgr, int width, int height) {
        if (!ready || closing) return;
        if (settings.dot && recording != null) dot.draw(cmd, image, layout, bgr, width, height);
        message.draw(cmd, image, layout, bgr, width, height);
    }

    // ---------------------------------------------------------------- controls

    public boolean isRecording() {
        return startWanted || recording != null;
    }

    public void startRecording() {
        if (isRecording()) return;
        startWanted = true;
    }

    public void stopRecording() {
        startWanted = false;
        FileWriter w = recording;
        if (w != null) w.finish();
    }

    public void saveReplay() {
        if (!settings.replay || !ready) {
            tell("The replay buffer is not running");
            return;
        }
        int pin = 1;
        synchronized (saving) {
            while (pin < saving.length && saving[pin]) pin++;
            if (pin == saving.length) {
                tell("Still saving the last replays");
                return;
            }
            saving[pin] = true;
        }
        long end = ring.next();
        long from = end == 0 ? PacketRing.NONE
            : settings.replayBytes > 0 ? ring.pinLast(pin, settings.replayBytes)
                : ring.pinFrom(pin, ring.tag(end - 1) - (long) settings.replaySeconds * settings.video.fps);
        if (from == PacketRing.NONE) {
            done(pin);
            tell("Nothing in the replay buffer yet");
            return;
        }
        LOG.info(
            "Replay from picture {} of {}: buffer {} of {} MB, oldest kept {} s ago",
            from,
            end,
            ring.usedBytes() >> 20,
            ring.capacity() >> 20,
            (ring.tag(end - 1) - ring.oldest()) / settings.video.fps);
        FileWriter w = new FileWriter("Replay", pin, from);
        w.end = end;
        long seconds = (ring.tag(end - 1) - ring.tag(from)) / settings.video.fps;
        boolean full = settings.replayBytes == 0 && seconds < settings.replaySeconds
            && ring.usedBytes() > ring.capacity() * 3 / 4;
        tell(
            "Saving the last " + clock(seconds)
                + (full ? ": more did not fit in the free memory. Closing other programs helps" : "..."));
        WRITING.incrementAndGet();
        w.start();
    }

    private void done(int pin) {
        synchronized (saving) {
            saving[pin] = false;
        }
    }

    private boolean savingReplay() {
        synchronized (saving) {
            for (int i = 1; i < saving.length; i++) if (saving[i]) return true;
            return false;
        }
    }

    /** One line for the menu. */
    public String status() {
        if (!ready) return "Starting";
        FileWriter w = recording;
        String s = w != null ? "Recording " + clock(w.length() / settings.video.fps)
            : settings.replay ? "Replay buffer on (" + (ring.usedBytes() >> 20) + " MB)" : "Ready";
        long missed = missedBusy + droppedFull;
        return missed == 0 ? s : s + ", " + missed + " missed";
    }

    private static String clock(long seconds) {
        return String.format("%d:%02d", seconds / 60, seconds % 60);
    }

    /** True once the session has ended, by itself or not. */
    public boolean isClosed() {
        return closing;
    }

    /** Videos being written right now, also those of sessions that have ended. */
    private static final AtomicInteger WRITING = new AtomicInteger();

    public static boolean isWriting() {
        return WRITING.get() > 0;
    }

    /** When a picture was last written. A slow disk can be minutes behind, so only a stuck one is given up on. */
    private static volatile long lastWrite;

    private static void waitForFiles(java.util.function.BooleanSupplier unfinished) throws InterruptedException {
        waitForFiles(unfinished, null);
    }

    /** @param meanwhile run every 20 ms, or null */
    private static void waitForFiles(java.util.function.BooleanSupplier unfinished, Runnable meanwhile)
        throws InterruptedException {
        long start = System.nanoTime();
        while (unfinished.getAsBoolean() && System.nanoTime() - Math.max(start, lastWrite) < 60_000_000_000L) {
            if (meanwhile != null) meanwhile.run();
            Thread.sleep(20);
        }
    }

    private static final java.util.Set<Thread> ALIVE = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * Waits for sessions that are still finishing their files and freeing their memory.
     *
     * @param meanwhile run every 20 ms while waiting, or null
     */
    public static void waitForAll(Runnable meanwhile) {
        try {
            // The video is only playable once its end is written, so quitting the game has to wait for it.
            waitForFiles(() -> isWriting() || !ALIVE.isEmpty(), meanwhile);
        } catch (InterruptedException e) {
            Thread.currentThread()
                .interrupt();
        }
    }

    /** Ends the session; files are finished first. Returns at once. */
    public void close() {
        stopRecording();
        closing = true;
    }

    /** Ends the session and waits for it, before the Vulkan device goes away. */
    public void closeAndWait() {
        close();
        try {
            waitForFiles(thread::isAlive);
        } catch (InterruptedException e) {
            Thread.currentThread()
                .interrupt();
        }
    }

    // ---------------------------------------------------------------- encoder thread

    private void run() {
        LOG.info("Memory of the game kept in place: {}", GameMemory.hold());
        if (settings.cpu) Com.enter();
        try {
            open();
            loop();
        } catch (Throwable t) {
            LOG.error("MeClipse stopped", t);
            say.accept("Recording stopped: " + (t.getMessage() == null ? t.toString() : t.getMessage()));
        } finally {
            ready = false;
            closing = true;
            release();
            if (settings.cpu) Com.leave();
            GameMemory.release();
            ALIVE.remove(thread);
        }
    }

    private void open() throws InterruptedException {
        VideoEncoder.Config v = settings.video;
        encoder = settings.cpu ? new CpuEncoder(gpu, device, v)
            : new VideoEncoder(
                gpu,
                device,
                encodeFamily,
                computeFamily < 0 ? new int[] { gameFamily } : new int[] { gameFamily, computeFamily },
                v);
        if (computeFamily >= 0) aside = new Aside(device, computeFamily, encoder.inputs());
        converter = new FrameConverter(
            gpu,
            device,
            encoder,
            v,
            settings.canvasWidth,
            settings.canvasHeight,
            settings.filter);
        dot = new RecordingDot(gpu, device);
        message = new ScreenMessage(gpu, device);
        boolean bySize = settings.replayBytes > 0;
        // The session before this one may be about to give its memory back.
        for (int i = 0; i < 300 && ALIVE.size() > 1 && !isWriting() && !closing; i++) Thread.sleep(10);
        long inPc = usableMemory(null), onCard = copyFamily < 0 ? 0 : CardMemory.usable(gpu);
        long wish = !settings.replay ? WRITE_BUFFER : bySize ? settings.replayBytes * 3 / 2 : Long.MAX_VALUE;
        // A session that is still saving gives its memory back later, and the buffer on the card grows then.
        long others = onCard > 0 ? CardMemory.held() : 0, later = onCard + others;
        boolean card = later >= 256L << 20 && later >= Math.min(wish, inPc);
        long most = card ? Math.max(onCard, 128L << 20) : inPc;
        // With a set length the size is not known yet; the buffer only fills as far as that length needs.
        long bytes = !settings.replay ? WRITE_BUFFER : bySize ? Math.max(settings.replayBytes, 64L << 20) : most;
        // Room for what happens while a replay is being written.
        if (bySize) bytes = Math.max(bytes, Math.min(bytes + bytes / 2, most));
        int pictures = !settings.replay ? 32768 : bySize ? 1 << 20 : (settings.replaySeconds + 15) * v.fps;
        long limit = !bySize && settings.replay ? Math.max(later, CardMemory.size(gpu)) : bytes;
        // Without free memory Windows moves the game's own to the disk, and the game freezes for seconds at a time.
        if (bytes > most) {
            bytes = most;
            if (settings.replay && others == 0) say.accept(
                "Only " + (most >> 20)
                    + " MB of memory can be used for the replay buffer right now, so replays will be shorter."
                    + " Closing other programs helps");
        }
        boolean startCodes = v.codec != VideoEncoder.Codec.AV1;
        if (card) try {
            ring = new PacketRing(
                bytes,
                limit,
                pictures,
                startCodes,
                settings.cpu,
                new CardMemory(gpu, device, copyFamily, deviceLock, PacketRing.CHUNK),
                bySize);
        } catch (RuntimeException e) {
            LOG.warn("The buffer could not be kept on the graphics card", e);
            bytes = Math.min(bytes, inPc);
        }
        if (ring == null) ring = new PacketRing(bytes, bytes, pictures, startCodes, settings.cpu, null, false);
        LOG.info("Buffer: {} MB {}", ring.capacity() >> 20, ring.onCard() ? "on the graphics card" : "in memory");
        try (MemoryStack stack = stackPush()) {
            VkSemaphoreTypeCreateInfo type = VkSemaphoreTypeCreateInfo.calloc(stack)
                .sType$Default()
                .semaphoreType(VK_SEMAPHORE_TYPE_TIMELINE);
            LongBuffer p = stack.mallocLong(1);
            int r = vkCreateSemaphore(
                device,
                VkSemaphoreCreateInfo.calloc(stack)
                    .sType$Default()
                    .pNext(type.address()),
                null,
                p);
            if (r != VK_SUCCESS)
                throw new IllegalStateException("Could not create a semaphore (Vulkan error " + r + ")");
            timeline = p.get(0);
        }
        for (int i = 0; i < encoder.inputs(); i++) free.add(i);
        if (!settings.cpu && v.codec == VideoEncoder.Codec.H264) skip = SkipPicture.of(encoder.header());
        startedAt = System.nanoTime();
        if (settings.sound.any()) sound = new Sound(settings.sound, startedAt, say);
        ready = true;
        LOG.info(
            "Ready: {} {}x{} at {} FPS, {}{}, {}",
            settings.cpu ? "H.264 (CPU)" : v.codec.label,
            v.width,
            v.height,
            v.fps,
            v.rate,
            v.rate == VideoEncoder.Rate.CQP ? " " + v.qp : " " + v.bitrate / 1_000_000 + " Mbps",
            v.yuv444 ? "4:4:4" : v.codec != VideoEncoder.Codec.H264 ? "4:2:0" : v.high ? "High" : "Baseline");
    }

    /** The most memory a buffer may take right now, on this card (may be null) or in the PC. */
    public static long usableMemory(VkPhysicalDevice card) {
        long inPc = Math.max(256L << 20, freeMemory() - KEEP_MEMORY);
        return card == null ? inPc : Math.max(inPc, CardMemory.usable(card));
    }

    /** How big the buffer of the running session is, or 0 when it is not running. */
    public long bufferSize() {
        return ready ? ring.capacity() : 0;
    }

    /** Measured bytes per second, or 0 when there is not enough to tell. */
    public double bytesPerSecond() {
        long now = System.nanoTime();
        if (ready && now - measuredAt > 500_000_000L) {
            measuredAt = now;
            int fps = settings.video.fps;
            measured = ring.bytesPerFrame(3 * fps) * fps;
        }
        return measured;
    }

    private static long freeMemory() {
        try {
            return ((com.sun.management.OperatingSystemMXBean) java.lang.management.ManagementFactory
                .getOperatingSystemMXBean()).getFreePhysicalMemorySize();
        } catch (Throwable t) {
            return Long.MAX_VALUE;
        }
    }

    private void loop() throws InterruptedException {
        ArrayDeque<Shot> encoding = new ArrayDeque<>();
        Shot next = null;
        boolean broken = false;
        // The encoder's first pictures take long, and a few after them are missed: no file starts with those.
        long warm = -1;
        // The last stored picture.
        long storedTag = -1, storedNumber = 0, storedFrame = 0;
        while (true) {
            if (next == null) next = shots.poll();
            while (next != null && encoder.ready()) {
                long tag = next.next;
                if (warm < 0) warm = tag + settings.video.fps / 5;
                if (keyWanted || startWanted && recording == null && tag >= warm) {
                    keyWanted = false;
                    encoder.requestKey();
                }
                synchronized (deviceLock) {
                    encoder.encode(next.input, tag, timeline, next.value, tag > next.first);
                }
                encoding.add(next);
                if (tag < next.tag) {
                    filled++;
                    next.next++;
                } else next = shots.poll();
            }
            if (encoding.isEmpty()) {
                if (closing && outstanding.get() == 0) return;
                next = shots.poll(5, TimeUnit.MILLISECONDS);
                continue;
            }
            VideoEncoder.Packet p = encoder.collect(500_000L);
            if (p == null) continue;
            Shot done = encoding.remove();
            // After a lost picture nothing can be decoded until the next key frame.
            if (p.key) broken = false;
            if (!broken) {
                long oldest = !settings.replay ? p.tag
                    : settings.replayBytes > 0 ? Long.MIN_VALUE
                        : p.tag - (long) (settings.replaySeconds + 5) * settings.video.fps;
                boolean room = true;
                if (skip != null && storedTag >= 0 && p.tag - storedTag <= 10L * settings.video.fps)
                    for (long t = storedTag + 1; t < p.tag && room; t++) {
                        room = ring.put(skip.write(storedNumber, storedFrame + t - storedTag), false, t, oldest);
                        if (room) filled++;
                    }
                storedTag = p.tag;
                storedNumber = p.number;
                storedFrame = p.frame;
                if (!room || !ring.put(p.data, p.key, p.tag, oldest)) {
                    storedTag = -1;
                    broken = true;
                    keyWanted = true;
                } else if (p.key && p.tag >= warm && startWanted && recording == null) beginFile();
            }
            if (broken) droppedFull++;
            if (p.tag >= nextLook) {
                nextLook = p.tag + Math.max(1, settings.video.fps / 4);
                look();
            }
            // The same picture may fill frames before its own: it is free again after the last of them.
            if (p.tag == done.tag) {
                free.add(done.input);
                outstanding.decrementAndGet();
            }
        }
    }

    /** A CQ level is worth about 13 % of the size, so this many make it 4.5 times smaller. */
    public static final int MOST_FITTING = 12;

    private int looks;

    /** Four times a second. */
    private void look() {
        if (++looks % 40 == 0) GameMemory.refresh();
        long oldest = ring.oldest();
        if (sound != null && oldest >= 0) sound.forget(oldest * 1_000_000_000L / settings.video.fps);
        if (!settings.saveQuality || settings.video.rate != VideoEncoder.Rate.CQP) return;
        // From a quarter of the memory waiting for the disk on, up to 16 levels (an eighth of the size) at 70 %.
        int wish = (int) Math.max(0, Math.min(16, (ring.waiting(RECORDING) - 0.25) / 0.45 * 16));
        if (wish > 0) savedQuarters++;
        int now = settings.video.saving;
        settings.video.saving = now + Integer.signum(Math.max(wish, fit(now)) - now);
    }

    private int fitting;

    /** How many levels it takes for a replay of the wanted length to fit into the memory there is. */
    private int fit(int now) {
        if (!settings.replay || settings.replayBytes > 0 || ring.usedBytes() < ring.capacity() / 4) return fitting = 0;
        // One look in two: what was changed has to show in the last half a second first.
        if ((nextLook / Math.max(1, settings.video.fps / 4) & 1) == 0) return fitting;
        double room = 0.9 * ring.capacity() / ((settings.replaySeconds + 5.0) * settings.video.fps);
        double over = 5.5 * Math.log(ring.recent(Math.max(2, settings.video.fps / 4)) / room) / Math.log(2);
        if (over > 0.5) fitting = Math.min(MOST_FITTING, now + 1);
        else if (over < -1.5) fitting = Math.max(0, fitting - 1);
        return fitting;
    }

    private void beginFile() {
        long from = ring.next() - 1;
        ring.pin(RECORDING, from);
        FileWriter w = new FileWriter("MeClipse", RECORDING, from);
        recording = w;
        startWanted = false;
        WRITING.incrementAndGet();
        w.start();
    }

    private void release() {
        // The files are written from the ring, so they have to be finished first.
        FileWriter w = recording;
        if (w != null) w.finish();
        try {
            waitForFiles(() -> recording != null || savingReplay());
        } catch (InterruptedException ignored) {}
        boolean idle = recording == null && !savingReplay();
        // Pictures the game still records into (only after an error) must reach the graphics card before freeing.
        long wait = System.currentTimeMillis() + 2000;
        while (outstanding.get() > shots.size() && System.currentTimeMillis() < wait) {
            try {
                Thread.sleep(5);
            } catch (InterruptedException e) {
                break;
            }
        }
        synchronized (deviceLock) {
            if (outstanding.get() > 0) vkDeviceWaitIdle(device);
            if (converter != null) converter.destroy();
            if (aside != null) aside.destroy();
            if (dot != null) dot.destroy();
            if (message != null) message.destroy();
            if (encoder != null) encoder.destroy();
            if (timeline != 0) vkDestroySemaphore(device, timeline, null);
        }
        if (sound != null) sound.close();
        if (ring != null && idle) ring.free();
        LOG.info(
            "Closed: {} frames taken, {} repeated, {} missed (encoder busy), {} lost (buffer full)",
            taken,
            filled,
            missedBusy,
            droppedFull);
    }

    // ---------------------------------------------------------------- files

    @Lwjgl3Aware
    private final class FileWriter extends Thread {

        private final String prefix;
        private final int pin;
        private final long from;
        private volatile long end = PacketRing.NONE;
        private volatile Mp4Writer out;
        private long behind;
        private final long lostBefore = droppedFull;
        private final int savedBefore = savedQuarters;

        FileWriter(String prefix, int pin, long from) {
            super("ClientM MeClipse file");
            this.prefix = prefix;
            this.pin = pin;
            this.from = from;
        }

        void finish() {
            if (end == PacketRing.NONE) end = ring.next();
        }

        long length() {
            Mp4Writer w = out;
            return w == null ? 0 : w.length();
        }

        @Override
        public void run() {
            String problem = null;
            File file = null;
            try {
                file = name();
                try (Mp4Writer w = new Mp4Writer(
                    file,
                    settings.video,
                    encoder.header(),
                    sound == null ? new java.util.ArrayList<>() : sound.tracks(),
                    ring.tag(from))) {
                    out = w;
                    write(w);
                }
            } catch (Throwable t) {
                LOG.error("Writing a video failed", t);
                problem = t.getMessage() == null ? t.toString() : t.getMessage();
            } finally {
                WRITING.decrementAndGet();
                ring.pin(pin, PacketRing.NONE);
                if (pin == RECORDING) recording = null;
                else done(pin);
            }
            Mp4Writer w = out;
            if (problem != null) say.accept("Could not write the video: " + problem);
            else if (w.count() > 0) {
                long bytes = file.length();
                LOG.info(
                    "Saved {}: {} frames over {}, {} MB, at most {} frames behind",
                    file,
                    w.count(),
                    w.length(),
                    bytes >> 20,
                    behind);
                if (savingSeconds > 0) LOG.info(
                    "Game while saving: {} FPS (slowest second {}, longest frame {} ms), {} before",
                    savingFps / savingSeconds,
                    savingLowest,
                    savingLongest / 1_000_000,
                    usualFps);
                tell(
                    (pin != RECORDING ? "Clip saved (" : "Recording saved (") + clock(w.length() / settings.video.fps)
                        + ", "
                        + (bytes >> 20)
                        + " MB)"
                        + (pin == RECORDING && droppedFull > lostBefore
                            ? ". The disk was too slow for " + (droppedFull - lostBefore)
                                + " frames: raise the CQ level or lower the bitrate"
                            : pin == RECORDING && savedQuarters - savedBefore > 4
                                ? ". The disk was slow, so " + (savedQuarters - savedBefore) / 4
                                    + " seconds have lower quality"
                                : ""));
            }
        }

        private void write(Mp4Writer w) throws IOException, InterruptedException {
            int most = Math.max(1, settings.video.fps / 2);
            int[] sizes = new int[most];
            long[] times = new long[most];
            boolean[] keys = new boolean[most];
            try (PacketRing.Reader pictures = ring.new Reader()) {
                write(w, pictures, sizes, times, keys);
            }
        }

        private void write(Mp4Writer w, PacketRing.Reader pictures, int[] sizes, long[] times, boolean[] keys)
            throws IOException, InterruptedException {
            int most = sizes.length;
            for (long n = from; n < end;) {
                // Half a second at a time, and the picture after it, which tells how long the last one lasts.
                int count = 0;
                long bytes = 0;
                while (count < most && bytes < 16 << 20 && n + count < end) {
                    long at = n + count;
                    if (!ring.await(at, 200)) {
                        // Never wait for more while holding on to some: the buffer may be full of them.
                        if (count > 0) break;
                        continue;
                    }
                    sizes[count] = ring.size(at);
                    times[count] = ring.tag(at);
                    keys[count] = ring.key(at);
                    bytes += sizes[count++];
                    // The set length is reached: this picture is the last one.
                    if (pin == RECORDING && settings.stopSeconds > 0
                        && times[count - 1] - ring.tag(n) + w.length()
                            >= (long) settings.stopSeconds * settings.video.fps)
                        end = Math.min(end, n + count);
                }
                // So is this half second when the next one would not fit any more.
                if (pin == RECORDING && settings.stopBytes > 0
                    && w.bytes() + 2 * bytes + (1 << 20) > settings.stopBytes) end = Math.min(end, n + count);
                if (count == 0) return;
                long next = n + count < end && ring.await(n + count, 200) ? ring.tag(n + count) : times[count - 1] + 1;
                w.fragment(sizes, times, keys, count, next, n + count >= end);
                for (int i = 0; i < count; i++, n++) {
                    w.add(pictures.data(n), times[i], keys[i]);
                    ring.pin(pin, n + 1);
                    lastWrite = System.nanoTime();
                }
                w.endFragment();
                behind = Math.max(behind, ring.behind(pin));
                if (w.file.getParentFile()
                    .getUsableSpace() < KEEP_FREE) {
                    say.accept("The disk is nearly full: the recording was ended");
                    return;
                }
            }
        }

        private File name() throws IOException {
            File folder = settings.folder;
            if (!folder.isDirectory() && !folder.mkdirs()) {
                // A disk that was taken out, for example: the video must not be lost because of it.
                File usual = new File(System.getProperty("user.home"), "Videos" + File.separator + "MeClipse");
                if (!usual.isDirectory() && !usual.mkdirs())
                    throw new IOException("Cannot create the folder " + folder);
                say.accept("Cannot save into " + folder + ", so this video goes to " + usual);
                folder = usual;
            }
            String base = prefix + " " + new SimpleDateFormat("yyyy-MM-dd HH-mm-ss").format(new Date());
            File f = new File(folder, base + ".mp4");
            for (int i = 2; f.exists(); i++) f = new File(folder, base + " (" + i + ").mp4");
            return f;
        }
    }
}
