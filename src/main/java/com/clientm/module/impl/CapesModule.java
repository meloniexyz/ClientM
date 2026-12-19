package com.clientm.module.impl;

import net.minecraft.util.ResourceLocation;

import com.clientm.module.Category;
import com.clientm.module.Module;
import com.clientm.render.Capes;
import com.clientm.setting.ActionSetting;
import com.clientm.setting.BoolSetting;
import com.clientm.setting.ChoiceSetting;

/** Which capes are shown: Minecraft's own, OptiFine's (see {@link Capes}), both or none. Off: as in vanilla. */
public class CapesModule extends Module {

    private static CapesModule instance;

    private final BoolSetting normal = add(new BoolSetting("normal", "Normal capes", true));
    private final BoolSetting optifine = add(new BoolSetting("optifine", "OptiFine capes", true));
    private final ChoiceSetting first = add(
        new ChoiceSetting("first", "If a player has both", 0, "OptiFine", "Normal"));

    public CapesModule() {
        super("capes", "Capes", Category.VISUAL, true);
        instance = this;
        add(new ActionSetting("editor", "OptiFine cape editor", "Open", Capes::openEditor));
        add(new ActionSetting("reload", "Load OptiFine capes again", "Reload", Capes::reload));
    }

    @Override
    public String description() {
        return "Normal and OptiFine capes, and the cape editor";
    }

    /** The cape to draw on this player, or null. own: the cape the game has for them. */
    public static ResourceLocation choose(String player, ResourceLocation own) {
        CapesModule m = instance;
        if (m == null || !m.enabled) return own;
        if (!m.normal.value) own = null;
        if (!m.optifine.value || own != null && m.first.value == 1) return own;
        ResourceLocation of = Capes.optifine(player);
        return of != null ? of : own;
    }

    /**
     * The same with OptiFine itself installed, which has already loaded its capes.
     *
     * @param shown the cape OptiFine would draw (null: none, or capes are off in its settings)
     * @param own   the cape the game has for the player
     */
    public static ResourceLocation chooseWithOptiFine(ResourceLocation shown, ResourceLocation own) {
        CapesModule m = instance;
        if (m == null || !m.enabled || shown == null) return shown;
        ResourceLocation of = m.optifine.value && shown.getResourcePath()
            .startsWith("capeof/") ? shown : null;
        if (!m.normal.value) own = null;
        return of == null || own != null && m.first.value == 1 ? own : of;
    }
}
