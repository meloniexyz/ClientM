package com.clientm.vulkan;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Development aid (CLIENTM_VK_STATS): per-frame counts of the things that cost GPU time, logged every 2000 frames. */
final class Stats {

    static final boolean ON = System.getenv("CLIENTM_VK_STATS") != null;
    private static final Logger LOG = LogManager.getLogger("ClientM/Vulkan/Stats");
    /** Time spent inside VulkanRenderer.draw, and frame time, since the last per-frame line. */
    /**
     * CLIENTM_VK_STATS: time in each step of a draw (start, pipeline lookup, dynamic state, vertices, descriptors, draw
     * call, pipeline bind).
     */
    static final long[] partNs = new long[7];
    static final String[] PART = { "start", "pipeline", "dynamic", "vertices", "descriptors", "drawcall", "bind" };
    static long pipelineBinds;

    static long part(int k, long since) {
        long now = System.nanoTime();
        partNs[k] += now - since;
        return now;
    }

    static long drawNs, frameNs, frameEndNs, clearNs, endFrameNs, drainNs, handoffNs, submitNs, presentDoneNs,
        beginFrameNs;
    static volatile long handoffStart;
    static long begins, barriers, stagedWrites, bufferCopies, uploads, draws, clears, frames;
    /** Per frame, for explaining slow frames. */
    static long fPipelines, fImages, fBuffers, fStaged, fUploads, fFlushes, fFenceNs, fAcquireNs, fPresentNs, fSubmitNs;
    private static long lastFrameNs, spikes;
    /** Time spent in this frame creating pipelines and images. */
    static long fPipelineNs, fImageNs, fUploadFlushes, fCopies;
    static String fWhat = "";

    private Stats() {}

    // bucket 0: normal frames, 1: slow frames (over 1.5 ms), during a benchmark only
    private static final long[] n = new long[2];
    private static final double[][] sums = new double[2][11];
    private static boolean wasBenching;

    static void frame() {
        long now = System.nanoTime();
        double ms = lastFrameNs == 0 ? 0 : (now - lastFrameNs) / 1e6;
        if (lastFrameNs != 0) frameNs += now - lastFrameNs;
        lastFrameNs = now;
        boolean benching = System.getProperty("clientm.benching") != null;
        if (benching && ms > 0) {
            int b = ms > 1.5 ? 1 : 0;
            n[b]++;
            double[] v = { ms, fFenceNs / 1e6, fAcquireNs / 1e6, fSubmitNs / 1e6, fPresentNs / 1e6, fPipelines, fImages,
                fBuffers, fStaged, fUploads, fFlushes };
            for (int i = 0; i < v.length; i++) sums[b][i] += v[i];
            if (b == 1 && ms > 8 && spikes++ < 60) LOG.info(
                "spike {} ms: fence {} acquire {} submit {} present {} pipelines {} images {} buffers {} staged {} uploads {} flushes {}",
                String.format("%.1f", ms),
                v[1],
                v[2],
                v[3],
                v[4],
                fPipelines,
                fImages,
                fBuffers,
                fStaged,
                fUploads,
                fFlushes);
            if (b == 1 && ms > 8 && spikes <= 60) LOG.info(
                "  in it: pipeline creation {} ms, image creation {} ms, upload flushes {},{}",
                fPipelineNs / 1e6,
                fImageNs / 1e6,
                fUploadFlushes,
                fWhat);
        }
        if (wasBenching && !benching) {
            String[] names = { "frame ms", "fence ms", "acquire ms", "submit ms", "present ms", "pipelines", "images",
                "buffers", "staged writes", "uploads", "flushes" };
            for (int b = 0; b < 2; b++) {
                StringBuilder sb = new StringBuilder(b == 0 ? "normal frames " : "slow frames ").append(n[b])
                    .append(':');
                for (int i = 0; i < names.length; i++)
                    sb.append(String.format(" %s %.4f", names[i], n[b] == 0 ? 0 : sums[b][i] / n[b]));
                LOG.info(sb.toString());
            }
        }
        wasBenching = benching;
        fPipelines = fImages = fBuffers = fStaged = fUploads = fFlushes = fFenceNs = fAcquireNs = fPresentNs = fSubmitNs = 0;
        fPipelineNs = fImageNs = fUploadFlushes = 0;
        fWhat = "";
        if (++frames % 2000 != 0) return;
        double f = 2000.0;
        LOG.info(
            "per frame: rendering begins {}, barriers {}, staged buffer writes {}, buffer copies {}, texture uploads {}, draws {}, clears {}",
            begins / f,
            barriers / f,
            stagedWrites / f,
            bufferCopies / f,
            uploads / f,
            draws / f,
            clears / f);
        LOG.info(
            "per frame: {} ms, of which {} ms inside the Vulkan renderer's draw ({}%)",
            String.format("%.4f", frameNs / f / 1e6),
            String.format("%.4f", drawNs / f / 1e6),
            String.format("%.1f", frameNs == 0 ? 0 : 100.0 * drawNs / frameNs));
        LOG.info(
            "per frame: onFrameEnd {} us (device endFrame {} us: waiting for the present thread {} us, hand-off {} us), clear {} us (frame start {} us); present thread: submitted {} us and presented {} us after the hand-off",
            String.format("%.1f", frameEndNs / f / 1e3),
            String.format("%.1f", endFrameNs / f / 1e3),
            String.format("%.1f", drainNs / f / 1e3),
            String.format("%.1f", handoffNs / f / 1e3),
            String.format("%.1f", clearNs / f / 1e3),
            String.format("%.1f", beginFrameNs / f / 1e3),
            String.format("%.1f", submitNs / f / 1e3),
            String.format("%.1f", presentDoneNs / f / 1e3));
        frameEndNs = clearNs = endFrameNs = drainNs = handoffNs = submitNs = presentDoneNs = beginFrameNs = 0;
        StringBuilder parts = new StringBuilder("per frame, draw steps:");
        for (int i = 0; i < partNs.length; i++) {
            parts.append(' ')
                .append(PART[i])
                .append(' ')
                .append(String.format("%.1f", partNs[i] / f / 1e3))
                .append(" us");
            partNs[i] = 0;
        }
        parts.append(String.format(" | pipeline binds %.1f", pipelineBinds / f));
        pipelineBinds = 0;
        LOG.info(parts.toString());
        drawNs = frameNs = 0;
        begins = barriers = stagedWrites = bufferCopies = uploads = draws = clears = 0;
    }
}
