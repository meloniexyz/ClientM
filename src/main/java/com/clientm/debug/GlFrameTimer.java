package com.clientm.debug;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL33;

import com.clientm.ClientM;

/**
 * Development aid (CLIENTM_GL_TIMER=1, OpenGL only): CPU and graphics card time for each part of the frame. The parts
 * are Minecraft's own profiler sections plus the end of the frame. One frame in 16 is timed; averages are logged every
 * 200 timed frames, with each part's time not counting the parts inside it.
 */
public final class GlFrameTimer {

    public static final boolean ON = "1".equals(System.getenv("CLIENTM_GL_TIMER"));

    private static final int MAX = 200, SLOTS = 4, EVERY = 16;
    private static final int[][] queries = new int[SLOTS][];
    private static final String[][] labels = new String[SLOTS][MAX];
    private static final long[][] cpu = new long[SLOTS][MAX];
    private static final int[] counts = new int[SLOTS];
    private static final List<String> path = new ArrayList<>();
    private static final Map<String, double[]> totals = new HashMap<>();

    private static Thread game;
    private static long frame, timed;
    private static int slot = -1;

    private GlFrameTimer() {}

    /** At the very start of each game loop. */
    public static void frameStart() {
        game = Thread.currentThread();
        if (slot >= 0) stamp("end");
        slot = -1;
        path.clear();
        if (System.getProperty("clientm.benching") == null || frame++ % EVERY != 0) return;
        int s = (int) (frame / EVERY % SLOTS);
        if (queries[s] == null) {
            queries[s] = new int[MAX];
            for (int i = 0; i < MAX; i++) queries[s][i] = GL15.glGenQueries();
        }
        collect(s);
        slot = s;
        counts[s] = 0;
        stamp("loop");
    }

    public static void push(String name) {
        if (slot < 0 || Thread.currentThread() != game) return;
        path.add(name);
        stamp(join());
    }

    public static void pop() {
        if (slot < 0 || Thread.currentThread() != game) return;
        if (!path.isEmpty()) path.remove(path.size() - 1);
        stamp(join());
    }

    private static String join() {
        return path.isEmpty() ? "loop" : String.join(".", path);
    }

    private static void stamp(String label) {
        int i = counts[slot];
        if (i >= MAX) return;
        counts[slot] = i + 1;
        labels[slot][i] = label;
        cpu[slot][i] = System.nanoTime();
        GL33.glQueryCounter(queries[slot][i], GL33.GL_TIMESTAMP);
    }

    private static void collect(int s) {
        int n = counts[s];
        if (n < 2) return;
        // 48 frames later the results are always in; asking for one not ready would only wait for it.
        long last = GL33.glGetQueryObjectui64(queries[s][0], GL15.GL_QUERY_RESULT);
        for (int i = 0; i + 1 < n; i++) {
            long next = GL33.glGetQueryObjectui64(queries[s][i + 1], GL15.GL_QUERY_RESULT);
            double[] t = totals.computeIfAbsent(labels[s][i], k -> new double[2]);
            t[0] += (cpu[s][i + 1] - cpu[s][i]) / 1000.0;
            t[1] += (next - last) / 1000.0;
            last = next;
        }
        if (++timed % 200 != 0) return;
        StringBuilder sb = new StringBuilder("GL frame, microseconds (cpu / gpu):");
        double c = 0, g = 0;
        List<Map.Entry<String, double[]>> list = new ArrayList<>(totals.entrySet());
        list.sort((a, b) -> Double.compare(b.getValue()[0] + b.getValue()[1], a.getValue()[0] + a.getValue()[1]));
        for (Map.Entry<String, double[]> e : list) {
            c += e.getValue()[0];
            g += e.getValue()[1];
            sb.append(
                String.format("%n  %-60s %7.1f %7.1f", e.getKey(), e.getValue()[0] / timed, e.getValue()[1] / timed));
        }
        sb.append(String.format("%n  %-60s %7.1f %7.1f", "TOTAL", c / timed, g / timed));
        ClientM.LOG.info(sb.toString());
        totals.clear();
        timed = 0;
    }
}
