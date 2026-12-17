package com.clientm.setting;

import org.lwjgl.input.Keyboard;

/** A number that is typed in (click it, type, Enter), for ranges too wide for a slider. */
public class NumberSetting extends IntSetting {

    /** The one being typed into, if any. */
    public static NumberSetting typing;
    private static String typed = "";

    public final String unit;

    public NumberSetting(String id, String name, int value, int min, int max, String unit) {
        super(id, name, value, min, max);
        this.unit = unit;
    }

    /** What the field shows. */
    public String label() {
        if (typing == this) return typed + ((System.currentTimeMillis() / 400) % 2 == 0 ? "_" : " ");
        return value + " " + unit;
    }

    public void startTyping() {
        typing = this;
        typed = "";
    }

    /** A key while typing. Returns true when typing is over (Enter or Esc). */
    public static boolean key(char c, int key) {
        if (key == Keyboard.KEY_BACK) {
            if (!typed.isEmpty()) typed = typed.substring(0, typed.length() - 1);
        } else if (key == Keyboard.KEY_ESCAPE) {
            typing = null;
            return true;
        } else if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) {
            finishTyping();
            return true;
        } else if (c >= '0' && c <= '9' && typed.length() < 6) {
            typed += c;
        }
        return false;
    }

    /** Takes the typed number over, kept inside the allowed range; nothing typed leaves the value as it was. */
    public static void finishTyping() {
        if (typing != null && !typed.isEmpty()) typing.set(Integer.parseInt(typed));
        typing = null;
    }
}
