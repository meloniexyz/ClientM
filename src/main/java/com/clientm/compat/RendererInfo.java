package com.clientm.compat;

import java.util.Locale;

import org.lwjgl.opengl.GL11;

/**
 * What the game is drawing with on this start, in words for the player: a short name and one sentence on what that
 * means. Shown on the title screen and in chat when a world is joined, so it is never a guess which renderer runs
 * (a renderer that could not start falls back to another one without the game looking any different).
 * <ul>
 * <li>1.7.10: ClientM's own Vulkan renderer, Angelica's Vulkan renderer (through SDL), or Angelica on OpenGL.</li>
 * <li>1.8.9: Minecraft's OpenGL renderer, or the same on Vulkan through Mesa's Zink.</li>
 * </ul>
 */
public final class RendererInfo {

    private static String[] found;

    private RendererInfo() {}

    /** Short name, like "Vulkan (ClientM)". */
    public static String name() {
        return get()[0];
    }

    /** One sentence on what that renderer is. */
    public static String explanation() {
        return get()[1];
    }

    private static String[] get() {
        if (found != null) return found;
        String[] now = detect();
        // Asked before the renderer was chosen: answer for now, and look again next time.
        if (now[2] != null) found = now;
        return now;
    }

    /** Name, explanation, and a non-null third entry once the answer is final. */
    private static String[] detect() {
        Object backend;
        try {
            // Angelica (1.7.10) draws through one of several backends; the one in use says what is running.
            backend = Class.forName("com.gtnewhorizons.angelica.glsm.backend.BackendManager")
                .getField("RENDER_BACKEND")
                .get(null);
        } catch (Throwable noAngelica) {
            return plainOpenGl();
        }
        if (backend == null) {
            return new String[] { "OpenGL (Angelica)", "The renderer has not started yet.", null };
        }
        String type = backend.getClass()
            .getName()
            .toLowerCase(Locale.ROOT);
        if (type.startsWith("com.clientm.vulkan")) {
            return new String[] { "Vulkan (ClientM)", "ClientM's own Vulkan renderer: the fastest one.", "" };
        }
        if (type.contains("sdlgpu")) {
            String driver = "";
            try {
                driver = String.valueOf(
                    backend.getClass()
                        .getMethod("getName")
                        .invoke(backend))
                    .toLowerCase(Locale.ROOT);
            } catch (Throwable ignored) {}
            String api = driver.contains("vulkan") ? "Vulkan"
                : driver.contains("d3d12") || driver.contains("direct3d") ? "Direct3D 12"
                    : driver.contains("metal") ? "Metal" : "SDL GPU";
            return new String[] { api + " (Angelica)",
                "Angelica's " + api + " renderer through SDL: works, but slower than ClientM's own Vulkan.", "" };
        }
        return new String[] { "OpenGL (Angelica)",
            "Angelica's OpenGL renderer: needed for shader packs, slower than ClientM's Vulkan.", "" };
    }

    /** No Angelica (1.8.9): Minecraft's own OpenGL drawing, on the graphics driver or on Mesa's Zink. */
    private static String[] plainOpenGl() {
        String renderer;
        try {
            renderer = String.valueOf(GL11.glGetString(GL11.GL_RENDERER));
        } catch (Throwable t) {
            return new String[] { "OpenGL", "Minecraft's normal OpenGL renderer.", null };
        }
        if (renderer.toLowerCase(Locale.ROOT)
            .contains("zink")) {
            return new String[] { "Vulkan (Zink)",
                "Minecraft's OpenGL drawing run on Vulkan by Mesa's Zink driver (experimental).", "" };
        }
        return new String[] { "OpenGL", "Minecraft's normal OpenGL renderer, on your graphics driver.", "" };
    }
}
