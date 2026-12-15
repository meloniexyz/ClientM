package com.clientm.module.impl;

import net.minecraft.entity.Entity;

import org.lwjgl.input.Keyboard;

import com.clientm.module.Category;
import com.clientm.module.Module;
import com.clientm.setting.BoolSetting;
import com.clientm.setting.ChoiceSetting;
import com.clientm.setting.KeySetting;

/**
 * Freelook: hold a key (Left Alt by default), or press the toggle key once, to look around yourself in third person
 * while your character keeps facing, aiming and walking the same way. The mouse turns only the camera: the player's own
 * rotation, and so everything sent to the server, stays as it was. Letting go goes back to the view you had.
 */
public class FreelookModule extends Module {

    private static FreelookModule instance;

    private final KeySetting hold = add(new KeySetting("hold", "Hold key", "Freelook", Keyboard.KEY_LMENU));
    private final KeySetting toggle = add(new KeySetting("toggle", "Toggle key", "Toggle Freelook", Keyboard.KEY_NONE));
    private final ChoiceSetting view = add(new ChoiceSetting("view", "Camera", 0, "Behind", "In front"));
    private final BoolSetting invertYaw = add(new BoolSetting("invertYaw", "Invert left / right", false));
    private final BoolSetting invertPitch = add(new BoolSetting("invertPitch", "Invert up / down", false));

    private boolean active, toggled;
    private int savedView;
    private float yaw, pitch;

    // The player's own rotation while the camera's stands in for it
    private Entity swapped;
    private int depth;
    private float ownYaw, ownPitch, ownPrevYaw, ownPrevPitch;

    public FreelookModule() {
        super("freelook", "Freelook", Category.VISUAL, true);
        instance = this;
    }

    @Override
    public String description() {
        return "Look around without turning: hold or toggle a key";
    }

    /** Once a frame, before the mouse is read: follows the key. */
    public static void frame() {
        FreelookModule m = instance;
        if (m != null) m.update();
    }

    private void update() {
        if (depth > 0) { // a frame that ended in an exception
            depth = 1;
            cameraEnd();
        }
        boolean possible = enabled && mc.thePlayer != null && mc.renderViewEntity == mc.thePlayer;
        if (toggle.key.isPressed()) toggled = !toggled;
        if (!possible) toggled = false;
        boolean want = toggled || possible && mc.currentScreen == null && hold.key.getIsKeyPressed();
        if (want != active) {
            active = want;
            if (want) {
                savedView = mc.gameSettings.thirdPersonView;
                yaw = mc.thePlayer.rotationYaw;
                pitch = mc.thePlayer.rotationPitch;
            } else {
                setView(savedView);
            }
        }
        if (active) setView(view.value + 1);
    }

    private void setView(int wanted) {
        if (mc.gameSettings.thirdPersonView == wanted) return;
        mc.gameSettings.thirdPersonView = wanted;
        // #if MC189
        // $$ if (mc.renderGlobal != null) mc.renderGlobal.setDisplayListEntitiesDirty();
        // #endif
    }

    /** The mouse is about to turn this entity. True when it turned the camera instead. */
    public static boolean turn(Entity entity, float dx, float dy) {
        FreelookModule m = instance;
        if (m == null || !m.active || entity != m.mc.thePlayer) return false;
        // The same steps as Minecraft's own turning
        m.yaw += dx * 0.15f * (m.invertYaw.value ? -1 : 1);
        m.pitch -= dy * 0.15f * (m.invertPitch.value ? -1 : 1);
        m.pitch = Math.max(-90f, Math.min(90f, m.pitch));
        return true;
    }

    /**
     * Around the few places where the game works out the camera from the player's rotation: the camera's rotation
     * stands in for it. Everything else (the player's model, what they aim at, what is sent) sees the real one.
     */
    public static void cameraStart() {
        FreelookModule m = instance;
        if (m == null || !m.active && m.depth == 0) return;
        if (m.depth++ > 0) return;
        Entity e = m.swapped = m.mc.thePlayer;
        if (e == null) return;
        m.ownYaw = e.rotationYaw;
        m.ownPitch = e.rotationPitch;
        m.ownPrevYaw = e.prevRotationYaw;
        m.ownPrevPitch = e.prevRotationPitch;
        e.rotationYaw = e.prevRotationYaw = m.yaw;
        e.rotationPitch = e.prevRotationPitch = m.pitch;
    }

    public static void cameraEnd() {
        FreelookModule m = instance;
        if (m == null || m.depth == 0 || --m.depth > 0) return;
        Entity e = m.swapped;
        m.swapped = null;
        if (e == null) return;
        e.rotationYaw = m.ownYaw;
        e.rotationPitch = m.ownPitch;
        e.prevRotationYaw = m.ownPrevYaw;
        e.prevRotationPitch = m.ownPrevPitch;
    }

    /** For the feature test tour: the hold key's code. */
    public static int keyCode() {
        return instance.hold.key.getKeyCode();
    }
}
