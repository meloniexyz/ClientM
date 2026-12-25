package com.clientm.input;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import com.clientm.module.impl.HitFixModule;

/** Hit Fix v4. Feeds {@link HotkeyOrder} from the game's key bindings. Called by the mixins into KeyBinding and Minecraft. */
public final class Hotkeys {

    private static final HotkeyOrder ORDER = new HotkeyOrder();

    private Hotkeys() {}

    /** The game is about to count a press of this key (mouse buttons are their number minus 100). */
    public static void pressed(int keyCode) {
        GameSettings settings = Minecraft.getMinecraft().gameSettings;
        if (settings == null || keyCode == 0) return;
        long time = keyCode < 0 ? Mouse.getEventNanoseconds() : Keyboard.getEventNanoseconds();
        for (int kind = 0; kind <= HotkeyOrder.USE; kind++) {
            if (binding(settings, kind).getKeyCode() == keyCode) ORDER.pressed(kind, time);
        }
    }

    public static void clear() {
        ORDER.clear();
    }

    /** Stands in for key.isPressed() in the game tick. */
    public static boolean isPressed(KeyBinding key) {
        Minecraft mc = Minecraft.getMinecraft();
        if (!HitFixModule.pressOrder()) {
            ORDER.clear();
            return key.isPressed();
        }
        for (int kind = 0; kind <= HotkeyOrder.USE; kind++) {
            if (binding(mc.gameSettings, kind) != key) continue;
            // The tick asks for hotbar key 1 first, after it has read all input.
            if (kind == 0) plan(mc);
            return ORDER.take(kind);
        }
        return key.isPressed();
    }

    private static void plan(Minecraft mc) {
        int[] counts = new int[HotkeyOrder.USE + 1];
        for (int kind = 0; kind < counts.length; kind++) {
            KeyBinding key = binding(mc.gameSettings, kind);
            while (key.isPressed()) counts[kind]++;
        }
        ORDER.plan(counts, mc.thePlayer.inventory.currentItem, mc.thePlayer.isUsingItem());
    }

    private static KeyBinding binding(GameSettings settings, int kind) {
        if (kind == HotkeyOrder.ATTACK) return settings.keyBindAttack;
        if (kind == HotkeyOrder.USE) return settings.keyBindUseItem;
        return settings.keyBindsHotbar[kind];
    }
}
