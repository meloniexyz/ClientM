package com.clientm.module.impl;

import com.clientm.input.RawMouse;
import com.clientm.module.Category;
import com.clientm.module.Module;

/** Raw Mouse Input, 1.8.9 only: on 1.7.10 lwjgl3ify already reads the mouse this way. See RawMouse. */
public class RawMouseModule extends Module {

    private static RawMouseModule instance;

    private final RawMouse mouse = new RawMouse();
    private boolean running;

    public RawMouseModule() {
        super("rawmouse", "Raw Mouse Input", Category.MOVEMENT, false);
        instance = this;
    }

    @Override
    public String description() {
        return "Aim without the system's mouse acceleration";
    }

    @Override
    public void onDisable() {
        running = false;
        mouse.stop();
    }

    /** The raw movement to use instead of the game's, or null. Called for every frame's movement. */
    public static RawMouse read(int normalX, int normalY) {
        RawMouseModule m = instance;
        if (m == null || !m.enabled) return null;
        if (!m.running) {
            m.running = true;
            m.mouse.start();
        }
        return m.mouse.read(normalX, normalY) ? m.mouse : null;
    }
}
