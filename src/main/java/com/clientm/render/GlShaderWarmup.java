package com.clientm.render;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.client.Minecraft;

import com.clientm.ClientM;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.ModContainer;

/**
 * Builds OpenGL shaders before they are needed. Angelica builds one the first time something is drawn in a new way (a
 * mob that flashes red, an enchanted sword), which stops the game for some milliseconds in the middle of play. The
 * ones built are noted down in config/clientm-shaders.txt, and the next time the game starts, they are built in the
 * main menu and on the loading screen, one per frame. CLIENTM_GL_SHADERS=0 turns it off.
 */
public final class GlShaderWarmup {

    private static final boolean OFF = "0".equals(System.getenv("CLIENTM_GL_SHADERS"));
    private static final boolean LOG = System.getenv("CLIENTM_SPIKES") != null;
    /** The game uses some 60; far more means something keeps making new ones. */
    private static final int MOST = 300;

    private static Set<String> known;
    private static final ArrayDeque<String> todo = new ArrayDeque<>();
    private static File file;
    private static Object cache;
    private static Method build;
    private static boolean failed, warming;
    private static long started;

    private GlShaderWarmup() {}

    /** Every frame; builds the next shader while there is no game to disturb. */
    public static void frame() {
        if (OFF || failed || known != null && todo.isEmpty()) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld != null && mc.thePlayer != null && mc.currentScreen == null || !GlFastFrame.openGl()) return;
        try {
            load();
            String next = todo.poll();
            if (next == null) return;
            String[] p = next.split(" ");
            long[] fragment = new long[4]; // Angelica's own array is this long too
            for (int i = 1; i < p.length; i++) fragment[i - 1] = Long.parseUnsignedLong(p[i], 16);
            warming = true;
            build.invoke(cache, Long.parseUnsignedLong(p[0], 16), fragment, p.length - 1);
            if (todo.isEmpty()) ClientM.LOG.info("Built the {} shaders of earlier sessions", known.size());
        } catch (Throwable t) {
            failed = true;
            ClientM.LOG.warn("Could not build shaders ahead", t);
        } finally {
            warming = false;
        }
    }

    private static void load() throws Exception {
        if (known != null) return;
        Set<String> all = Collections.synchronizedSet(new LinkedHashSet<>());
        Field f = Class.forName("com.gtnewhorizons.angelica.glsm.ffp.ShaderManager")
            .getDeclaredField("cache");
        f.setAccessible(true);
        cache = f.get(null);
        build = cache.getClass()
            .getMethod("getOrCreate", long.class, long[].class, int.class);
        // What the numbers mean may differ in another version of Angelica.
        ModContainer mod = Loader.instance()
            .getIndexedModList()
            .get("angelica");
        String version = "angelica " + (mod == null ? "?" : mod.getVersion());
        file = new File(Minecraft.getMinecraft().mcDataDir, "config/clientm-shaders.txt");
        List<String> lines = file.isFile() ? Files.readAllLines(file.toPath(), StandardCharsets.UTF_8)
            : Collections.<String>emptyList();
        if (!lines.isEmpty() && lines.get(0)
            .equals(version) && lines.size() <= MOST) {
            for (String line : lines) if (line.matches("[0-9a-f]+( [0-9a-f]+){1,4}")) all.add(line);
        } else {
            List<String> first = new ArrayList<>();
            first.add(version);
            file.getParentFile()
                .mkdirs();
            Files.write(file.toPath(), first, StandardCharsets.UTF_8);
        }
        todo.addAll(all);
        known = all;
    }

    /** Right before Angelica builds a shader. */
    public static void building(long vertex, long[] fragment, int fragmentLength) {
        started = System.nanoTime();
        if (OFF || failed || warming || known == null || known.size() >= MOST) return;
        StringBuilder sb = new StringBuilder(Long.toHexString(vertex));
        for (int i = 0; i < fragmentLength; i++) sb.append(' ')
            .append(Long.toHexString(fragment[i]));
        if (!known.add(sb.toString())) return;
        try {
            Files.write(
                file.toPath(),
                Collections.singletonList(sb.toString()),
                StandardCharsets.UTF_8,
                StandardOpenOption.APPEND);
        } catch (Exception e) {
            failed = true;
            ClientM.LOG.warn("Could not note down a shader", e);
        }
    }

    public static void built() {
        if (LOG) ClientM.LOG
            .info("Shader built in {} ms{}", (System.nanoTime() - started) / 100000 / 10.0, warming ? ", ahead" : "");
    }
}
