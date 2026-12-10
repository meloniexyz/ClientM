package com.clientm.vulkan;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.google.common.collect.ImmutableList;

import me.jellysquid.mods.sodium.client.gui.options.OptionGroup;
import me.jellysquid.mods.sodium.client.gui.options.OptionImpact;
import me.jellysquid.mods.sodium.client.gui.options.OptionImpl;
import me.jellysquid.mods.sodium.client.gui.options.OptionPage;
import me.jellysquid.mods.sodium.client.gui.options.control.SliderControl;
import me.jellysquid.mods.sodium.client.gui.options.storage.AngelicaOptionsStorage;

/**
 * Adds a "Render Scale" slider to the Performance page of the video settings (Angelica's). It is the same setting as
 * the Render Scale module in ClientM's own menu (com.clientm.module.impl.RenderScaleModule, reached by name because
 * the main mod code is compiled without Angelica).
 */
public final class RenderScalePage {

    private static final Logger LOG = LogManager.getLogger("ClientM/Vulkan");
    private static final String MODULE = "com.clientm.module.impl.RenderScaleModule";

    private static final String TOOLTIP = "Draws the world at this share of the screen's resolution and stretches it "
        + "to fit; the HUD, chat and menus stay sharp. Lower is faster and blurrier. 100% is the normal picture, "
        + "0% is a single pixel.";

    private RenderScalePage() {}

    /** Angelica's Performance page in, the same page with the slider added as its first group out. */
    public static Object wrap(Object original) {
        OptionPage page = (OptionPage) original;
        OptionGroup group = OptionGroup.createBuilder()
            .add(
                OptionImpl.createBuilder(int.class, new AngelicaOptionsStorage())
                    .setName("Render Scale")
                    .setTooltip(TOOLTIP)
                    .setControl(o -> new SliderControl(o, 0, 100, 1, v -> v + "%"))
                    .setImpact(OptionImpact.HIGH)
                    .setBinding((opts, value) -> set(value), opts -> get())
                    .build())
            .build();
        ImmutableList.Builder<OptionGroup> groups = ImmutableList.builder();
        groups.add(group);
        groups.addAll(page.getGroups());
        return new OptionPage(page.getName(), groups.build());
    }

    private static int get() {
        try {
            return (Integer) Class.forName(MODULE)
                .getMethod("getPercent")
                .invoke(null);
        } catch (Throwable t) {
            return 100;
        }
    }

    private static void set(int value) {
        try {
            Class.forName(MODULE)
                .getMethod("setPercent", int.class)
                .invoke(null, value);
        } catch (Throwable t) {
            LOG.warn("Could not set the render scale", t);
        }
    }
}
