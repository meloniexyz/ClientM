package com.clientm.gui;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;

import org.lwjgl.opengl.GL11;

/**
 * The launcher's look for the screens ClientM does not draw itself. Minecraft's world list, server list, options and
 * most mods' settings screens are all built from the same three things: the button, the dirt background and the
 * scrolling list. Mixins hand those three to this class, so every screen made of them follows the theme (see
 * {@link Theme}) without knowing about it.
 * <p>
 * Those screens write in white, so on the two light themes their background is the theme's dark text colour instead
 * of its pale one; buttons, strips and accents are the theme's own.
 */
public final class MenuTheme {

    /** Height of one band of the background, and the distance between its plank lines. */
    private static final int BAND = 12;
    private static final int BACK = Theme.LIGHT ? shade(Theme.TEXT, 0.55f) : Theme.BG;
    private static final int BACK_LOW = Theme.LIGHT ? Theme.TEXT : Theme.BG_LOW;

    private MenuTheme() {}

    private static int shade(int rgb, float keep) {
        return Math.round((rgb >> 16 & 255) * keep) << 16 | Math.round((rgb >> 8 & 255) * keep) << 8
            | Math.round((rgb & 255) * keep);
    }

    private static int between(int a, int b, float t) {
        int r = Math.round((a >> 16 & 255) * (1 - t) + (b >> 16 & 255) * t);
        int g = Math.round((a >> 8 & 255) * (1 - t) + (b >> 8 & 255) * t);
        int bl = Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return r << 16 | g << 8 | bl;
    }

    /** A rectangle, with the alpha test off so faint ones are not thrown away (see ClientMainMenu). */
    private static void fill(int x0, int y0, int x1, int y1, int argb) {
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        Gui.drawRect(x0, y0, x1, y1, argb);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
    }

    /**
     * The part of the screen background between y0 and y1 (the whole of it for 0 to screenH): the theme's
     * background darkening towards the bottom in bands, plank lines, and the accent strip along the very top.
     */
    public static void backdrop(int x0, int y0, int x1, int y1, int screenH) {
        for (int y = y0 / BAND * BAND; y < y1; y += BAND) {
            int colour = between(BACK, BACK_LOW, Math.min(1f, y / (float) Math.max(1, screenH)));
            fill(x0, Math.max(y, y0), x1, Math.min(y + BAND, y1), Theme.opaque(colour));
            int line = y + BAND - 1;
            if (line >= y0 && line < y1) fill(x0, line, x1, line + 1, Theme.alpha(Theme.WOOD, 0x14));
        }
        for (int x = x0 + 35; x < x1; x += 36) fill(x, y0, x + 1, y1, Theme.alpha(Theme.WOOD, 0x0D));
        if (y0 < 1) fill(x0, 0, x1, 1, Theme.opaque(Theme.ACCENT_HI));
        if (y0 < 2 && y1 > 1) fill(x0, 1, x1, 2, Theme.opaque(Theme.ACCENT));
        if (y0 < 3 && y1 > 2) fill(x0, 2, x1, 3, Theme.opaque(Theme.ACCENT_D));
    }

    /** The inside of a scrolling list: the background, sunk a little, between two thin frame lines. */
    public static void listWell(int left, int top, int right, int bottom) {
        fill(left, top, right, bottom, 0x66000000);
        fill(left, top, right, top + 1, Theme.alpha(Theme.WOOD, 0x60));
        fill(left, bottom - 1, right, bottom, Theme.alpha(Theme.WOOD, 0x60));
    }

    /**
     * A button body. State is Minecraft's: 0 switched off (also the track of a slider), 1 at rest, 2 under the
     * pointer.
     */
    public static void button(int x, int y, int w, int h, int state) {
        if (w < 3 || h < 3) return;
        if (state == 2) {
            // The accent, raised: light top edge, dark bottom edge
            fill(x, y, x + w, y + h, Theme.opaque(Theme.ACCENT_EDGE));
            fill(x + 1, y + 1, x + w - 1, y + h - 1, Theme.opaque(Theme.ACCENT_D));
            fill(x + 1, y + 1, x + w - 1, y + 2, Theme.opaque(Theme.ACCENT_HI));
            fill(x + 1, y + h - 3, x + w - 1, y + h - 1, Theme.opaque(Theme.ACCENT_DD));
            return;
        }
        // The wooden button: lighter upper half, a light top edge and a shaded bottom one
        fill(x, y, x + w, y + h, Theme.opaque(Theme.BTN_EDGE));
        fill(x + 1, y + 1, x + w - 1, y + h / 2, Theme.opaque(Theme.BTN_TOP));
        fill(x + 1, y + h / 2, x + w - 1, y + h - 1, Theme.opaque(Theme.BTN_BOT));
        fill(x + 1, y + 1, x + w - 1, y + 2, 0x2EFFFFFF);
        fill(x + 1, y + h - 3, x + w - 1, y + h - 1, 0x2E000000);
        if (state == 0) fill(x + 1, y + 1, x + w - 1, y + h - 1, 0x8C000000);
    }

    /** The label on a button, centred on x. */
    public static void label(FontRenderer font, String text, int x, int y, int state) {
        int left = x - font.getStringWidth(text) / 2;
        if (state == 2) font.drawStringWithShadow(text, left, y, 0xFFFFFF);
        else if (state == 0) font.drawString(text, left, y, between(Theme.BTN_TEXT, Theme.BTN_BOT, 0.45f));
        else if (Theme.LIGHT) font.drawString(text, left, y, Theme.BTN_TEXT);
        else font.drawStringWithShadow(text, left, y, Theme.BTN_TEXT);
    }

    /** The handle of a slider: a block of the accent. */
    public static void knob(int x, int y, int w, int h) {
        fill(x, y, x + w, y + h, Theme.opaque(Theme.ACCENT_EDGE));
        fill(x + 1, y + 1, x + w - 1, y + h - 1, Theme.opaque(Theme.ACCENT));
        fill(x + 1, y + 1, x + w - 1, y + 2, Theme.opaque(Theme.ACCENT_HI));
        fill(x + 1, y + h - 3, x + w - 1, y + h - 1, Theme.opaque(Theme.ACCENT_DD));
    }
}
