package com.kangetsulyrics.render;

import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import com.kangetsulyrics.KangetsuLyrics;
import com.kangetsulyrics.LyricsSettings;
import com.kangetsulyrics.lyrics.Backdrop;
import com.kangetsulyrics.lyrics.LyricsService;

/**
 * Keeps the sky animation on the graphics card.
 *
 * <p>
 * The picture itself is worked out on a background thread ({@link Backdrop}) so the frame rate never waits for it;
 * this class only hands the newest finished frame to OpenGL, about 30 times a second. It also decides what the
 * picture is made from: the song's cover, or, with "Sky colours: Custom", the player's three colours, which stay put
 * when the song changes.
 */
public final class BackdropTexture {

    public static final BackdropTexture INSTANCE = new BackdropTexture();

    private static final long FRAME_MS = 33;

    private final Backdrop backdrop = new Backdrop();

    private int texId = -1;
    private int texW, texH;

    /** The last cover seen, kept so switching from Custom back to Cover art does not wait for the next song. */
    private BufferedImage lastCover;
    private String lastCoverKey = "";

    /** Filled by the worker, read by the render thread. */
    private volatile int[] ready;
    private volatile int readyW, readyH;
    private volatile boolean fresh;
    private volatile boolean working;
    private volatile boolean building;
    private long lastFrame;

    private BackdropTexture() {}

    public boolean hasBackdrop() {
        return texId >= 0 && backdrop.has();
    }

    public int backdropTexture() {
        return texId;
    }

    /** Resolution of the frame, from the quality setting. It is all blur, so small is fine. */
    private static int[] size(LyricsSettings s) {
        switch (s.skyQuality.get()) {
            case 0:
                return new int[] { 128, 72 };
            case 2:
                return new int[] { 384, 216 };
            default:
                return new int[] { 256, 144 };
        }
    }

    /** Called every frame on the render thread, before anything is drawn. */
    public void tick(LyricsSettings s) {
        boolean custom = s.skyColors.get() == 1;

        BufferedImage art = LyricsService.INSTANCE.takePendingArt();
        if (art != null) {
            lastCover = art;
            lastCoverKey = "cover|" + LyricsService.INSTANCE.pendingArtKey();
        }
        if (LyricsService.INSTANCE.takeNoArt()) {
            lastCover = null;
            lastCoverKey = "";
            if (!custom) backdrop.clear();
        }

        if (!building) {
            if (custom) {
                final int[] rgb = { s.skyColor1.argb() & 0xFFFFFF, s.skyColor2.argb() & 0xFFFFFF,
                    s.skyColor3.argb() & 0xFFFFFF };
                final String key = String.format("custom|%06X|%06X|%06X", rgb[0], rgb[1], rgb[2]);
                if (!key.equals(backdrop.key())) build(() -> backdrop.setColors(rgb, key));
            } else if (lastCover != null) {
                if (!lastCoverKey.equals(backdrop.key())) {
                    final BufferedImage img = lastCover;
                    final String key = lastCoverKey;
                    build(() -> backdrop.setCover(img, key));
                }
            } else if (backdrop.key()
                .startsWith("custom|")) {
                    // back to Cover art with no cover yet: show nothing rather than the old custom colours
                    backdrop.clear();
                }
        }

        if (!backdrop.has()) return;
        long now = System.currentTimeMillis();
        if (!working && now - lastFrame >= FRAME_MS) {
            lastFrame = now;
            startWorker(s);
        }
        if (fresh) {
            fresh = false;
            uploadBackdrop();
        }
    }

    private void build(final Runnable job) {
        building = true;
        Thread t = new Thread(() -> {
            try {
                job.run();
            } catch (Throwable e) {
                KangetsuLyrics.LOG.debug("Sky picture failed", e);
            } finally {
                building = false;
            }
        }, "Kangetsu sky picture");
        t.setDaemon(true);
        t.start();
    }

    private void startWorker(LyricsSettings s) {
        final int[] wh = size(s);
        final float brightness = dayBrightness(s);
        final Backdrop.Grade grade = new Backdrop.Grade();
        grade.speed = s.skySpeed.f() / 100f;
        grade.hue = s.skyHue.f();
        grade.vibrance = s.skyVibrance.f() / 100f;
        grade.contrast = s.skyContrast.f() / 100f;
        grade.brightness = s.skyBrightness.f() / 100f;
        grade.blacks = s.skyBlacks.f() / 100f;
        working = true;
        Thread worker = new Thread(() -> {
            try {
                int[] out = new int[wh[0] * wh[1]];
                if (backdrop.frame(wh[0], wh[1], out, brightness, grade)) {
                    ready = out;
                    readyW = wh[0];
                    readyH = wh[1];
                    fresh = true;
                }
            } catch (Throwable t) {
                KangetsuLyrics.LOG.debug("Sky frame failed", t);
            } finally {
                working = false;
            }
        }, "Kangetsu sky frame");
        worker.setDaemon(true);
        worker.start();
    }

    /** The sky dims with the time of day, so night does not look like noon. */
    private static float dayBrightness(LyricsSettings s) {
        if (!s.skyDims.on()) return 1f;
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
        if (mc.theWorld == null) return 1f;
        float celestial = mc.theWorld.getCelestialAngle(1f);
        // 0 is noon, 0.5 is midnight
        float day = (float) ((Math.cos(celestial * Math.PI * 2) + 1) / 2);
        // the app's backdrop is already dark, so night only takes the edge off it
        return 0.68f + 0.32f * day;
    }

    private void uploadBackdrop() {
        int[] px = ready;
        int w = readyW, h = readyH;
        if (px == null || w <= 0 || h <= 0) return;
        ByteBuffer buf = BufferUtils.createByteBuffer(w * h * 4);
        for (int i = 0; i < w * h; i++) {
            int p = px[i];
            buf.put((byte) (p >> 16 & 0xFF));
            buf.put((byte) (p >> 8 & 0xFF));
            buf.put((byte) (p & 0xFF));
            buf.put((byte) 0xFF);
        }
        buf.flip();
        if (texId < 0) {
            texId = GL11.glGenTextures();
            texW = 0;
        }
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texId);
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 1);
        if (texW != w || texH != h) {
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, w, h, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buf);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_CLAMP);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_CLAMP);
            texW = w;
            texH = h;
        } else {
            GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, w, h, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buf);
        }
    }
}
