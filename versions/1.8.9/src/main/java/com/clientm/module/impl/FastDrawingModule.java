package com.clientm.module.impl;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IReloadableResourceManager;

import com.clientm.module.Category;
import com.clientm.module.Module;
import com.clientm.render.ItemLists;
import com.clientm.render.OptiFine;
import com.clientm.render.TextLists;

/**
 * 1.8.9 sends every letter to the graphics driver on its own, and builds every item's shape again each time it is
 * drawn (three times for an enchanted one). With this on, both are kept on the graphics card and only asked for by
 * number. See {@link TextLists} and {@link ItemLists}.
 */
public class FastDrawingModule extends Module {

    private static FastDrawingModule instance;
    private boolean listening;

    public FastDrawingModule() {
        super("fastdrawing", "Fast Drawing", Category.PERFORMANCE, true);
        instance = this;
    }

    @Override
    public String description() {
        return "Text and items kept on the graphics card, not sent again every frame";
    }

    @Override
    public void onTick() {
        OptiFine.look();
        if (listening) return;
        listening = true;
        // Item models are made anew on a reload; the old ones must not be kept.
        ((IReloadableResourceManager) Minecraft.getMinecraft()
            .getResourceManager()).registerReloadListener(manager -> ItemLists.clear());
    }

    public static boolean on() {
        FastDrawingModule m = instance;
        return m != null && m.enabled;
    }
}
