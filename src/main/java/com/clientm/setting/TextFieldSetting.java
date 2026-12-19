package com.clientm.setting;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.ChatAllowedCharacters;

import org.lwjgl.input.Keyboard;

/** A text typed in the menu (click it, type, Enter), saved like any {@link TextSetting}. */
public class TextFieldSetting extends TextSetting {

    /** The one being typed into, if any. */
    public static TextFieldSetting typing;

    public final int maxLength;

    public TextFieldSetting(String id, String name, String value, int maxLength) {
        super(id, name, value);
        this.maxLength = maxLength;
    }

    /** A key while typing. Enter and Esc end it; what was typed stays. */
    public static void key(char c, int key) {
        TextFieldSetting t = typing;
        if (key == Keyboard.KEY_ESCAPE || key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) {
            typing = null;
        } else if (key == Keyboard.KEY_BACK) {
            if (!t.value.isEmpty()) t.value = t.value.substring(0, t.value.length() - 1);
        } else if (key == Keyboard.KEY_V && GuiScreen.isCtrlKeyDown()) {
            for (char p : GuiScreen.getClipboardString()
                .toCharArray()) t.add(p);
        } else {
            t.add(c);
        }
    }

    private void add(char c) {
        if (ChatAllowedCharacters.isAllowedCharacter(c) && value.length() < maxLength) value += c;
    }
}
