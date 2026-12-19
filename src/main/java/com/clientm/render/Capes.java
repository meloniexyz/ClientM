package com.clientm.render;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.math.BigInteger;
import java.security.SecureRandom;
import java.util.HashMap;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.regex.Pattern;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.ResourceLocation;

import com.clientm.ClientM;
import com.clientm.module.ModuleManager;
import com.kangetsulyrics.KangetsuLyrics;
import com.kangetsulyrics.lyrics.Http;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.minecraft.MinecraftSessionService;

/**
 * OptiFine capes without OptiFine: plain pictures at a public address, by player name. Each name is asked for once (a
 * player without a cape is remembered too), in the background; the texture is made on a client tick, never in the
 * middle of drawing.
 */
public final class Capes {

    private static final String ADDRESS = "https://optifine.net/capes/";
    private static final Pattern PLAYER_NAME = Pattern.compile("[A-Za-z0-9_]{1,16}");
    private static final int MAX_NAMES = 2000;
    private static final int MAX_SIDE = 2048;
    private static final long RETRY_NANOS = TimeUnit.MINUTES.toNanos(5);

    private static final class Entry {

        final String name;
        BufferedImage image;
        ResourceLocation texture;
        /** The download failed (no connection, a server error) and is tried again at retryAt. */
        volatile boolean failed;
        long retryAt;
        /** OptiFine has answered that this player has none. */
        volatile boolean none;

        Entry(String name) {
            this.name = name;
        }
    }

    /** Only touched on the client thread. */
    private static final Map<String, Entry> CAPES = new HashMap<>();
    private static final Queue<Entry> DOWNLOADED = new ConcurrentLinkedQueue<>();
    private static final Queue<String> MESSAGES = new ConcurrentLinkedQueue<>();
    private static final ThreadPoolExecutor DOWNLOADS = new ThreadPoolExecutor(
        2,
        2,
        30,
        TimeUnit.SECONDS,
        new LinkedBlockingQueue<>(),
        r -> {
            Thread t = new Thread(r, "ClientM capes");
            t.setDaemon(true);
            return t;
        });
    private static boolean reload;

    static {
        DOWNLOADS.allowCoreThreadTimeOut(true);
    }

    private Capes() {}

    /** The player's OptiFine cape, or null when there is none (or none yet). Client thread. */
    public static ResourceLocation optifine(String name) {
        Entry e = CAPES.get(name);
        if (e == null) {
            if (name == null) return null;
            e = new Entry(name);
            CAPES.put(name, e);
            // Server-made characters often have names no account can have: nothing to ask for.
            if (PLAYER_NAME.matcher(name)
                .matches()) download(e);
        } else if (e.failed && System.nanoTime() - e.retryAt > 0) {
            e.failed = false;
            download(e);
        }
        return e.texture;
    }

    /** Asks again for one player's cape, which may have been changed. Client thread, not while drawing. */
    public static void refresh(String name) {
        Entry e = CAPES.remove(name);
        if (e != null && e.texture != null) Minecraft.getMinecraft()
            .getTextureManager()
            .deleteTexture(e.texture);
        optifine(name);
    }

    /** Whether this player's OptiFine cape is already here; asks for nothing. */
    public static boolean has(String name) {
        Entry e = CAPES.get(name);
        return e != null && e.texture != null;
    }

    /** What to tell a player looking at their own OptiFine cape. */
    public static String describe(String name) {
        Entry e = CAPES.get(name);
        if (e != null && e.texture != null) return "Seen by OptiFine and ClientM players";
        if (e != null && e.none) return "No OptiFine cape found for " + name;
        return e != null && e.failed ? "Could not load your OptiFine cape" : "Loading your OptiFine cape...";
    }

    private static void download(Entry e) {
        DOWNLOADS.execute(() -> {
            try {
                Http.Response r = Http.get(ADDRESS + e.name + ".png", null, 10000);
                if (r.code == 404) {
                    e.none = true;
                    return;
                }
                if (r.code != 200) throw new java.io.IOException("HTTP " + r.code);
                BufferedImage image = ImageIO.read(new ByteArrayInputStream(r.body));
                if (image == null || image.getWidth() > MAX_SIDE || image.getHeight() > MAX_SIDE) return;
                e.image = fit(image);
                DOWNLOADED.add(e);
            } catch (Throwable t) {
                ClientM.LOG.debug("OptiFine cape of {}: {}", e.name, t.toString());
                e.retryAt = System.nanoTime() + RETRY_NANOS;
                e.failed = true;
            }
        });
    }

    /**
     * The game's cape model reads a 64 x 32 picture (or a multiple). OptiFine leaves out the unused part (46 x 22, 92 x
     * 44 ...), so the cape goes in the top left corner of the next size that holds it.
     */
    private static BufferedImage fit(BufferedImage cape) {
        int w = 64, h = 32;
        while (w < cape.getWidth() || h < cape.getHeight()) {
            w *= 2;
            h *= 2;
        }
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.drawImage(cape, 0, 0, null);
        g.dispose();
        return out;
    }

    /** Forgets every cape, so they are downloaded again (after changing yours, for example). */
    public static void reload() {
        reload = true;
    }

    /** Once per client tick, between frames. */
    public static void tick() {
        Minecraft mc = Minecraft.getMinecraft();
        if (reload || CAPES.size() > MAX_NAMES) {
            reload = false;
            for (Entry e : CAPES.values()) if (e.texture != null) mc.getTextureManager()
                .deleteTexture(e.texture);
            CAPES.clear();
        }
        Entry e = DOWNLOADED.poll();
        // Asked for before a reload: a newer entry has taken its place.
        if (e != null && CAPES.get(e.name) == e) {
            e.texture = mc.getTextureManager()
                .getDynamicTextureLocation("clientm_cape", new DynamicTexture(e.image));
            e.image = null;
        }
        if (mc.thePlayer == null) return;
        String message = MESSAGES.poll();
        if (message != null) ModuleManager.chat(message);
    }

    /** Opens the cape editor from the ClientM menu; what happens is told in chat. */
    public static void openEditor() {
        openEditor(MESSAGES::add);
    }

    /**
     * Opens OptiFine's cape editor for the account in use, the way OptiFine's own button does: the game tells Mojang it
     * is joining a server with a one-time id, and OptiFine checks that id with Mojang to know whose cape it is. The
     * session token itself goes to Mojang only.
     *
     * @param status told what is happening, on any thread
     */
    public static void openEditor(Consumer<String> status) {
        Minecraft mc = Minecraft.getMinecraft();
        // #if MC189
        // $$ GameProfile profile = mc.getSession().getProfile();
        // $$ MinecraftSessionService service = mc.getSessionService();
        // #else
        GameProfile profile = mc.getSession()
            .func_148256_e();
        MinecraftSessionService service = mc.func_152347_ac();
        // #endif
        String token = mc.getSession()
            .getToken();
        if (profile.getId() == null) {
            status.accept("Sign in to use the cape editor");
            return;
        }
        status.accept("Opening the cape editor...");
        DOWNLOADS.execute(() -> {
            try {
                String serverId = new BigInteger(128, new SecureRandom()).toString(16);
                service.joinServer(profile, token, serverId);
                String id = profile.getId()
                    .toString()
                    .replace("-", "");
                KangetsuLyrics.openUrl(
                    "https://optifine.net/capeChange?u=" + id + "&n=" + Http.enc(profile.getName()) + "&s=" + serverId);
                status.accept("Cape editor opened in your browser");
            } catch (Throwable t) {
                ClientM.LOG.warn("Could not open the cape editor: {}", t.toString());
                status.accept("Could not sign in to the cape editor");
            }
        });
    }
}
