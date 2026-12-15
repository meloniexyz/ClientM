package com.clientm.setting;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;

import cpw.mods.fml.client.registry.ClientRegistry;

/**
 * A key that can be bound right in the mod's settings. It is an ordinary Minecraft key binding: it shows up in Controls
 * as well, and the game saves it with the other keys.
 */
public class KeySetting extends Setting {

    public final KeyBinding key;

    /** controlsName: how it is called in Controls, where the mod's name is not next to it. */
    public KeySetting(String id, String name, String controlsName, int defaultCode) {
        super(id, name);
        key = new KeyBinding(controlsName + " (ClientM)", defaultCode, "ClientM");
        ClientRegistry.registerKeyBinding(key);
    }

    /** The key's name, or "None". */
    public String label() {
        return key.getKeyCode() == 0 ? "None" : GameSettings.getKeyDisplayString(key.getKeyCode());
    }

    /** Binds a key (its code; a mouse button is its number minus 100; 0: no key) and saves it. */
    public void bind(int code) {
        Minecraft.getMinecraft().gameSettings.setOptionKeyBinding(key, code);
        KeyBinding.resetKeyBindingArrayAndHash();
    }
}
