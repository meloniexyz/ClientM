package com.clientm.render;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;

import org.lwjgl.opengl.GL11;

import com.clientm.module.impl.FastDrawingModule;

/**
 * Text as display lists. Vanilla draws each letter with a glBegin, eight calls and a glEnd of its own, twice with a
 * shadow; a text that stays the same for a few frames is recorded once, by vanilla's own code, and called after that.
 *
 * Only text made of the font's first page, without obfuscated, underlined or struck-through parts: those change the
 * texture or the letters. Used on the game thread only. CLIENTM_FAST_TEXT=0 turns it off.
 */
public final class TextLists {

    private static final boolean OFF = "0".equals(System.getenv("CLIENTM_FAST_TEXT"));
    /** Recorded when it is drawn for the third time: a text that changes every frame is never worth it. */
    private static final int RECORD_AT = 3;
    private static final int MOST = 2048;
    /** Letters of the font's first page (vanilla's own list). */
    private static final String LETTERS = "\u00c0\u00c1\u00c2\u00c8\u00ca\u00cb\u00cd\u00d3\u00d4\u00d5\u00da\u00df\u00e3\u00f5\u011f\u0130"
        + "\u0131\u0152\u0153\u015e\u015f\u0174\u0175\u017e\u0207\u00c7\u00fc\u00e9\u00e2\u00e4\u00e0\u00e5\u00e7\u00ea\u00eb\u00e8"
        + "\u00ef\u00ee\u00ec\u00c4\u00c5\u00c9\u00e6\u00c6\u00f4\u00f6\u00f2\u00fb\u00f9\u00ff\u00d6\u00dc\u00f8\u00a3\u00d8\u00d7"
        + "\u0192\u00e1\u00ed\u00f3\u00fa\u00f1\u00d1\u00aa\u00ba\u00bf\u00ae\u00ac\u00bd\u00bc\u00a1\u00ab\u00bb";

    /** The font renderer, as {@code MixinFontRenderer_Lists} makes it. */
    public interface Font {

        void clientm$bindLetters();

        /** Draws with vanilla's code at 0, 0 in the colour already set; returns how far it got. */
        float clientm$draw(String text, boolean shadow);
    }

    private static final class Key {

        Object font;
        String text;
        boolean shadow;
        int color, alpha;

        Key set(Object font, String text, boolean shadow, int color, int alpha) {
            this.font = font;
            this.text = text;
            this.shadow = shadow;
            this.color = color;
            this.alpha = alpha;
            return this;
        }

        @Override
        public int hashCode() {
            return ((text.hashCode() * 31 + color) * 31 + alpha) * 2 + (shadow ? 1 : 0);
        }

        @Override
        public boolean equals(Object o) {
            Key k = (Key) o;
            return font == k.font && shadow == k.shadow && color == k.color && alpha == k.alpha && text.equals(k.text);
        }
    }

    private static final class Entry {

        /** How often it was asked for before it was recorded; -1 when it cannot be. */
        int asked;
        int list;
        float width;
    }

    private static final LinkedHashMap<Key, Entry> entries = new LinkedHashMap<>(256, 0.75f, true);
    private static final Key asking = new Key();
    private static boolean recording;
    /** How many lists were made, for the benchmark. */
    public static int made;

    private TextLists() {}

    /**
     * Draws a text at x, y.
     *
     * @param color 24 bits, already set as the current colour with this alpha
     * @return how wide it was, or NaN when vanilla has to draw it
     */
    public static float draw(Font font, String text, boolean shadow, float x, float y, float red, float green,
        float blue, float alpha) {
        if (OFF || recording || text.length() < 2 || !FastDrawingModule.on()
            || !Minecraft.getMinecraft()
                .isCallingFromMinecraftThread())
            return Float.NaN;
        int color = Math.round(red * 255) << 16 | Math.round(green * 255) << 8 | Math.round(blue * 255);
        Entry e = entries.get(asking.set(font, text, shadow, color, Float.floatToIntBits(alpha)));
        if (e == null) {
            e = new Entry();
            e.asked = plain(text) ? 1 : -1;
            entries.put(new Key().set(font, text, shadow, color, Float.floatToIntBits(alpha)), e);
            if (entries.size() > MOST) dropOldest();
            return Float.NaN;
        }
        if (e.asked < 0) return Float.NaN;
        if (e.list == 0) {
            if (++e.asked < RECORD_AT) return Float.NaN;
            if (!record(font, e, text, shadow, red, green, blue, alpha)) {
                e.asked = -1;
                return Float.NaN;
            }
        }
        font.clientm$bindLetters();
        GL11.glPushMatrix();
        GL11.glTranslatef(x, y, 0f);
        GL11.glCallList(e.list);
        GL11.glPopMatrix();
        // The list may have changed the colour, which the game does not know.
        GlStateManager.resetColor();
        return e.width;
    }

    private static boolean record(Font font, Entry e, String text, boolean shadow, float red, float green, float blue,
        float alpha) {
        // Somebody else is recording a list right now: there can only be one.
        if (GL11.glGetInteger(GL11.GL_LIST_INDEX) != 0) return false;
        int list = GL11.glGenLists(1);
        if (list == 0) return false;
        // Bound before, so that the list holds letters and colours only.
        font.clientm$bindLetters();
        recording = true;
        GL11.glNewList(list, GL11.GL_COMPILE);
        try {
            GlStateManager.resetColor();
            GlStateManager.color(red, green, blue, alpha);
            e.width = font.clientm$draw(text, shadow);
        } finally {
            GL11.glEndList();
            recording = false;
            GlStateManager.resetColor();
        }
        e.list = list;
        made++;
        return true;
    }

    private static boolean plain(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\u00a7' && i + 1 < text.length()) {
                if ("kmnKMN".indexOf(text.charAt(++i)) >= 0) return false;
            } else if ((c < ' ' || c > '~') && LETTERS.indexOf(c) < 0) return false;
        }
        return true;
    }

    private static void dropOldest() {
        Iterator<Map.Entry<Key, Entry>> all = entries.entrySet()
            .iterator();
        for (int i = 0; i < MOST / 8 && all.hasNext(); i++) {
            int list = all.next()
                .getValue().list;
            if (list != 0) GL11.glDeleteLists(list, 1);
            all.remove();
        }
    }

    /** The font changed. */
    public static void clear() {
        for (Entry e : entries.values()) if (e.list != 0) GL11.glDeleteLists(e.list, 1);
        entries.clear();
    }
}
