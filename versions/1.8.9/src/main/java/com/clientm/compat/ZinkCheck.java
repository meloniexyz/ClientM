package com.clientm.compat;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Locale;

import org.lwjgl.Sys;
import org.lwjgl.opengl.GL11;

import com.clientm.ClientM;

import net.minecraftforge.fml.common.FMLCommonHandler;

/**
 * 1.8.9 "Vulkan (experimental)": the launcher starts the game with Mesa's OpenGL-on-Vulkan driver (Zink) and sets
 * CLIENTM_ZINK. Where Zink cannot run (no Vulkan 1.2 graphics card or driver), Mesa quietly draws on the processor
 * instead, which is far too slow to play. That is caught here: a note is left for the launcher, which switches the
 * player back to OpenGL, and the game closes with a message.
 */
public final class ZinkCheck {

    private ZinkCheck() {}

    public static void run(File gameDir) {
        if (System.getenv("CLIENTM_ZINK") == null) return;
        String renderer = String.valueOf(GL11.glGetString(GL11.GL_RENDERER));
        if (renderer.toLowerCase(Locale.ROOT).contains("zink")) {
            ClientM.LOG.info("Vulkan (experimental) is running: {}", renderer);
            return;
        }
        ClientM.LOG.warn("Vulkan (experimental) did not start; OpenGL renderer is '{}'. Switching back to OpenGL.", renderer);
        try {
            File note = new File(gameDir, "config/clientm-zink-failed.txt");
            note.getParentFile().mkdirs();
            Files.write(note.toPath(), (renderer + "\n").getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            ClientM.LOG.warn("Could not leave the note for the launcher", e);
        }
        Sys.alert(
            "ClientM",
            "Vulkan (experimental) does not run on this PC, so ClientM switched back to OpenGL.\n"
                + "Press Play again to start with OpenGL.");
        FMLCommonHandler.instance().exitJava(0, false);
    }
}
