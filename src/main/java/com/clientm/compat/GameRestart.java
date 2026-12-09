package com.clientm.compat;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import net.minecraft.client.Minecraft;

import com.clientm.ClientM;

/**
 * Restarting the game from inside it, for settings that only take effect at start (the renderer). The game cannot
 * start itself again cleanly, but the ClientM launcher can: the game leaves a note and closes normally, and the
 * launcher, seeing the note when the game exits, starts it again with the same account and settings. The launcher
 * says it is there with the CLIENTM_LAUNCHER environment variable; without it (another launcher) there is no restart.
 */
public final class GameRestart {

    private GameRestart() {}

    /** Whether the launcher that started this game will start it again when asked. */
    public static boolean available() {
        return System.getenv("CLIENTM_LAUNCHER") != null;
    }

    /** Leaves the note for the launcher and closes the game the normal way (worlds are saved as on Quit). */
    public static void request() {
        if (!available()) return;
        try {
            File note = new File(Minecraft.getMinecraft().mcDataDir, "config/clientm-restart.txt");
            note.getParentFile()
                .mkdirs();
            Files.write(note.toPath(), "restart\n".getBytes(StandardCharsets.UTF_8));
        } catch (Throwable t) {
            ClientM.LOG.warn("Could not ask the launcher for a restart", t);
            return;
        }
        Minecraft.getMinecraft()
            .shutdown();
    }
}
