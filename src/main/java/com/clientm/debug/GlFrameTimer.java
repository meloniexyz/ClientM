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

    /** CLIENTM_SPIKES=ms: instead, logs where the CPU time of every frame longer than that went. */
    private static final float SPIKES = spikes();
    public static final boolean ON = "1".equals(System.getenv("CLIENTM_GL_TIMER")) || SPIKES > 0;

    private static float spikes() {
        String v = System.getenv("CLIENTM_SPIKES");
        return v == null ? 0 : Float.parseFloat(v);
    }

    private static final List<String> spikeLabels = new ArrayList<>();
    private static final List<Long> spikeTimes = new ArrayList<>();

    private static void spikeFrame() {
        long now = System.nanoTime();
        int n = spikeTimes.size();
        if (n > 0 && now - spikeTimes.get(0) > SPIKES * 1e6f) {
            Map<String, Double> parts = new HashMap<>();
            for (int i = 0; i < n; i++) {
                long end = i + 1 < n ? spikeTimes.get(i + 1) : now;
                parts.merge(spikeLabels.get(i), (end - spikeTimes.get(i)) / 1e6, Double::sum);
            }
            StringBuilder sb = new StringBuilder(String.format("Spike of %.1f ms:", (now - spikeTimes.get(0)) / 1e6));
            parts.entrySet()
                .stream()
                .sorted((a, b) -> Double.compare(b.getValue(), a.getValue()))
                .limit(5)
                .forEach(e -> sb.append(String.format(" %s %.1f,", e.getKey(), e.getValue())));
            ClientM.LOG.info(sb.toString());
        }
        spikeLabels.clear();
        spikeTimes.clear();
        if (System.getProperty("clientm.benching") != null) spikeStamp();
    }

    private static void spikeStamp() {
        spikeLabels.add(join());
        spikeTimes.add(System.nanoTime());
    }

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
        if (SPIKES > 0) {
            path.clear();
            spikeFrame();
            return;
        }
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
        if (Thread.currentThread() != game || slot < 0 && spikeTimes.isEmpty()) return;
        path.add(name);
        if (SPIKES > 0) spikeStamp();
        else stamp(join());
    }

    public static void pop() {
        if (Thread.currentThread() != game || slot < 0 && spikeTimes.isEmpty()) return;
        if (!path.isEmpty()) path.remove(path.size() - 1);
        if (SPIKES > 0) spikeStamp();
        else stamp(join());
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
