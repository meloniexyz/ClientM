package com.clientm.module.impl;

import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.util.MovementInput;

import com.clientm.module.Category;
import com.clientm.module.Module;
import com.clientm.setting.BoolSetting;
import com.clientm.setting.ChoiceSetting;

/**
 * Null Move (Snap Tap): what happens while two opposite movement keys are held, as keyboards with SOCD settings do it.
 * Minecraft adds both up, so you stand still until one is let go. With "Last input" the key pressed last wins at once,
 * and letting go of it gives the direction back to the key still held. "Neutral" is the standard SOCD answer: no
 * movement.
 *
 * Only the movement the game reads from the keys changes; no key is pressed or let go for you.
 */
public class NullMoveModule extends Module {

    private static NullMoveModule instance;

    /** How long after a hit (given or taken) still counts as fighting. */
    private static final long COMBAT_NS = 3_000_000_000L;

    private final ChoiceSetting mode = add(new ChoiceSetting("mode", "Priority mode", 0, "Last input", "Neutral"));
    private final BoolSetting strafe = add(new BoolSetting("strafe", "Strafe axis (A / D)", true));
    private final BoolSetting forward = add(new BoolSetting("forward", "Forward axis (W / S)", true));
    private final BoolSetting onlyCombat = add(new BoolSetting("onlyCombat", "Only in combat", false));
    private final BoolSetting pauseSneak = add(new BoolSetting("pauseSneak", "Pause while sneaking", false));

    // When each key was last pressed, as a running number
    private int presses, left, right, ahead, back;
    private long lastCombat = System.nanoTime() - COMBAT_NS;

    public NullMoveModule() {
        super("nullmove", "Null Move (Snap Tap)", Category.MOVEMENT, false);
        addToggleKey();
        instance = this;
    }

    @Override
    public String description() {
        return "Opposite keys: the newest one wins, no dead stop";
    }

    /** A key is about to change (every key and mouse button, in the order they were pressed). */
    public static void keyChanged(int code, boolean pressed) {
        NullMoveModule m = instance;
        if (m == null || !pressed || code == 0) return;
        GameSettings gs = m.mc.gameSettings;
        if (gs == null) return;
        // Repeats of a key that is already down are not new presses
        if (isNew(gs.keyBindLeft, code)) m.left = ++m.presses;
        if (isNew(gs.keyBindRight, code)) m.right = ++m.presses;
        if (isNew(gs.keyBindForward, code)) m.ahead = ++m.presses;
        if (isNew(gs.keyBindBack, code)) m.back = ++m.presses;
    }

    private static boolean isNew(KeyBinding k, int code) {
        return k.getKeyCode() == code && !k.getIsKeyPressed();
    }

    /** You hit something. */
    public static void attacked() {
        if (instance != null) instance.lastCombat = System.nanoTime();
    }

    @Override
    public void onTick() {
        if (mc.thePlayer != null && mc.thePlayer.hurtTime > 0) lastCombat = System.nanoTime();
    }

    /** Right after the game read the movement keys. */
    public static void apply(MovementInput input) {
        NullMoveModule m = instance;
        if (m == null || !m.enabled) return;
        if (m.pauseSneak.value && input.sneak) return;
        if (m.onlyCombat.value && System.nanoTime() - m.lastCombat > COMBAT_NS) return;
        GameSettings gs = m.mc.gameSettings;
        boolean last = m.mode.value == 0;
        float step = input.sneak ? 0.3f : 1f; // sneaking slows the input down
        if (m.strafe.value && gs.keyBindLeft.getIsKeyPressed() && gs.keyBindRight.getIsKeyPressed())
            input.moveStrafe = !last ? 0f : m.left > m.right ? step : -step;
        if (m.forward.value && gs.keyBindForward.getIsKeyPressed() && gs.keyBindBack.getIsKeyPressed())
            input.moveForward = !last ? 0f : m.ahead > m.back ? step : -step;
    }
}
