package com.clientm.render;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.util.Iterator;
import java.util.Locale;
import java.util.Optional;

import com.clientm.ClientM;

/**
 * Notices when OBS Studio is running, so "Make room for OBS" (Fast Frame Submit) can give it a share of the graphics
 * card. Looks every few seconds on a low-priority thread of its own; the game loop only reads a flag.
 *
 * CLIENTM_OBS=1 acts as if OBS were always running (for testing), CLIENTM_OBS=0 as if never.
 */
public final class ObsWatch {

    private static final String FORCE = System.getenv("CLIENTM_OBS");
    /** How often to look: listing the processes takes a few milliseconds, off the game thread. */
    private static final long INTERVAL_MS = 3000L;
    /** Without Java 9's process list, asking Windows' tasklist costs more: look less often. */
    private static final long FALLBACK_INTERVAL_MS = 5000L;

    private static volatile boolean running;
    private static boolean started;

    private ObsWatch() {}

    /** Whether OBS Studio was running when last looked. Starts the watching thread on first use. */
    public static boolean running() {
        if ("1".equals(FORCE)) return true;
        if ("0".equals(FORCE)) return false;
        if (!started) start();
        return running;
    }

    private static synchronized void start() {
        if (started) return;
        started = true;
        Thread t = new Thread(ObsWatch::loop, "ClientM OBS watch");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    private static void loop() {
        Method all = null, info = null, command = null;
        try {
            Class<?> handle = Class.forName("java.lang.ProcessHandle");
            all = handle.getMethod("allProcesses");
            info = handle.getMethod("info");
            command = Class.forName("java.lang.ProcessHandle$Info")
                .getMethod("command");
        } catch (Throwable t) {
            // Java 8: tasklist below (Windows only).
        }
        boolean windows = System.getProperty("os.name", "")
            .startsWith("Windows");
        if (all == null && !windows) {
            ClientM.LOG.info("OBS detection is not available here");
            return;
        }
        while (true) {
            boolean found;
            try {
                found = all != null ? viaProcessList(all, info, command) : viaTasklist();
            } catch (Throwable t) {
                ClientM.LOG.info("OBS detection stopped: {}", t.toString());
                running = false;
                return;
            }
            if (found != running) {
                running = found;
                ClientM.LOG.info(found ? "OBS is running" : "OBS is no longer running");
            }
            try {
                Thread.sleep(all != null ? INTERVAL_MS : FALLBACK_INTERVAL_MS);
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    /** Java 9 and newer, reached by name because the mod is compiled for Java 8. */
    private static boolean viaProcessList(Method all, Method info, Method command) throws Exception {
        Iterator<?> it = ((java.util.stream.BaseStream<?, ?>) all.invoke(null)).iterator();
        while (it.hasNext()) {
            Optional<?> path = (Optional<?>) command.invoke(info.invoke(it.next()));
            if (path.isPresent() && isObs(
                path.get()
                    .toString()))
                return true;
        }
        return false;
    }

    private static boolean viaTasklist() throws Exception {
        Process p = new ProcessBuilder("tasklist", "/FO", "CSV", "/NH").redirectErrorStream(true)
            .start();
        boolean found = false;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
            for (String line; (line = r.readLine()) != null;) {
                // "obs64.exe","1234",...
                int end = line.indexOf('"', 1);
                if (line.startsWith("\"") && end > 1 && isObs(line.substring(1, end))) found = true;
            }
        }
        p.waitFor();
        return found;
    }

    /** OBS Studio's program: obs64.exe (obs32.exe, obs.exe on older or other builds; obs on Linux). */
    static boolean isObs(String path) {
        int slash = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
        String name = path.substring(slash + 1)
            .toLowerCase(Locale.ROOT);
        return name.equals("obs64.exe") || name.equals("obs32.exe") || name.equals("obs.exe") || name.equals("obs");
    }
}
