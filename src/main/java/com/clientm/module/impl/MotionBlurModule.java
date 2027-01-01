package com.clientm.module.impl;

import net.minecraft.client.shader.Framebuffer;

import com.clientm.ClientM;
import com.clientm.module.Category;
import com.clientm.module.Module;
import com.clientm.polyblur.PolyBlur;
import com.clientm.render.ScreenPass;
import com.clientm.setting.BoolSetting;
import com.clientm.setting.ChoiceSetting;
import com.clientm.setting.IntSetting;

/**
 * Motion blur: PolyBlur by Polyfrost (see {@link PolyBlur}), with its settings and defaults, and ClientM's own
 * blur for the held item alone. That one needs the hand drawn by the game itself, so it does nothing with a shader
 * pack.
 */
public class MotionBlurModule extends Module {

    private static MotionBlurModule instance;
    /** Above every type * 3 + mode, for {@link #look}. */
    private static final int HAND_ONLY = 9;

    /** Whatever the blur type is: the world stays sharp and the held item leaves a trail. */
    private final BoolSetting handOnly = add(new BoolSetting("handOnly", "Hand / held item only", false));
    private final ChoiceSetting type = add(
        new ChoiceSetting("type", "Blur type", PolyBlur.HYBRID, "Phosphor", "Unity", "Hybrid"));
    private final ChoiceSetting mode = add(
        new ChoiceSetting(
            "phosphorMode",
            "Phosphor mode",
            PolyBlur.ALPHA_DECAY,
            "Weighted Max",
            "Linear Mix",
            "Alpha Decay"));
    private final IntSetting strength = add(new IntSetting("strength", "Blur strength", 3, 1, 10));
    private final IntSetting handStrength = add(
        new IntSetting("handStrength", "Hand blur strength (Hybrid, hand only)", 5, 1, 10));
    private final BoolSetting stillBlur = add(new BoolSetting("stillBlur", "Still blur (Unity)", false));
    private final IntSetting stillStrength = add(
        new IntSetting("stillStrength", "Still blur strength (Unity)", 3, 1, 10));
    private final IntSetting samples = add(new IntSetting("samples", "Samples (Unity, Hybrid)", 16, 4, 32));
    private final BoolSetting blurHand = add(new BoolSetting("blurHand", "Blur hand (Phosphor, Unity)", true));

    private boolean failed, logged;
    /** The world was blurred before the hand was drawn. */
    private boolean worldDone;
    /** Hand only: the world was remembered, and the held item is being drawn over it. */
    private boolean handStarted;
    private int lastLook = -1;

    public MotionBlurModule() {
        super("motionblur", "Motion Blur", Category.VISUAL, false);
        addToggleKey();
        instance = this;
    }

    @Override
    public String description() {
        return "PolyBlur by Polyfrost (open source, GPL-3.0)";
    }

    @Override
    public void onDisable() {
        PolyBlur.release();
        worldDone = handStarted = false;
    }

    /** Right before the held item is drawn over the finished world. */
    public static void beforeHand() {
        MotionBlurModule m = instance;
        if (m == null || ScreenPass.shaderPack()) return;
        if (m.handOnly.value) {
            m.runHandOnly(true);
            return;
        }
        // Phosphor and Unity blur the item together with the world, afterwards
        if (m.type.value == PolyBlur.HYBRID || !m.blurHand.value) m.run(true);
    }

    /** Right after the held item is drawn, before the water, fire and in-a-block pictures that cover the screen. */
    public static void afterHand() {
        MotionBlurModule m = instance;
        if (m != null && m.handOnly.value && m.handStarted) m.runHandOnly(false);
    }

    /** Right after the world and the hand are drawn, before the HUD. */
    public static void afterWorld() {
        MotionBlurModule m = instance;
        if (m == null) return;
        m.handStarted = false;
        if (!m.handOnly.value) m.run(false);
    }

    private void runHandOnly(boolean beforeHand) {
        worldDone = handStarted = false;
        if (!enabled || failed || mc.theWorld == null) return;
        Framebuffer game = ScreenPass.target();
        if (game == null) return;
        try {
            look(HAND_ONLY + mode.value);
            if (beforeHand) PolyBlur.snapshotWorld(game);
            else PolyBlur.handOnly(game, mode.value, handStrength.value);
            handStarted = beforeHand;
            active(game);
        } catch (Throwable error) {
            fail(game, error);
        }
    }

    /** Starts the trail over when another kind of blur was picked. */
    private void look(int look) {
        if (look == lastLook) return;
        lastLook = look;
        PolyBlur.restart();
    }

    private void active(Framebuffer game) {
        if (logged) return;
        logged = true;
        ClientM.LOG.info("Motion blur is active ({}x{})", game.framebufferWidth, game.framebufferHeight);
    }

    private void fail(Framebuffer game, Throwable error) {
        failed = true;
        PolyBlur.release();
        game.bindFramebuffer(true);
        ClientM.LOG.warn("Motion blur switched off after an error", error);
    }

    private void run(boolean beforeHand) {
        if (!enabled || failed || mc.theWorld == null) return;
        Framebuffer game = ScreenPass.target();
        if (game == null) return;
        try {
            int t = type.value;
            look(t * 3 + mode.value);
            if (beforeHand || !worldDone) {
                if (t == PolyBlur.PHOSPHOR) PolyBlur.phosphor(game, mode.value, strength.value);
                else PolyBlur.unity(game, strength.value, samples.value);
                if (t == PolyBlur.UNITY && stillBlur.value) PolyBlur.phosphor(game, mode.value, stillStrength.value);
                if (beforeHand && t == PolyBlur.HYBRID) PolyBlur.snapshotWorld(game);
            } else if (t == PolyBlur.HYBRID) {
                PolyBlur.hand(game, mode.value, handStrength.value);
            }
            worldDone = beforeHand;
            active(game);
        } catch (Throwable error) {
            fail(game, error);
        }
    }
}
