package com.clientm.render;

import java.io.File;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.launchwrapper.Launch;

import com.clientm.ClientM;

/**
 * Loads classes before they are needed. Java loads a class the first time it is used, and in a game with mods that
 * takes long, as every mod may change it first: the first mob in view was seen to stop the game for 40 ms. Which
 * classes a session needed is noted down in config/clientm-classes.txt; the next session loads them in the background
 * from the main menu on. CLIENTM_CLASSES=0 turns it off.
 */
public final class ClassWarmup {

    private static final boolean OFF = "0".equals(System.getenv("CLIENTM_CLASSES"));
    private static final int MOST = 4000;
    private static boolean started;

    private ClassWarmup() {}

    /** Every frame. */
    public static void frame() {
        if (started || OFF) return;
        started = true;
        File file = new File(Minecraft.getMinecraft().mcDataDir, "config/clientm-classes.txt");
        Thread t = new Thread(() -> {
            try {
                run(file);
            } catch (Throwable e) {
                ClientM.LOG.warn("Could not load classes ahead", e);
            }
        }, "ClientM class loading");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    private static void run(File file) throws Exception {
        Field f = Class.forName("net.minecraft.launchwrapper.LaunchClassLoader")
            .getDeclaredField("cachedClasses");
        f.setAccessible(true);
        Map<?, ?> loaded = (Map<?, ?>) f.get(Launch.classLoader);
        Set<String> before = new LinkedHashSet<>(names(loaded));

        Set<String> wanted = new LinkedHashSet<>();
        if (file.isFile()) wanted.addAll(Files.readAllLines(file.toPath(), StandardCharsets.UTF_8));
        long start = System.nanoTime();
        int n = 0;
        // What a mod update took out is gone from the list, too.
        Set<String> known = new LinkedHashSet<>();
        for (String name : wanted) {
            try {
                Class.forName(name, false, Launch.classLoader);
                known.add(name);
                if (!before.contains(name)) n++;
            } catch (Throwable t) {
                // Will be loaded, or fail, as it would have without this.
            }
        }
        if (n > 0) ClientM.LOG.info("Loaded {} classes ahead in {} ms", n, (System.nanoTime() - start) / 1000000);

        // What was loaded since the last look is noted down when the game closes, too.
        Runtime.getRuntime()
            .addShutdownHook(new Thread(() -> {
                try {
                    note(file, loaded, before, known);
                } catch (Throwable e) {
                    // The list from the last look stays.
                }
            }, "ClientM class list"));
        written = wanted.size();
        while (true) {
            Thread.sleep(15000);
            note(file, loaded, before, known);
        }
    }

    private static int written;

    /** Adds the classes loaded since the start to the list, and writes it if there are new ones. */
    private static synchronized void note(File file, Map<?, ?> loaded, Set<String> before, Set<String> known)
        throws Exception {
        for (String name : names(loaded))
            if (known.size() < MOST && !before.contains(name) && usable(name)) known.add(name);
        if (known.size() == written) return;
        file.getParentFile()
            .mkdirs();
        Files.write(file.toPath(), known, StandardCharsets.UTF_8);
        written = known.size();
    }

    private static List<String> names(Map<?, ?> loaded) {
        List<String> all = new ArrayList<>();
        for (Object name : loaded.keySet()) all.add((String) name);
        Collections.sort(all);
        return all;
    }

    /** Not the ones made up while the game runs. */
    private static boolean usable(String name) {
        return !name.contains("ASMEventHandler") && !name.contains("$$")
            && !name.contains(".mixin.")
            && !name.contains("synthetic")
            // Minecraft's own files have scrambled names outside a development environment, so they are not looked for.
            && (name.startsWith("net.minecraft.")
                || Launch.classLoader.getResource(name.replace('.', '/') + ".class") != null);
    }
}
