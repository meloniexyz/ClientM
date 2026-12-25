package com.clientm.module.impl;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;

import com.clientm.module.Category;
import com.clientm.module.Module;
import com.clientm.setting.BoolSetting;

/**
 * Nametag options: your own nametag in third person, which vanilla leaves out, and the lines servers with Lunar
 * Client's plugin add to a nametag, such as the faction (see {@link com.clientm.render.NametagLines}).
 */
public class NametagsModule extends Module {

    private static NametagsModule instance;

    private final BoolSetting own = add(new BoolSetting("own", "Show own nametag", true));
    private final BoolSetting server = add(new BoolSetting("serverlines", "Show faction from server", true));

    /** True while the world's entities are drawn: the player shown in the inventory gets no nametag. */
    public static boolean drawingWorld;

    public NametagsModule() {
        super("nametags", "Nametags", Category.VISUAL, true);
        instance = this;
    }

    @Override
    public String description() {
        return "Factions over names, and your own nametag in F5";
    }

    /** Whether nametags take the lines the server sends for them. */
    public static boolean serverLines() {
        NametagsModule m = instance;
        return m != null && m.enabled && m.server.value;
    }

    /** Whether this is the player themself and their nametag should show now (vanilla's other rules still hold). */
    public static boolean showOwn(Entity entity) {
        NametagsModule m = instance;
        return m != null && m.enabled
            && m.own.value
            && drawingWorld
            && entity == mc.thePlayer
            && mc.gameSettings.thirdPersonView != 0
            && Minecraft.isGuiEnabled()
            && !entity.isInvisibleToPlayer(mc.thePlayer)
            && entity.riddenByEntity == null;
    }

    /**
     * Looking at yourself from the front, vanilla tilts nametags the wrong way when the camera looks up or down. It is
     * hard to miss with a nametag of your own in the middle of the picture.
     */
    public static boolean flipTilt() {
        NametagsModule m = instance;
        return m != null && m.enabled && mc.gameSettings.thirdPersonView == 2;
    }
}
