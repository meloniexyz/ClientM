package com.clientm.render;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

import com.clientm.ClientM;

/**
 * Notices when OBS Studio is running, so "Make room for OBS" (Fast Frame Submit) can give it a share of the graphics
 * card. Looks every few seconds on a low-priority thread of its own; the game loop only reads a flag.
 *
 * Windows does not tell a normal game the path of programs run as administrator, which is how OBS is often run. Their
 * names come from tasklist, asked only when such a program has newly started.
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
    /** Programs whose path Java may not read, as of the last look, and those of them that are OBS. */
    private static final Set<Object> hidden = new HashSet<>();
    private static final Set<Object> hiddenObs = new HashSet<>();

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
        Method all = null, info = null, command = null, pid = null;
        try {
            Class<?> handle = Class.forName("java.lang.ProcessHandle");
            all = handle.getMethod("allProcesses");
            info = handle.getMethod("info");
            pid = handle.getMethod("pid");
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
                found = all != null ? viaProcessList(all, info, command, pid, windows) : !tasklist().isEmpty();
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
    private static boolean viaProcessList(Method all, Method info, Method command, Method pid, boolean windows)
        throws Exception {
        Set<Object> noPath = new HashSet<>();
        Iterator<?> it = ((java.util.stream.BaseStream<?, ?>) all.invoke(null)).iterator();
        while (it.hasNext()) {
            Object process = it.next();
            Optional<?> path = (Optional<?>) command.invoke(info.invoke(process));
            if (!path.isPresent()) noPath.add(pid.invoke(process));
            else if (isObs(
                path.get()
                    .toString()))
                return true;
        }
        if (!windows) return false;
        boolean asked = hidden.containsAll(noPath);
        hidden.clear();
        hidden.addAll(noPath);
        if (!asked) {
            hiddenObs.clear();
            hiddenObs.addAll(tasklist());
        }
        hiddenObs.retainAll(noPath);
        return !hiddenObs.isEmpty();
    }

    /** The process ids of OBS, from Windows' tasklist: it names programs run as administrator too. */
    private static Set<Object> tasklist() throws Exception {
        Process p = new ProcessBuilder("tasklist", "/FO", "CSV", "/NH").redirectErrorStream(true)
            .start();
        Set<Object> found = new HashSet<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
            for (String line; (line = r.readLine()) != null;) {
                // "obs64.exe","1234",...
                String[] cells = line.split("\"");
                if (cells.length > 3 && isObs(cells[1])) found.add(Long.valueOf(cells[3]));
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
