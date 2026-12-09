package com.clientm.gui;

/**
 * The colours of ClientM's own screens (loading screen, title screen, the ClientM menu). The launcher's Themes page
 * picks one and hands its name to the game in the CLIENTM_THEME environment variable; without it, or with a name this
 * build does not know, the game looks as it always has ("clientm": black, red accent, purple presets).
 * <p>
 * Colours are plain RGB; {@link #opaque} adds full alpha for the calls that want ARGB. This class uses nothing from
 * Minecraft, so the loading screen can read it before the game exists.
 */
public final class Theme {

    public static final String NAME;
    /** True for the two light themes: dark text on a pale background. */
    public static final boolean LIGHT;

    /** Screen background, and the colour it fades to at the bottom of the title screen. */
    public static final int BG, BG_LOW;
    /** Panels and buttons at rest; tiles on a panel, a tile under the pointer, text fields. */
    public static final int PANEL, TILE, TILE_HI, FIELD;
    /** Outlines. */
    public static final int LINE;
    /** Text: main, secondary, faint. */
    public static final int TEXT, TEXT_2, TEXT_3;
    /** The accent, its brighter form under the pointer, the accent when it is used as text, and text on the accent. */
    public static final int ACCENT, ACCENT_HI, ACCENT_TEXT, INK;
    /** Selection and presets (purple in the ClientM theme). */
    public static final int PRESET;
    /** A switch that is off. */
    public static final int SWITCH_OFF;
    /**
     * The launcher-style title screen: frame colour and its darker bottom edge, the secondary ("wooden") button from
     * top
     * to bottom with its border and text, the three darker steps of the accent for the raised main button, and the
     * colour of small capital labels.
     */
    public static final int WOOD, WOOD_D, BTN_TOP, BTN_BOT, BTN_EDGE, BTN_TEXT, ACCENT_D, ACCENT_DD, ACCENT_EDGE, LABEL;
    /** The theme's name as the launcher shows it. */
    public static final String TITLE;

    static {
        String name = System.getProperty("clientm.theme", System.getenv("CLIENTM_THEME"));
        name = name == null ? "clientm"
            : name.trim()
                .toLowerCase(java.util.Locale.ROOT);
        // bg, bgLow, panel, tile, line, text, accent, accentHi, ink, preset
        int[] c;
        boolean light = false;
        if (name.equals("oak")) {
            c = new int[] { 0x0F0A04, 0x231608, 0x1A1008, 0x2A1C0A, 0x4A3510, 0xF5EDD8, 0x5DB82A, 0x7ED44A, 0x0F2508,
                0x7ED44A };
        } else if (name.equals("deepslate")) {
            c = new int[] { 0x0A0C0F, 0x181C22, 0x12151A, 0x20252D, 0x2E343E, 0xE4EAF0, 0x4FD1D9, 0x8BE7EC, 0x052A2D,
                0x8BE7EC };
        } else if (name.equals("nether")) {
            c = new int[] { 0x110404, 0x2C0F0C, 0x1A0706, 0x2C0F0C, 0x541610, 0xFAE8DE, 0xF0A030, 0xFFC45C, 0x2A1402,
                0xFFC45C };
        } else if (name.equals("end")) {
            c = new int[] { 0x060707, 0x101311, 0x0B0D0C, 0x161A17, 0x40422C, 0xEEEED6, 0x3FC08F, 0x72DDB2, 0x04261A,
                0x72DDB2 };
        } else if (name.equals("ocean")) {
            c = new int[] { 0x031018, 0x09202C, 0x061822, 0x0D2936, 0x12343E, 0xE0F2F6, 0x4CC9B0, 0x80E2CF, 0x042620,
                0x80E2CF };
        } else if (name.equals("cherry")) {
            c = new int[] { 0x140A0D, 0x25141A, 0x1D0F14, 0x2F1A21, 0x4C2630, 0xFAECF0, 0xF29BB8, 0xFFBFD3, 0x3A0F1E,
                0xFFBFD3 };
        } else if (name.equals("birch")) {
            light = true;
            c = new int[] { 0xF7F1E3, 0xEAE0C8, 0xEEE4CC, 0xE3D6B6, 0xBEA070, 0x261B0C, 0x4BA21C, 0x66BA34, 0x0E2406,
                0x2E7410 };
        } else if (name.equals("taiga")) {
            light = true;
            c = new int[] { 0xF2F6F9, 0xDDE5EB, 0xE6EDF2, 0xD8E1E8, 0xA8BAC8, 0x14202A, 0x2E8B57, 0x46A56E, 0xF2FFF7,
                0x1D6A40 };
        } else {
            name = "clientm";
            c = null;
        }
        NAME = name;
        LIGHT = light;
        if (c == null) {
            // The original look, colour for colour.
            BG = 0x000000;
            BG_LOW = 0x16070B;
            PANEL = 0x0B0B0F;
            TILE = 0x15151B;
            TILE_HI = 0x1C1C24;
            FIELD = 0x17171D;
            LINE = 0x22222C;
            TEXT = 0xEDEDF2;
            TEXT_2 = 0xA3A3B2;
            TEXT_3 = 0x6C6C7C;
            ACCENT = 0xFF4D5E;
            ACCENT_HI = 0xFF6B79;
            ACCENT_TEXT = 0xFF4D5E;
            INK = 0x0C0A18;
            PRESET = 0xA99DFF;
            SWITCH_OFF = 0x2E2E38;
        } else {
            BG = c[0];
            BG_LOW = c[1];
            PANEL = c[2];
            TILE = c[3];
            LINE = c[4];
            TEXT = c[5];
            ACCENT = c[6];
            ACCENT_HI = c[7];
            INK = c[8];
            PRESET = c[9];
            TILE_HI = mix(TILE, TEXT, 0.92f);
            FIELD = mix(PANEL, BG, 0.5f);
            TEXT_2 = mix(TEXT, PANEL, light ? 0.78f : 0.68f);
            TEXT_3 = mix(TEXT, PANEL, light ? 0.62f : 0.45f);
            // As text the accent must stand out from the background: the bright form on dark, the deep one on light.
            ACCENT_TEXT = light ? c[9] : c[7];
            SWITCH_OFF = mix(LINE, TEXT, 0.85f);
        }
    }

    static {
        // wood, woodDark, btnTop, btnBottom, btnEdge, btnText, accentD, accentDD, accentEdge, label
        int[] w;
        String title;
        switch (NAME) {
            case "oak":
                title = "Oak";
                w = new int[] { 0x785828, 0x4A3510, 0x8A6532, 0x6E4E24, 0x3E2C0E, 0xF5EDD8, 0x3D8A16, 0x2A6010,
                    0x1E4A0A, 0xA8845A };
                break;
            case "deepslate":
                title = "Deepslate";
                w = new int[] { 0x626E7E, 0x2E343E, 0x5C6878, 0x46505E, 0x252B34, 0xE4EAF0, 0x2BA3AB, 0x1D777D,
                    0x11494D, 0x9DAABB };
                break;
            case "nether":
                title = "Nether";
                w = new int[] { 0x9C3428, 0x541610, 0x8E3426, 0x6C261C, 0x3A0E08, 0xFAE8DE, 0xC47A14, 0x8E540A,
                    0x5C3604, 0xD4806A };
                break;
            case "end":
                title = "The End";
                w = new int[] { 0x96986A, 0x40422C, 0x7E8058, 0x626444, 0x33341F, 0xF4F4DE, 0x26946A, 0x1A6A4C,
                    0x0F4430, 0xC4C690 };
                break;
            case "ocean":
                title = "Ocean";
                w = new int[] { 0x347082, 0x12343E, 0x2F6A7C, 0x22525F, 0x0E2C35, 0xE0F2F6, 0x2E9C86, 0x1F7262,
                    0x124A40, 0x86C0CE };
                break;
            case "cherry":
                title = "Cherry Grove";
                w = new int[] { 0x925664, 0x4C2630, 0x8A4E5C, 0x6C3C48, 0x3A1C24, 0xFAECF0, 0xCB7393, 0x9A4E6A,
                    0x6A3248, 0xD6A0AE };
                break;
            case "birch":
                title = "Birch";
                w = new int[] { 0x805E32, 0xBEA070, 0xECD8AE, 0xD8BC88, 0x9E7A48, 0x2E200C, 0x3A8214, 0x2C6410,
                    0x1F4A0A, 0x6E4E24 };
                break;
            case "taiga":
                title = "Snowy Taiga";
                w = new int[] { 0x4A6272, 0xA8BAC8, 0xDCE6EE, 0xC4D2DE, 0x7E96A8, 0x14202A, 0x227048, 0x185638,
                    0x0F3A26, 0x3E5868 };
                break;
            default:
                title = "ClientM";
                w = new int[] { 0x78788C, 0x2C2C3A, 0x2C2C38, 0x1F1F29, 0x0E0E14, 0xEDEDF2, 0xD93446, 0xA32232,
                    0x5E101B, 0xA3A3B2 };
        }
        TITLE = title;
        WOOD = w[0];
        WOOD_D = w[1];
        BTN_TOP = w[2];
        BTN_BOT = w[3];
        BTN_EDGE = w[4];
        BTN_TEXT = w[5];
        ACCENT_D = w[6];
        ACCENT_DD = w[7];
        ACCENT_EDGE = w[8];
        LABEL = w[9];
    }

    private Theme() {}

    /** The colour at the given alpha (0-255). */
    public static int alpha(int rgb, int alpha) {
        return alpha << 24 | rgb;
    }

    /** The colour with full alpha, for calls that take ARGB. */
    public static int opaque(int rgb) {
        return 0xFF000000 | rgb;
    }

    /** A see-through wash over a surface: white on the dark themes, black on the light ones. */
    public static int over(int alpha) {
        return alpha << 24 | (LIGHT ? 0x000000 : 0xFFFFFF);
    }

    /** {@code share} of {@code a}, the rest of {@code b}. */
    private static int mix(int a, int b, float share) {
        int r = Math.round((a >> 16 & 255) * share + (b >> 16 & 255) * (1 - share));
        int g = Math.round((a >> 8 & 255) * share + (b >> 8 & 255) * (1 - share));
        int bl = Math.round((a & 255) * share + (b & 255) * (1 - share));
        return r << 16 | g << 8 | bl;
    }
}
