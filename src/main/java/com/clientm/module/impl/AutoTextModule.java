package com.clientm.module.impl;

import net.minecraft.util.MathHelper;
import net.minecraftforge.client.ClientCommandHandler;

import com.clientm.module.Category;
import com.clientm.module.Module;
import com.clientm.setting.KeySetting;
import com.clientm.setting.TextFieldSetting;

/**
 * Auto Text Hotkey: a key sends a message or a command. Each press sends exactly one message, as if it had been typed
 * into the chat; holding the key does not repeat it.
 */
public class AutoTextModule extends Module {

    private static final int SLOTS = 8;
    /** The longest message a server takes; a longer one gets the player kicked. */
    private static final int MAX_LENGTH = 100;

    private final TextFieldSetting[] texts = new TextFieldSetting[SLOTS];
    private final KeySetting[] keys = new KeySetting[SLOTS];

    public AutoTextModule() {
        super("autotext", "Auto Text Hotkey", Category.HCF, true);
        for (int i = 0; i < SLOTS; i++) {
            int n = i + 1;
            texts[i] = add(new TextFieldSetting("text" + n, "Message " + n, "", MAX_LENGTH));
            keys[i] = add(new KeySetting("key" + n, "Key " + n, "Auto Text " + n, 0));
        }
    }

    @Override
    public String description() {
        return "Keys that send a message or command ({x} {y} {z} {hp} work)";
    }

    @Override
    public void onTick() {
        for (int i = 0; i < SLOTS; i++) {
            boolean pressed = false;
            while (keys[i].key.isPressed()) pressed = true;
            if (pressed && mc.currentScreen == null) send(texts[i].value.trim());
        }
    }

    private void send(String text) {
        if (text.isEmpty()) return;
        text = text.replace("{x}", "" + MathHelper.floor_double(mc.thePlayer.posX))
            .replace("{y}", "" + MathHelper.floor_double(mc.thePlayer.boundingBox.minY))
            .replace("{z}", "" + MathHelper.floor_double(mc.thePlayer.posZ))
            .replace("{hp}", "" + MathHelper.ceiling_float_int(mc.thePlayer.getHealth()));
        if (text.length() > MAX_LENGTH) text = text.substring(0, MAX_LENGTH);
        // Commands of client mods first, as the chat screen does
        if (ClientCommandHandler.instance.executeCommand(mc.thePlayer, text) != 0) return;
        mc.thePlayer.sendChatMessage(text);
    }
}
