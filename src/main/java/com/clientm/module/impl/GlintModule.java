package com.clientm.module.impl;

import org.lwjgl.opengl.GL11;

import com.clientm.ClientM;
import com.clientm.module.Category;
import com.clientm.module.Module;
import com.clientm.setting.BoolSetting;
import com.clientm.setting.IntSetting;

/** Recolours the enchantment glint, or hides it completely. The mixins in com.clientm.mixins read this. */
public class GlintModule extends Module {

    private static GlintModule instance;
    private static boolean hookLogged;

    private final BoolSetting show = add(new BoolSetting("show", "Show glint", true));
    private final BoolSetting custom = add(new BoolSetting("custom", "Custom colour", false));
    private final IntSetting red = add(new IntSetting("red", "Red", 128, 0, 255));
    private final IntSetting green = add(new IntSetting("green", "Green", 64, 0, 255));
    private final IntSetting blue = add(new IntSetting("blue", "Blue", 204, 0, 255));
    private final IntSetting strength = add(new IntSetting("strength", "Strength %", 100, 10, 200));

    public GlintModule() {
        super("glint", "Enchant Glint", Category.VISUAL, true);
        instance = this;
    }

    @Override
    public String description() {
        return "Recolour the enchantment glint or turn it off";
    }

    @Override
    public int previewColor() {
        if (!show.value) return -1;
        return custom.value ? (red.value << 16) | (green.value << 8) | blue.value : 0x8040CC;
    }

    /** Used by the video presets: hides the glint (forcing the module on) or shows it again. */
    public static void setShown(boolean shown) {
        GlintModule m = instance;
        if (m == null || m.show.value == shown) return;
        m.show.value = shown;
        if (!shown) m.enabled = true;
    }

    /** True when glint should not be drawn at all. */
    public static boolean hidden() {
        GlintModule m = instance;
        return m != null && m.enabled && !m.show.value;
    }

    /**
     * Stands in for the vanilla glint colour call. Vanilla passes (0.5, 0.25, 0.8) times a brightness factor, so the
     * factor is recovered from the red channel and applied to the custom colour.
     */
    public static void color(float r, float g, float b, float a) {
        GlintModule m = instance;
        if (!hookLogged) {
            hookLogged = true;
            ClientM.LOG.info("Glint colour hook is active");
        }
        if (m != null && m.enabled && m.custom.value) {
            float factor = r * 2.0F * (m.strength.value / 100.0F);
            r = m.red.value / 255.0F * factor;
            g = m.green.value / 255.0F * factor;
            b = m.blue.value / 255.0F * factor;
        }
        // #if MC189
        // $$ net.minecraft.client.renderer.GlStateManager.color(r, g, b, a);
        // #else
        GL11.glColor4f(r, g, b, a);
        // #endif
    }

    /**
     * The armour glint colour for the native player renderer: vanilla's (0.5, 0.25, 0.8) x 0.76, or the custom colour
     * worked out the same way {@link #color} does.
     */
    public static void armourGlintColour(float[] out) {
        float r = 0.5F * 0.76F, g = 0.25F * 0.76F, b = 0.8F * 0.76F;
        GlintModule m = instance;
        if (m != null && m.enabled && m.custom.value) {
            float factor = r * 2.0F * (m.strength.value / 100.0F);
            r = m.red.value / 255.0F * factor;
            g = m.green.value / 255.0F * factor;
            b = m.blue.value / 255.0F * factor;
        }
        out[0] = r;
        out[1] = g;
        out[2] = b;
    }

    /**
     * 1.8 item glint: vanilla hands its colour over as one ARGB number (0xFF8040CC). The custom colour replaces it at
     * the chosen strength.
     */
    public static int itemColour(int vanilla) {
        GlintModule m = instance;
        if (m == null || !m.enabled || !m.custom.value) return vanilla;
        float f = m.strength.value / 100.0F;
        int r = Math.min(255, Math.round(m.red.value * f));
        int g = Math.min(255, Math.round(m.green.value * f));
        int b = Math.min(255, Math.round(m.blue.value * f));
        return vanilla & 0xFF000000 | r << 16 | g << 8 | b;
    }
}
