package com.clientm.vulkan.meclipse;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import me.eigenraven.lwjgl3ify.api.Lwjgl3Aware;

/** The sound of a session: a thread that listens, mixes and encodes. Without a working device the video has none. */
@Lwjgl3Aware
public final class Sound {

    private static final Logger LOG = LogManager.getLogger("ClientM/MeClipse");

    @Lwjgl3Aware
    public static final class Settings {

        /** What the PC plays, and whether only the game's part of it. */
        public boolean pc = true, gameOnly;
        /** 0: none, 1: in the same track, 2: in a track of its own. */
        public int microphone;
        public int pcVolume = 100, microphoneVolume = 100, kbps = 192;

        boolean any() {
            return pc || microphone > 0;
        }
    }

    private final Settings settings;
    private final long start;
    private final Consumer<String> say;
    private final Thread thread;
    private volatile List<SoundTrack> tracks;
    private volatile boolean closing;

    /** @param start the time of the video's frame 0 */
    Sound(Settings settings, long start, Consumer<String> say) {
        this.settings = settings;
        this.start = start;
        this.say = say;
        thread = new Thread(this::run, "ClientM MeClipse sound");
        thread.setDaemon(true);
        thread.setPriority(Thread.NORM_PRIORITY + 1);
        thread.start();
    }

    /** The tracks, waiting for them to be ready; empty when there is no sound. */
    List<SoundTrack> tracks() throws InterruptedException {
        for (int i = 0; i < 300 && tracks == null; i++) Thread.sleep(10);
        return tracks == null ? new ArrayList<>() : tracks;
    }

    static long sample(long nanos) {
        return Math.floorDiv(nanos * 3, 62500L);
    }

    /** Sound from before this moment (in nanoseconds since the start) is not needed any more. */
    void forget(long nanos) {
        List<SoundTrack> all = tracks;
        if (all != null) for (SoundTrack t : all) t.forget(sample(nanos) / AacEncoder.PACKET - 150);
    }

    private void run() {
        if (org.lwjgl.system.Platform.get() != org.lwjgl.system.Platform.WINDOWS) {
            // Listening and encoding both use Windows' own interfaces.
            tracks = new ArrayList<>();
            if (settings.any()) say.accept("Recording without sound: sound needs Windows for now");
            return;
        }
        Com.enter();
        List<SoundTrack> all = new ArrayList<>();
        List<SoundSource> sources = new ArrayList<>();
        List<SoundTrack.Input> inputs = new ArrayList<>();
        try {
            SoundTrack main = new SoundTrack(settings.kbps);
            all.add(main);
            if (settings.pc) {
                sources.add(new SoundSource(settings.gameOnly ? SoundSource.Kind.GAME : SoundSource.Kind.PC));
                inputs.add(main.new Input(start, settings.pcVolume / 100f));
            }
            if (settings.microphone > 0) {
                SoundTrack t = main;
                if (settings.pc && settings.microphone == 2) all.add(t = new SoundTrack(settings.kbps));
                sources.add(new SoundSource(SoundSource.Kind.MICROPHONE));
                inputs.add(t.new Input(start, settings.microphoneVolume / 100f));
            }
            tracks = all;
            boolean[] told = new boolean[sources.size()];
            long begin = System.nanoTime();
            while (!closing) {
                for (int i = 0; i < sources.size(); i++) {
                    String problem = "there is none";
                    try {
                        sources.get(i)
                            .read(inputs.get(i));
                    } catch (RuntimeException | LinkageError e) {
                        problem = e.getMessage();
                        // Older versions of Windows cannot tell programs apart. Never because of a passing problem:
                        // who chose the game only does not want voice chats in the video.
                        if (settings.pc && settings.gameOnly && i == 0 && ProcessSound.unsupported()) {
                            settings.gameOnly = false;
                            LOG.warn("No game-only sound: {}", problem);
                            say.accept("This Windows cannot record the game's sound alone: everything is recorded");
                            sources.get(0)
                                .destroy();
                            sources.set(0, new SoundSource(SoundSource.Kind.PC));
                        }
                    }
                    if (told[i] || sources.get(i)
                        .found() || System.nanoTime() - begin < 1_000_000_000L) continue;
                    told[i] = true;
                    String name = settings.pc && i == 0 ? "sound device" : "microphone";
                    LOG.warn("No {}: {}", name, problem);
                    say.accept("No " + name + " to record: " + problem);
                }
                long now = sample(System.nanoTime() - start);
                for (SoundTrack t : all) t.encode(now);
                Thread.sleep(10);
            }
        } catch (InterruptedException ignored) {} catch (Throwable t) {
            LOG.error("Recording without sound", t);
            say.accept("Recording without sound: " + t.getMessage());
            tracks = new ArrayList<>();
        } finally {
            for (SoundSource s : sources) s.destroy();
            for (SoundTrack t : all) t.destroy();
            Com.leave();
        }
    }

    void close() {
        closing = true;
        try {
            thread.join(3000);
        } catch (InterruptedException e) {
            Thread.currentThread()
                .interrupt();
        }
    }
}
