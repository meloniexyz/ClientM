package com.clientm.module.impl;

import org.lwjgl.input.Keyboard;

import com.clientm.module.Category;
import com.clientm.module.Module;
import com.clientm.setting.BoolSetting;
import com.clientm.setting.IntSetting;
import com.clientm.setting.KeySetting;

/**
 * Hold a key (C by default), or press the toggle key once, to zoom in; the mouse wheel changes how far while zoomed.
 * Only the field of view changes, the same as OptiFine's zoom.
 */
public class ZoomModule extends Module {

    private static ZoomModule instance;

    // Called "Zoom" in Controls, as it always was: that is the name the game saves the player's key under
    private final KeySetting hold = add(new KeySetting("hold", "Hold key", "Zoom", Keyboard.KEY_C));
    private final KeySetting toggle = add(new KeySetting("toggle", "Toggle key", "Toggle Zoom", Keyboard.KEY_NONE));
    private final IntSetting factor = add(new IntSetting("factor", "Zoom", 4, 2, 12));
    private final BoolSetting scroll = add(new BoolSetting("scroll", "Mouse wheel changes the zoom", true));
    private final BoolSetting smooth = add(new BoolSetting("smooth", "Smooth camera while zoomed", true));

    private boolean zooming, toggled;
    private boolean savedSmooth;
    /** The zoom while zoomed in; the wheel changes it, and it starts from the setting again next time. */
    private float current;

    public ZoomModule() {
        super("zoom", "Zoom", Category.VISUAL, true);
        instance = this;
    }

    @Override
    public String description() {
        return "Hold or toggle a key to zoom; scroll to change how far";
    }

    /** Once a frame, before the mouse is read: follows the keys. */
    public static void frame() {
        ZoomModule m = instance;
        if (m != null) m.update();
    }

    private void update() {
        boolean possible = enabled && mc.thePlayer != null;
        if (toggle.key.isPressed()) toggled = !toggled;
        if (!possible) toggled = false;
        boolean want = toggled || possible && mc.currentScreen == null && hold.key.getIsKeyPressed();
        if (want == zooming) return;
        zooming = want;
        if (want) {
            current = factor.value;
            savedSmooth = mc.gameSettings.smoothCamera;
            if (smooth.value) mc.gameSettings.smoothCamera = true;
        } else {
            mc.gameSettings.smoothCamera = savedSmooth;
        }
    }

    /** Called with the field of view the game is about to use (MixinEntityRenderer_Zoom). */
    public static float fov(float fov) {
        ZoomModule m = instance;
        return m != null && m.zooming ? fov / m.current : fov;
    }

    /** For the feature test tour: the hold key's code. */
    public static int keyCode() {
        return instance == null ? 0 : instance.hold.key.getKeyCode();
    }

    /** Mouse wheel while zoomed: changes the zoom instead of the hotbar slot. True when it was used. */
    public static boolean wheel(int delta) {
        ZoomModule m = instance;
        if (m == null || !m.zooming || !m.scroll.value || delta == 0) return false;
        m.current = Math.max(1.5f, Math.min(30f, m.current * (delta > 0 ? 1.25f : 0.8f)));
        return true;
    }
}
