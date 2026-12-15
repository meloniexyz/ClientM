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

/** Motion blur: PolyBlur by Polyfrost (see {@link PolyBlur}), with its settings and defaults. */
public class MotionBlurModule extends Module {

    private static MotionBlurModule instance;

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
        new IntSetting("handStrength", "Hand blur strength (Hybrid)", 5, 1, 10));
    private final BoolSetting stillBlur = add(new BoolSetting("stillBlur", "Still blur (Unity)", false));
    private final IntSetting stillStrength = add(
        new IntSetting("stillStrength", "Still blur strength (Unity)", 3, 1, 10));
    private final IntSetting samples = add(new IntSetting("samples", "Samples (Unity, Hybrid)", 16, 4, 32));
    private final BoolSetting blurHand = add(new BoolSetting("blurHand", "Blur hand (Phosphor, Unity)", true));

    private boolean failed, logged;
    /** The world was blurred before the hand was drawn. */
    private boolean worldDone;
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
        worldDone = false;
    }

    /** Right before the held item is drawn over the finished world. */
    public static void beforeHand() {
        MotionBlurModule m = instance;
        if (m == null || ScreenPass.shaderPack()) return;
        // Phosphor and Unity blur the item together with the world, afterwards
        if (m.type.value == PolyBlur.HYBRID || !m.blurHand.value) m.run(true);
    }

    /** Right after the world and the hand are drawn, before the HUD. */
    public static void afterWorld() {
        MotionBlurModule m = instance;
        if (m != null) m.run(false);
    }

    private void run(boolean beforeHand) {
        if (!enabled || failed || mc.theWorld == null) return;
        Framebuffer game = ScreenPass.target();
        if (game == null) return;
        try {
            int t = type.value;
            if (t * 3 + mode.value != lastLook) {
                lastLook = t * 3 + mode.value;
                PolyBlur.restart();
            }
            if (beforeHand || !worldDone) {
                if (t == PolyBlur.PHOSPHOR) PolyBlur.phosphor(game, mode.value, strength.value);
                else PolyBlur.unity(game, strength.value, samples.value);
                if (t == PolyBlur.UNITY && stillBlur.value) PolyBlur.phosphor(game, mode.value, stillStrength.value);
                if (beforeHand && t == PolyBlur.HYBRID) PolyBlur.snapshotWorld(game);
            } else if (t == PolyBlur.HYBRID) {
                PolyBlur.hand(game, mode.value, handStrength.value);
            }
            worldDone = beforeHand;
            if (!logged) {
                logged = true;
                ClientM.LOG.info("Motion blur is active ({}x{})", game.framebufferWidth, game.framebufferHeight);
            }
        } catch (Throwable error) {
            failed = true;
            PolyBlur.release();
            game.bindFramebuffer(true);
            ClientM.LOG.warn("Motion blur switched off after an error", error);
        }
    }
}
