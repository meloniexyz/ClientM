package com.clientm.vulkan;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Locale;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.google.common.collect.ImmutableList;
import com.gtnewhorizons.angelica.config.AngelicaConfig;
import com.gtnewhorizons.angelica.config.RenderBackendChoice;
import com.gtnewhorizons.angelica.glsm.backend.BackendManager;

import me.jellysquid.mods.sodium.client.gui.options.ActionOption;
import me.jellysquid.mods.sodium.client.gui.options.Option;
import me.jellysquid.mods.sodium.client.gui.options.OptionFlag;
import me.jellysquid.mods.sodium.client.gui.options.OptionGroup;
import me.jellysquid.mods.sodium.client.gui.options.OptionImpl;
import me.jellysquid.mods.sodium.client.gui.options.OptionPage;
import me.jellysquid.mods.sodium.client.gui.options.control.CyclingControl;
import me.jellysquid.mods.sodium.client.gui.options.storage.AngelicaOptionsStorage;

/**
 * The Renderer page of the video settings (Angelica's), with ClientM's own renderer in it. Angelica's page has a
 * "Backend" switch that only knows its own two renderers (OpenGL and SDL GPU) and says nothing about ClientM's Vulkan
 * renderer, which runs in front of both: the page could read "OpenGL" while the game ran on ClientM's Vulkan. That
 * switch is replaced by one choice between all three, and the page says which one is running now.
 *
 * Called by name from MixinRendererOptionPages_ClientM. A renderer is set up when the game starts, so the choice is
 * for the next start: the same two places the launcher uses are written (config/clientm-renderer.txt and Angelica's
 * own setting).
 */
public final class RendererPage {

    /** The three renderers 1.7.10 can run on, in the order they are offered. */
    public enum Choice {

        CLIENTM_VULKAN("Vulkan (ClientM)"),
        ANGELICA_VULKAN("Vulkan (Angelica)"),
        OPENGL("OpenGL");

        final String label;

        Choice(String label) {
            this.label = label;
        }
    }

    private static final Logger LOG = LogManager.getLogger("ClientM/Vulkan");
    private static final File RENDERER = new File("config/clientm-renderer.txt");

    private static final String TOOLTIP = "What draws the game. "
        + "Vulkan (ClientM): ClientM's own Vulkan renderer, the fastest one. "
        + "Vulkan (Angelica): Angelica's renderer on Vulkan through SDL; experimental, and slower than ClientM's. "
        + "OpenGL: Angelica's OpenGL renderer; needed for shader packs. "
        + "A change takes effect after the game is restarted.";

    /** What is chosen for the next start; read from the settings once, then kept up to date here. */
    private static Choice chosen;

    private RendererPage() {}

    /** Angelica's Renderer page in, the same page with the three-way choice out. */
    public static Object wrap(Object original) {
        OptionPage page = (OptionPage) original;
        AngelicaOptionsStorage storage = new AngelicaOptionsStorage();
        Choice[] all = Choice.values();
        String[] labels = new String[all.length];
        for (int i = 0; i < all.length; i++) labels[i] = all[i].label;

        OptionGroup.Builder choices = OptionGroup.createBuilder()
            .add(
                OptionImpl.createBuilder(Choice.class, storage)
                    .setName("Renderer")
                    .setTooltip(TOOLTIP)
                    .setControl(o -> new CyclingControl<>(o, Choice.class, labels))
                    .setBinding((opts, value) -> choose(value), opts -> chosen())
                    .setFlags(OptionFlag.REQUIRES_GAME_RESTART)
                    .build());
        // The rest of Angelica's first group (SDL GPU driver, OpenGL version) stays; its Backend switch goes.
        ImmutableList<OptionGroup> groups = page.getGroups();
        if (!groups.isEmpty()) {
            ImmutableList<Option<?>> options = groups.get(0)
                .getOptions();
            for (int i = 1; i < options.size(); i++) choices.add(options.get(i));
        }

        OptionGroup status = OptionGroup.createBuilder()
            .add(ActionOption.label("Running now", explain(running()), () -> running().label))
            .add(
                ActionOption.label(
                    "Status",
                    "Whether the renderer chosen above is the one running. A different choice starts with the next "
                        + "game start.",
                    () -> chosen() == running() ? "Active" : "Restart the game to switch to " + chosen().label))
            .add(
                new ActionOption(
                    "Restart game",
                    "A renderer is set up when the game starts, so a change here needs a restart. Press Apply first, "
                        + "then click this: the game closes and the ClientM launcher opens it again by itself.",
                    () -> restartAvailable() ? "Click to restart now" : "Close the game and start it again",
                    RendererPage::restart,
                    RendererPage::restartAvailable))
            .build();
        return new OptionPage(page.getName(), ImmutableList.of(choices.build(), status));
    }

    // The restart lives in the main mod code (com.clientm.compat.GameRestart), which this code cannot see when it is
    // compiled: reached by name, like the main code reaches this class.
    private static boolean restartAvailable() {
        try {
            return (Boolean) Class.forName("com.clientm.compat.GameRestart")
                .getMethod("available")
                .invoke(null);
        } catch (Throwable t) {
            return false;
        }
    }

    private static void restart() {
        try {
            Class.forName("com.clientm.compat.GameRestart")
                .getMethod("request")
                .invoke(null);
        } catch (Throwable t) {
            LOG.warn("Could not restart the game", t);
        }
    }

    /** The renderer this start is really drawing with. */
    private static Choice running() {
        Object backend = BackendManager.RENDER_BACKEND;
        if (backend instanceof VulkanRenderBackend) return Choice.CLIENTM_VULKAN;
        return BackendManager.RENDER_BACKEND.isSDLGPU() ? Choice.ANGELICA_VULKAN : Choice.OPENGL;
    }

    private static String explain(Choice c) {
        switch (c) {
            case CLIENTM_VULKAN:
                return "ClientM's own Vulkan renderer: the fastest one.";
            case ANGELICA_VULKAN:
                return "Angelica's renderer on Vulkan through SDL: works, but slower than ClientM's own Vulkan.";
            default:
                return "Angelica's OpenGL renderer: needed for shader packs, slower than ClientM's Vulkan.";
        }
    }

    private static Choice chosen() {
        if (chosen == null) {
            String value = "";
            try {
                if (RENDERER.isFile())
                    value = new String(Files.readAllBytes(RENDERER.toPath()), StandardCharsets.UTF_8).trim()
                        .toLowerCase(Locale.ROOT);
            } catch (Throwable ignored) {}
            boolean openGl = value.startsWith("opengl") || value.equals("gl");
            // ClientM's Vulkan is the default, whatever happened on earlier starts: only this choice turns it off.
            if (!openGl) chosen = Choice.CLIENTM_VULKAN;
            else chosen = AngelicaConfig.sdlGpuConfigured() ? Choice.ANGELICA_VULKAN : Choice.OPENGL;
        }
        return chosen;
    }

    private static void choose(Choice value) {
        chosen = value;
        try {
            RENDERER.getParentFile()
                .mkdirs();
            String text = value == Choice.CLIENTM_VULKAN ? "vulkan\n" : "opengl\n";
            Files.write(RENDERER.toPath(), text.getBytes(StandardCharsets.UTF_8));
        } catch (Throwable t) {
            LOG.warn("Could not save the renderer choice", t);
        }
        // Angelica's own setting is what runs when ClientM's Vulkan is off (the page saves it).
        if (value == Choice.ANGELICA_VULKAN) AngelicaConfig.renderBackend = RenderBackendChoice.SDL_GPU;
        else if (value == Choice.OPENGL) AngelicaConfig.renderBackend = RenderBackendChoice.OPENGL;
    }
}
