package com.clientm.vulkan;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import com.google.common.collect.ImmutableList;

import me.flashyreese.mods.reeses_sodium_options.client.gui.frame.tab.Tab;
import me.jellysquid.mods.sodium.client.gui.options.ActionOption;
import me.jellysquid.mods.sodium.client.gui.options.Option;
import me.jellysquid.mods.sodium.client.gui.options.OptionGroup;
import me.jellysquid.mods.sodium.client.gui.options.OptionImpl;
import me.jellysquid.mods.sodium.client.gui.options.OptionPage;
import me.jellysquid.mods.sodium.client.gui.options.control.CyclingControl;
import me.jellysquid.mods.sodium.client.gui.options.control.SliderControl;
import me.jellysquid.mods.sodium.client.gui.options.control.TickBoxControl;
import me.jellysquid.mods.sodium.client.gui.options.storage.AngelicaOptionsStorage;
import me.jellysquid.mods.sodium.client.gui.widgets.AbstractWidget;
import me.jellysquid.mods.sodium.client.util.Dim2i;

/**
 * MeClipse in the list of the video settings (Angelica's): "MeClipse" and its tabs below it. The settings are the ones
 * of ClientM's own menu (com.clientm.module.impl.MeClipseModule, reached by name because the main mod code cannot be
 * seen from here), so a change in one place shows in the other.
 */
public final class MeClipsePages {

    private static final String MODULE = "com.clientm.module.impl.MeClipseModule";

    /** Angelica's choice button wants an enum; MeClipse's choices have up to nine entries. */
    public enum Pick {
        A,
        B,
        C,
        D,
        E,
        F,
        G,
        H,
        I
    }

    private static final String FIRST = "MeClipse", SUB = "- ";
    /** The empty place in the list above MeClipse. */
    private static final Tab<?> GAP = new Tab<>("", dim -> null);

    private MeClipsePages() {}

    private static Field field(Class<?> c, String name) throws Exception {
        Field f = c.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    /** Before the list is made: an empty entry above MeClipse's first one (a search can leave some out). */
    @SuppressWarnings("unchecked")
    public static void addGap(Object builder) throws Exception {
        List<Tab<?>> tabs = (List<Tab<?>>) field(builder.getClass(), "functions").get(builder);
        for (int i = 0; i < tabs.size(); i++) {
            String title = tabs.get(i)
                .getTitle();
            if (!title.equals(FIRST) && !title.startsWith(SUB)) continue;
            if (i > 0 && tabs.get(i - 1) != GAP) tabs.add(i, GAP);
            return;
        }
    }

    /** After the list's buttons were made: the empty entry's button becomes a line on top of MeClipse's block. */
    @SuppressWarnings("unchecked")
    public static void drawGap(Object frame) throws Exception {
        int i = ((List<Tab<?>>) field(frame.getClass(), "tabs").get(frame)).indexOf(GAP);
        if (i < 0) return;
        List<AbstractWidget> buttons = (List<AbstractWidget>) field(
            frame.getClass()
                .getSuperclass(),
            "children").get(frame);
        AbstractWidget button = buttons.get(i);
        buttons.set(i, new BlockTop((Dim2i) field(button.getClass(), "dim").get(button)));
    }

    private static final class BlockTop extends AbstractWidget {

        private final Dim2i dim;

        BlockTop(Dim2i dim) {
            this.dim = dim;
        }

        @Override
        public void render(int mouseX, int mouseY, float delta) {
            drawRect(dim.getOriginX(), dim.getLimitY() - 2, dim.getLimitX(), dim.getLimitY(), 0xFFFF4D5E);
        }
    }

    /** Adds the pages to a video settings screen that was just made. */
    @SuppressWarnings("unchecked")
    public static void add(Object screen) throws Exception {
        Class<?> module = Class.forName(MODULE);
        if (module.getMethod("get")
            .invoke(null) == null) return;
        String[] tabs = (String[]) module.getField("TABS")
            .get(null);
        List<OptionPage> pages = (List<OptionPage>) field(screen.getClass(), "pages").get(screen);
        for (int i = 0; i < tabs.length; i++) {
            OptionGroup.Builder group = OptionGroup.createBuilder();
            List<Object[]> rows = (List<Object[]>) module.getMethod("rows", int.class)
                .invoke(null, i);
            for (Object[] row : rows) group.add(option(row));
            pages.add(new OptionPage(i == 0 ? FIRST : SUB + tabs[i], ImmutableList.of(group.build())));
        }
    }

    @SuppressWarnings("unchecked")
    private static Option<?> option(Object[] row) {
        String kind = (String) row[0], name = (String) row[1], tip = (String) row[2];
        IntSupplier get = (IntSupplier) row[3];
        IntConsumer set = (IntConsumer) row[4];
        Supplier<String> text = (Supplier<String>) row[8];
        switch (kind) {
            case "bool":
                return OptionImpl.createBuilder(boolean.class, new AngelicaOptionsStorage())
                    .setName(name)
                    .setTooltip(tip)
                    .setControl(TickBoxControl::new)
                    .setBinding((o, v) -> set.accept(v ? 1 : 0), o -> get.getAsInt() != 0)
                    .build();
            case "slider":
                return OptionImpl.createBuilder(int.class, new AngelicaOptionsStorage())
                    .setName(name)
                    .setTooltip(tip)
                    .setControl(o -> new SliderControl(o, (Integer) row[5], (Integer) row[6], 1, Integer::toString))
                    .setBinding((o, v) -> set.accept(v), o -> get.getAsInt())
                    .build();
            case "choice":
                String[] labels = (String[]) row[7];
                Pick[] picks = Arrays.copyOf(Pick.values(), labels.length);
                // Names are looked up by the value's place in the whole enum.
                String[] names = Arrays.copyOf(labels, Pick.values().length);
                Arrays.fill(names, labels.length, names.length, "");
                return OptionImpl.createBuilder(Pick.class, new AngelicaOptionsStorage())
                    .setName(name)
                    .setTooltip(tip)
                    .setControl(o -> new CyclingControl<>(o, Pick.class, picks, names))
                    .setBinding((o, v) -> set.accept(v.ordinal()), o -> Pick.values()[get.getAsInt()])
                    .build();
            case "info":
                return ActionOption.label(name, tip, text);
            default:
                return new ActionOption(name, tip, text, (Runnable) row[9], () -> true);
        }
    }
}
