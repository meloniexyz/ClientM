package com.clientm.module.impl;

import net.minecraft.client.shader.Framebuffer;

import org.lwjgl.opengl.GL20;

import com.clientm.ClientM;
import com.clientm.module.Category;
import com.clientm.module.Module;
import com.clientm.render.ScreenPass;
import com.clientm.setting.ActionSetting;
import com.clientm.setting.IntSetting;

/**
 * Colour saturation: makes the world's colours stronger or weaker, with hue, brightness and contrast next to it. It
 * runs after the world and the hand (and motion blur), before the HUD, so the HUD and menus keep their own colours.
 */
public class SaturationModule extends Module {

    private static SaturationModule instance;

    private final IntSetting saturation = add(new IntSetting("saturation", "Saturation %", 140, 0, 300));
    private final IntSetting brightness = add(new IntSetting("brightness", "Brightness %", 100, 50, 150));
    private final IntSetting contrast = add(new IntSetting("contrast", "Contrast %", 100, 50, 150));
    private final IntSetting hue = add(new IntSetting("hue", "Hue (degrees)", 0, -180, 180));

    // Grey is the brightness the eye sees (Rec. 709 weights); turning the hue is a rotation around the grey axis.
    private static final String FRAGMENT = "uniform sampler2D u_Frame;\n" + "uniform vec4 u_Adjust;\n"
        + "uniform vec2 u_Hue;\n"
        + "void main() {\n"
        + "    vec3 c = TEX(u_Frame, UV).rgb;\n"
        + "    vec3 axis = vec3(0.57735);\n"
        + "    c = c * u_Hue.x + cross(axis, c) * u_Hue.y + axis * dot(axis, c) * (1.0 - u_Hue.x);\n"
        + "    c = mix(vec3(dot(c, vec3(0.2126, 0.7152, 0.0722))), c, u_Adjust.x);\n"
        + "    c = (c - 0.5) * u_Adjust.z + 0.5;\n"
        + "    o_Color = vec4(clamp(c * u_Adjust.y, 0.0, 1.0), 1.0);\n"
        + "}\n";

    private final ScreenPass.Image frame = new ScreenPass.Image(false);
    private int program, uAdjust, uHue;
    private boolean failed;

    public SaturationModule() {
        super("saturation", "Color Saturation", Category.VISUAL, false);
        add(new ActionSetting("reset", "Back to Minecraft's colors", "Reset", this::reset));
        instance = this;
    }

    @Override
    public String description() {
        return "Stronger or weaker colors, hue, brightness, contrast";
    }

    private void reset() {
        saturation.value = brightness.value = contrast.value = 100;
        hue.value = 0;
    }

    private boolean neutral() {
        return saturation.value == 100 && brightness.value == 100 && contrast.value == 100 && hue.value == 0;
    }

    /** Whether it changes the picture, and so needs the game's picture to be readable. */
    public static boolean active() {
        SaturationModule m = instance;
        return m != null && m.enabled && !m.failed && !m.neutral();
    }

    @Override
    public void onDisable() {
        frame.release();
    }

    /** Called right after the world (and the hand) is drawn, before the HUD. */
    public static void afterWorld() {
        if (!active()) return;
        SaturationModule m = instance;
        Framebuffer game = ScreenPass.target();
        if (game == null || m.mc.theWorld == null) return;
        try {
            m.apply(game);
        } catch (Throwable t) {
            m.failed = true;
            game.bindFramebuffer(true);
            ClientM.LOG.warn("Color Saturation switched off after an error", t);
        }
    }

    private void apply(Framebuffer game) {
        if (program == 0) {
            int p = ScreenPass.program(FRAGMENT, "u_Frame");
            uAdjust = GL20.glGetUniformLocation(p, "u_Adjust");
            uHue = GL20.glGetUniformLocation(p, "u_Hue");
            program = p;
            ClientM.LOG.info("Color Saturation is active");
        }
        frame.copy(game);
        ScreenPass.begin(program);
        try {
            GL20.glUniform4f(uAdjust, saturation.value / 100f, brightness.value / 100f, contrast.value / 100f, 0f);
            double turn = Math.toRadians(hue.value);
            GL20.glUniform2f(uHue, (float) Math.cos(turn), (float) Math.sin(turn));
            ScreenPass.draw(program, game, frame.texture);
        } finally {
            ScreenPass.end(game);
        }
    }
}
