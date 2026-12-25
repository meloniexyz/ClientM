package com.clientm.net;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Nametags of more than one line from servers that run Lunar Client's server plugin (see {@link ApolloTeam}, which
 * reads the channel). HCF servers use them for the faction above a player's name: vanilla nametags have one line, so
 * without this only the name shows. Nothing is worked out here: a player has these lines only when the server sends
 * them to you.
 * <p>
 * {@code lunarclient.apollo.nametag.v1.OverrideNametagMessage} holds a player id and the lines as chat JSON, the top
 * one first; they take the place of the whole nametag, name included. {@code ResetNametagMessage} (a player id) and
 * {@code ResetNametagsMessage} (nothing) give the ordinary nametag back.
 */
public final class ApolloNametags {

    private static final String COLOURS = "black dark_blue dark_green dark_aqua dark_red dark_purple gold gray "
        + "dark_gray blue green aqua red light_purple yellow white";
    private static final int[] RGB = { 0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA,
        0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF };
    private static final String[] STYLES = { "obfuscated", "bold", "strikethrough", "underlined", "italic" };

    /** Written on the network thread, read while drawing. */
    private static final Map<UUID, String[]> LINES = new ConcurrentHashMap<>();
    /** Whether the server moved you to another world since it last named itself. Network thread only. */
    private static boolean moved;

    private ApolloNametags() {}

    /** The server's lines for this player, the top one first; empty: no nametag at all; null: the ordinary one. */
    public static String[] lines(Entity entity) {
        if (LINES.isEmpty() || !(entity instanceof EntityPlayer)) return null;
        UUID id = ((EntityPlayer) entity).getGameProfile()
            .getId();
        return id == null ? null : LINES.get(id);
    }

    public static void clear() {
        LINES.clear();
    }

    /** The server let you in: nothing sent before counts. Network thread, in the order things arrive. */
    public static void joined() {
        moved = false;
        clear();
    }

    public static void movedWorld() {
        moved = true;
    }

    /**
     * The server said what software it runs, which it does when you join it. Behind a proxy (hub to HCF and back) the
     * connection stays and some proxies only show a change of world, so the two together are taken as another server.
     */
    public static void serverNamed() {
        if (moved) clear();
        moved = false;
    }

    /** One nametag message; type is its full name. */
    static void read(String type, byte[] value) {
        if (type.endsWith(".ResetNametagsMessage")) {
            clear();
            return;
        }
        boolean override = type.endsWith(".OverrideNametagMessage");
        if (value == null || !override && !type.endsWith(".ResetNametagMessage")) return;
        UUID id = null;
        List<String> lines = new ArrayList<>();
        for (ApolloTeam.Proto.Field f : ApolloTeam.Proto.parse(value)) {
            if (f.bytes == null) continue;
            if (ApolloTeam.looksLikeText(f.bytes)) {
                lines.add(formatted(new String(f.bytes, StandardCharsets.UTF_8)));
                continue;
            }
            List<ApolloTeam.Proto.Field> inner = ApolloTeam.Proto.tryParse(f.bytes);
            UUID u = inner == null ? null : ApolloTeam.uuid(inner);
            if (u != null) id = u;
        }
        if (id == null) return;
        if (override) LINES.put(id, lines.toArray(new String[0]));
        else LINES.remove(id);
    }

    /**
     * Chat JSON as text with the game's own colour codes. The game's reader does not know the colours newer servers
     * may send (#rrggbb), so those become the nearest of the sixteen.
     */
    private static String formatted(String json) {
        StringBuilder out = new StringBuilder();
        String[] last = { "" };
        write(new JsonParser().parse(json), "", new boolean[STYLES.length], out, last);
        return out.toString();
    }

    private static void write(JsonElement e, String colour, boolean[] styles, StringBuilder out, String[] last) {
        if (e.isJsonPrimitive()) {
            put(e.getAsString(), colour, styles, out, last);
        } else if (e.isJsonArray()) {
            // The first part is the parent of the rest: they take its colour unless they have their own
            JsonObject parent = null;
            for (JsonElement x : e.getAsJsonArray()) {
                write(x, colour, styles, out, last);
                if (parent != null || !x.isJsonObject()) continue;
                parent = x.getAsJsonObject();
                colour = colour(parent, colour);
                styles = styles(parent, styles);
            }
        } else if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            colour = colour(o, colour);
            styles = styles(o, styles);
            if (o.has("text")) put(
                o.get("text")
                    .getAsString(),
                colour,
                styles,
                out,
                last);
            if (o.has("extra")) for (JsonElement x : o.getAsJsonArray("extra")) write(x, colour, styles, out, last);
        }
    }

    private static void put(String text, String colour, boolean[] styles, StringBuilder out, String[] last) {
        if (text.isEmpty()) return;
        StringBuilder codes = new StringBuilder(colour);
        for (int i = 0; i < styles.length; i++) if (styles[i]) codes.append('\u00a7')
            .append("klmno".charAt(i));
        String now = codes.toString();
        if (!now.equals(last[0])) {
            // A colour ends the styles before it; without one they have to be ended
            if (colour.isEmpty()) out.append("\u00a7r");
            out.append(now);
        }
        // Codes written into the text itself may have changed the style
        last[0] = text.indexOf('\u00a7') >= 0 ? null : now;
        out.append(text.replace('\n', ' '));
    }

    private static boolean[] styles(JsonObject o, boolean[] parent) {
        boolean[] out = parent.clone();
        for (int i = 0; i < STYLES.length; i++) if (o.has(STYLES[i])) out[i] = o.get(STYLES[i])
            .getAsBoolean();
        return out;
    }

    private static String colour(JsonObject o, String parent) {
        if (!o.has("color")) return parent;
        String name = o.get("color")
            .getAsString();
        int at = -1;
        if (name.startsWith("#")) at = nearest(Integer.parseInt(name.substring(1), 16));
        else {
            String[] names = COLOURS.split(" ");
            for (int i = 0; i < names.length; i++) if (names[i].equals(name)) at = i;
        }
        return at < 0 ? parent : "\u00a7" + Integer.toHexString(at);
    }

    private static int nearest(int rgb) {
        int best = 15, least = Integer.MAX_VALUE;
        for (int i = 0; i < RGB.length; i++) {
            int r = (rgb >> 16 & 255) - (RGB[i] >> 16 & 255), g = (rgb >> 8 & 255) - (RGB[i] >> 8 & 255),
                b = (rgb & 255) - (RGB[i] & 255);
            int d = r * r + g * g + b * b;
            if (d < least) {
                least = d;
                best = i;
            }
        }
        return best;
    }
}
