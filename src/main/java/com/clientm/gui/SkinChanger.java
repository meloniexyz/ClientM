package com.clientm.gui;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ImageBufferDownload;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;

import com.clientm.ClientM;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.kangetsulyrics.lyrics.Http;

/**
 * The skin of the account in use, for the title screen: shows it, lets the player pick a picture and puts it on the
 * account through Mojang's own API. Nothing is uploaded before Apply is pressed. Everything here runs on the client
 * thread except the bodies given to {@link #background}; those hand their results back through {@link #DONE}.
 */
public final class SkinChanger {

    private static final String PROFILE = "https://sessionserver.mojang.com/session/minecraft/profile/";
    private static final String UPLOAD = "https://api.minecraftservices.com/minecraft/profile/skins";
    private static final ResourceLocation DEFAULT = new ResourceLocation("textures/entity/steve.png");
    private static final int MAX_FILE = 1 << 20;

    /** A skin as it is shown. */
    private static final class Skin {

        /** The file, for uploading it (again). Null for the default skin. */
        byte[] png;
        BufferedImage full;
        ResourceLocation texture;
        boolean slim;
    }

    private static final Queue<Runnable> DONE = new ConcurrentLinkedQueue<>();

    /** The account the fields below are about. */
    private static String account;
    private static Skin current;
    /** Chosen but not applied yet, or null. */
    private static Skin pending;
    private static boolean picking, uploading;
    private static String status;
    private static long statusUntil;

    // The skin applied this session, worn in game right away (the game itself keeps the old one for a while)
    private static String wornAccount;
    private static ResourceLocation worn;
    private static boolean wornSlim;

    private SkinChanger() {}

    private static String currentAccount() {
        String id = Minecraft.getMinecraft()
            .getSession()
            .getPlayerID();
        return id == null ? "" : id.replace("-", "");
    }

    /** Once per frame while the title screen is up: takes in finished work and follows account switches. */
    static void update() {
        for (Runnable r; (r = DONE.poll()) != null;) r.run();
        String now = currentAccount();
        if (now.equals(account)) return;
        account = now;
        drop(pending);
        pending = null;
        status = null;
        if (current == null || current.png != null) show(defaultSkin());
        if (now.matches("[0-9a-fA-F]{32}")) background(() -> fetch(now));
    }

    private static void background(Runnable work) {
        Thread t = new Thread(work, "ClientM skin");
        t.setDaemon(true);
        t.start();
    }

    // ------------------------------------------------------------------ what the title screen shows

    static ResourceLocation texture() {
        return pending != null ? pending.texture : current.texture;
    }

    static boolean slim() {
        return pending != null ? pending.slim : current.slim;
    }

    static boolean hasPending() {
        return pending != null;
    }

    static boolean busy() {
        return picking || uploading;
    }

    /** A line about what just happened, or null. */
    static String status() {
        if (status != null && System.currentTimeMillis() > statusUntil) status = null;
        return status;
    }

    private static void say(String text) {
        status = text;
        statusUntil = System.currentTimeMillis() + 8000;
    }

    /** The same from any thread. */
    static void sayLater(String text) {
        DONE.add(() -> say(text));
    }

    private static void show(Skin skin) {
        drop(current);
        current = skin;
    }

    private static void drop(Skin skin) {
        if (skin != null && skin.texture != null) Minecraft.getMinecraft()
            .getTextureManager()
            .deleteTexture(skin.texture);
    }

    // ------------------------------------------------------------------ the account's skin

    private static Skin defaultSkin() {
        Skin s = new Skin();
        try (InputStream in = Minecraft.getMinecraft()
            .getResourceManager()
            .getResource(DEFAULT)
            .getInputStream()) {
            s.full = full(ImageIO.read(in));
        } catch (Throwable t) {
            s.full = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        }
        s.texture = upload(s.full);
        return s;
    }

    private static ResourceLocation upload(BufferedImage image) {
        return Minecraft.getMinecraft()
            .getTextureManager()
            .getDynamicTextureLocation("clientm_skin", new DynamicTexture(image));
    }

    /** Looks up the account's skin in its public profile. Background thread. */
    private static void fetch(String id) {
        try {
            Http.Response r = Http.get(PROFILE + id, null, 10000);
            if (r.code != 200) return; // not a Minecraft account (a test session), or asked too often
            JsonObject profile = new JsonParser().parse(r.text())
                .getAsJsonObject();
            for (JsonElement e : profile.getAsJsonArray("properties")) {
                JsonObject p = e.getAsJsonObject();
                if (!"textures".equals(
                    p.get("name")
                        .getAsString()))
                    continue;
                byte[] json = Base64.getDecoder()
                    .decode(
                        p.get("value")
                            .getAsString());
                JsonObject textures = new JsonParser().parse(new String(json, StandardCharsets.UTF_8))
                    .getAsJsonObject()
                    .getAsJsonObject("textures");
                if (textures == null || !textures.has("SKIN")) return;
                JsonObject skin = textures.getAsJsonObject("SKIN");
                String url = skin.get("url")
                    .getAsString()
                    .replace("http://", "https://");
                Http.Response file = Http.get(url, null, 10000);
                if (file.code != 200) return;
                Skin s = read(file.body);
                s.slim = skin.has("metadata") && "slim".equals(
                    skin.getAsJsonObject("metadata")
                        .get("model")
                        .getAsString());
                DONE.add(() -> {
                    // Switched away, or a new skin was applied, while this was on its way
                    if (!id.equals(account) || current.png != null) return;
                    s.texture = upload(s.full);
                    show(s);
                });
                return;
            }
        } catch (Throwable t) {
            ClientM.LOG.warn("Could not load the account's skin: {}", t.toString());
        }
    }

    // ------------------------------------------------------------------ changing it

    /** Asks for a skin file; it is then shown, ready to apply. */
    static void pick() {
        if (busy()) return;
        picking = true;
        String id = account;
        background(() -> {
            java.awt.Frame owner = null;
            try {
                owner = new java.awt.Frame();
                owner.setUndecorated(true);
                owner.setAlwaysOnTop(true);
                owner.setLocationRelativeTo(null);
                owner.setVisible(true);
                java.awt.FileDialog d = new java.awt.FileDialog(owner, "Choose a skin", java.awt.FileDialog.LOAD);
                d.setFile("*.png");
                d.setVisible(true);
                if (d.getFile() == null) return;
                File file = new File(d.getDirectory(), d.getFile());
                if (file.length() > MAX_FILE) throw new IOException("too big");
                Skin s = read(Files.readAllBytes(file.toPath()));
                DONE.add(() -> {
                    if (!id.equals(account)) return;
                    s.texture = upload(s.full);
                    drop(pending);
                    pending = s;
                    status = null;
                });
            } catch (IOException e) {
                sayLater("A skin is a PNG of 64 x 64 or 64 x 32");
            } catch (Throwable t) {
                ClientM.LOG.warn("Could not ask for a skin file", t);
                sayLater("Could not open the file window");
            } finally {
                if (owner != null) owner.dispose();
                DONE.add(() -> picking = false);
            }
        });
    }

    /** Switches between wide and slim arms; for the skin already worn that is a change to apply too. */
    static void toggleArms() {
        if (busy()) return;
        if (pending == null) {
            if (current.png == null) {
                say("Choose a skin first");
                return;
            }
            Skin s = new Skin();
            s.png = current.png;
            s.full = current.full;
            s.slim = current.slim;
            s.texture = upload(s.full);
            pending = s;
        }
        pending.slim = !pending.slim;
    }

    static void cancel() {
        if (busy()) return;
        drop(pending);
        pending = null;
        status = null;
    }

    /** Puts the chosen skin on the account. */
    static void apply() {
        if (busy() || pending == null) return;
        String token = Minecraft.getMinecraft()
            .getSession()
            .getToken();
        String id = account;
        if (token == null || token.length() < 32) {
            say("Sign in to change your skin");
            return;
        }
        uploading = true;
        say("Uploading...");
        Skin s = pending;
        boolean slim = s.slim;
        background(() -> {
            String answer;
            try {
                answer = send(s.png, slim, token);
            } catch (Throwable t) {
                ClientM.LOG.warn("Could not upload the skin: {}", t.toString());
                answer = "No connection to Mojang";
            }
            String problem = answer;
            DONE.add(() -> {
                uploading = false;
                if (problem == null) applied(id, s, slim);
                if (id.equals(account)) say(problem == null ? "Skin changed" : problem);
            });
        });
    }

    /** Null when it worked, else what to tell the player. */
    private static String send(byte[] png, boolean slim, String token) throws IOException {
        String boundary = "ClientM" + Long.toHexString(System.nanoTime());
        String head = "--" + boundary
            + "\r\nContent-Disposition: form-data; name=\"variant\"\r\n\r\n"
            + (slim ? "slim" : "classic")
            + "\r\n--"
            + boundary
            + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"skin.png\"\r\n"
            + "Content-Type: image/png\r\n\r\n";
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(head.getBytes(StandardCharsets.UTF_8));
        body.write(png);
        body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        Map<String, String> headers = new HashMap<>();
        headers.put("Authorization", "Bearer " + token);
        headers.put("Content-Type", "multipart/form-data; boundary=" + boundary);
        Http.Response r = Http.send("POST", UPLOAD, headers, body.toByteArray(), 20000);
        if (r.code / 100 == 2) return null;
        ClientM.LOG.warn("Mojang answered the skin upload with HTTP {}", r.code);
        if (r.code == 401 || r.code == 403) return "Sign-in ran out: restart from the launcher";
        if (r.code == 429) return "Too many changes: wait a minute";
        return r.code == 400 ? "Mojang did not accept this skin" : "Mojang has a problem, try again later";
    }

    private static void applied(String id, Skin s, boolean slim) {
        Accounts.newSkin(id, s.full);
        ResourceLocation old = worn;
        // As the game prepares a downloaded skin: 64 x 32 on 1.7.10, 64 x 64 on 1.8.9
        worn = upload(new ImageBufferDownload().parseUserSkin(s.full));
        wornAccount = id;
        wornSlim = slim;
        if (old != null) Minecraft.getMinecraft()
            .getTextureManager()
            .deleteTexture(old);
        if (pending != s) return; // switched to another account meanwhile
        pending = null;
        show(s);
    }

    /** The skin applied this session if this is the player themself, else null. */
    public static ResourceLocation wornBy(Entity player) {
        if (worn == null || player != Minecraft.getMinecraft().thePlayer) return null;
        return wornAccount.equals(currentAccount()) ? worn : null;
    }

    public static boolean wornSlim() {
        return wornSlim;
    }

    // ------------------------------------------------------------------ pictures

    private static Skin read(byte[] png) throws IOException {
        boolean isPng = png.length > 8 && (png[0] & 255) == 0x89 && png[1] == 'P' && png[2] == 'N' && png[3] == 'G';
        BufferedImage image = isPng ? ImageIO.read(new ByteArrayInputStream(png)) : null;
        if (image == null || image.getWidth() != 64 || image.getHeight() != 64 && image.getHeight() != 32)
            throw new IOException("not a skin");
        Skin s = new Skin();
        s.png = png;
        // A first guess at the arm width: slim skins leave the last two columns of the arm's picture empty
        s.slim = image.getHeight() == 64 && empty(image, 54, 20, 56, 32);
        s.full = full(image);
        return s;
    }

    private static boolean empty(BufferedImage image, int x1, int y1, int x2, int y2) {
        for (int y = y1; y < y2; y++) for (int x = x1; x < x2; x++) if (image.getRGB(x, y) >>> 24 != 0) return false;
        return true;
    }

    /** The skin as a 64 x 64 picture; the old 64 x 32 kind gets its left arm and leg as mirrored copies. */
    private static BufferedImage full(BufferedImage in) {
        BufferedImage out = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.drawImage(in, 0, 0, null);
        g.dispose();
        if (in.getHeight() == 32) {
            mirrorLimb(out, 0, 16, 16, 48);
            mirrorLimb(out, 40, 16, 32, 48);
            // Old editors saved the unused hat as solid colour; the game then leaves it out
            boolean solid = true;
            for (int y = 0; y < 16; y++) for (int x = 32; x < 64; x++) solid &= out.getRGB(x, y) >>> 24 >= 128;
            if (solid) for (int y = 0; y < 16; y++) for (int x = 32; x < 64; x++) out.setRGB(x, y, 0);
        }
        // The inner layer is never see-through in the game
        solid(out, 0, 0, 32, 16);
        solid(out, 0, 16, 64, 32);
        solid(out, 16, 48, 48, 64);
        return out;
    }

    private static void solid(BufferedImage image, int x1, int y1, int x2, int y2) {
        for (int y = y1; y < y2; y++) for (int x = x1; x < x2; x++) image.setRGB(x, y, image.getRGB(x, y) | 0xFF000000);
    }

    private static void mirrorLimb(BufferedImage image, int sx, int sy, int dx, int dy) {
        mirror(image, sx + 4, sy, dx + 4, dy, 4); // top
        mirror(image, sx + 8, sy, dx + 8, dy, 4); // bottom
        mirror(image, sx, sy + 4, dx + 8, dy + 4, 12); // right side becomes the left one
        mirror(image, sx + 4, sy + 4, dx + 4, dy + 4, 12); // front
        mirror(image, sx + 8, sy + 4, dx, dy + 4, 12); // left side becomes the right one
        mirror(image, sx + 12, sy + 4, dx + 12, dy + 4, 12); // back
    }

    private static void mirror(BufferedImage image, int sx, int sy, int dx, int dy, int h) {
        for (int y = 0; y < h; y++)
            for (int x = 0; x < 4; x++) image.setRGB(dx + 3 - x, dy + y, image.getRGB(sx + x, sy + y));
    }
}
