package com.clientm.vulkan;

import static org.lwjgl.system.MemoryStack.stackPush;
import static org.lwjgl.vulkan.VK10.*;

import java.nio.LongBuffer;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.vulkan.VkBufferCreateInfo;
import org.lwjgl.vulkan.VkBufferImageCopy;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkMemoryAllocateInfo;
import org.lwjgl.vulkan.VkMemoryRequirements;

/**
 * Angelica's HUD caching draws the HUD into an image a few times a second and pastes that image over the screen on
 * every frame. The paste covered the whole screen, although the HUD (hotbar, crosshair, a few texts) covers a small
 * part of it: about 28 us of graphics card time at 1080p on a GTX 1660 SUPER, which made caching slower than no
 * caching once the graphics card was the limit.
 *
 * Here the paste only covers the parts of the screen that have HUD in them. Whenever the HUD image has been drawn
 * again, it is copied to CPU memory once, and a background thread finds which 32x32 tiles have any pixel that is not
 * fully transparent; those tiles, merged into rectangles, are what gets pasted. Until that is known (a few frames
 * after each HUD refresh) the paste covers the whole screen as before, so nothing is ever left out.
 * CLIENTM_HUD_PASTE=0 turns this off.
 */
@me.eigenraven.lwjgl3ify.api.Lwjgl3Aware
final class HudPaste {

    private static final Logger LOG = LogManager.getLogger("ClientM/Vulkan");
    static final boolean OFF = "0".equals(System.getenv("CLIENTM_HUD_PASTE"));
    private static final int TILE = 32;

    private final VulkanDevice dev;
    private final VulkanRenderer renderer;

    /** The HUD image the last paste read, and the write count its rectangles belong to. */
    private VulkanImage hud;
    private int rectsWrites = -1;
    /** Rectangles in texture coordinates (x0, y0, x1, y1 each), or null for "the whole screen". */
    private float[] rects;
    private int rectCount;

    /** The copy for CPU reading: in flight from {@link #copyFrame}, then scanned, then free again. */
    private long buffer, memory, address, bufferSize;
    private boolean copying;
    private long copyFrame;
    private int copyWrites;
    private VulkanImage copyImage;
    private volatile float[] scanned;
    private volatile boolean scanning;
    private boolean failed;
    /** The HUD image to copy at the end of this frame (see {@link #frameEnd}). */
    private VulkanImage pendingCopy;
    private int rectLogs;

    private final java.util.concurrent.ExecutorService scanner = java.util.concurrent.Executors
        .newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "ClientM HUD scan");
            t.setDaemon(true);
            return t;
        });

    HudPaste(VulkanDevice dev, VulkanRenderer renderer) {
        this.dev = dev;
        this.renderer = renderer;
    }

    /**
     * Called for the HUD composite's draw (3 vertices, one full-screen triangle) before rendering begins. Sets the
     * program's rectangle uniforms and returns how many vertices to draw: 3 for the whole screen, 6 per rectangle,
     * or 0 when the HUD is empty.
     */
    int vertices(VulkanShaders.GLProgram p, VulkanImage image) {
        if (OFF || failed || image == null || image.depth || !alphaLast(image.format)) return full(p);
        if (image != hud) {
            hud = image;
            rectsWrites = -1;
        }
        collect();
        if (image.writes != rectsWrites) {
            if (!copying && !scanning) pendingCopy = image;
            return full(p);
        }
        if (rects == null) return full(p);
        VulkanShaders.Uniform count = p.uniforms.get(VulkanShaders.RECT_COUNT);
        VulkanShaders.Uniform list = p.uniforms.get(VulkanShaders.RECTS);
        if (rectCount > 0) VulkanShaders.write(p, list.location, rects, null, rectCount, 4, 1);
        VulkanShaders.write(p, count.location, null, new int[] { rectCount }, 1, 1, 1);
        return rectCount * 6;
    }

    private int full(VulkanShaders.GLProgram p) {
        VulkanShaders.Uniform count = p.uniforms.get(VulkanShaders.RECT_COUNT);
        if (count != null) VulkanShaders.write(p, count.location, null, new int[] { 0 }, 1, 1, 1);
        return 3;
    }

    private static boolean alphaLast(int format) {
        return format == VK_FORMAT_R8G8B8A8_UNORM || format == VK_FORMAT_B8G8R8A8_UNORM
            || format == VK_FORMAT_R8G8B8A8_SRGB
            || format == VK_FORMAT_B8G8R8A8_SRGB;
    }

    /** Takes a finished copy to the scanner, and a finished scan's rectangles into use. */
    private void collect() {
        if (copying && dev.currentFrame() > copyFrame + VulkanDevice.FRAMES_IN_FLIGHT) {
            copying = false;
            scanning = true;
            final long at = address;
            final int w = copyImage.width, h = copyImage.height;
            final boolean topDown = copyImage.topDown;
            scanner.execute(() -> {
                try {
                    scanned = scan(at, w, h, topDown);
                } catch (Throwable t) {
                    LOG.warn("Scanning the HUD failed", t);
                    scanned = null;
                } finally {
                    scanning = false;
                }
            });
            return;
        }
        if (!copying && !scanning && copyImage != null) {
            rects = scanned;
            rectCount = rects == null ? 0 : rects.length / 4;
            if (Stats.ON && rectLogs++ < 5) LOG.info(
                "HUD paste: {} rectangles{}",
                rects == null ? "too many" : rectCount,
                rects == null ? ", whole screen" : " " + java.util.Arrays.toString(rects));
            rectsWrites = copyImage == hud ? copyWrites : -1;
            copyImage = null;
        }
    }

    /**
     * Called at the end of each frame, outside any drawing: records the copy asked for during the frame. Copying here
     * rather than at the paste keeps the frame's drawing in one pass.
     */
    void frameEnd() {
        VulkanImage image = pendingCopy;
        pendingCopy = null;
        if (image != null && !copying && !scanning && image == hud) startCopy(image);
    }

    private void startCopy(VulkanImage image) {
        long size = (long) image.width * image.height * 4;
        try {
            if (size != bufferSize) allocate(size);
        } catch (Throwable t) {
            LOG.warn("No CPU-readable memory for the HUD copy; the HUD is pasted over the whole screen", t);
            failed = true;
            return;
        }
        renderer.endRendering();
        VkCommandBuffer cmd = dev.cmd();
        Barriers.full(cmd);
        try (MemoryStack stack = stackPush()) {
            VkBufferImageCopy.Buffer region = VkBufferImageCopy.calloc(1, stack);
            region.get(0)
                .imageSubresource(
                    s -> s.aspectMask(VK_IMAGE_ASPECT_COLOR_BIT)
                        .layerCount(1));
            region.get(0)
                .imageExtent()
                .set(image.width, image.height, 1);
            vkCmdCopyImageToBuffer(cmd, image.image, VK_IMAGE_LAYOUT_GENERAL, buffer, region);
        }
        Barriers.full(cmd);
        copying = true;
        copyFrame = dev.currentFrame();
        copyWrites = image.writes;
        copyImage = image;
    }

    private void allocate(long size) {
        free();
        try (MemoryStack stack = stackPush()) {
            LongBuffer handle = stack.mallocLong(1);
            VulkanDevice.check(
                vkCreateBuffer(
                    dev.vk(),
                    VkBufferCreateInfo.calloc(stack)
                        .sType$Default()
                        .size(size)
                        .usage(VK_BUFFER_USAGE_TRANSFER_DST_BIT)
                        .sharingMode(VK_SHARING_MODE_EXCLUSIVE),
                    null,
                    handle),
                "create the HUD copy buffer");
            buffer = handle.get(0);
            VkMemoryRequirements req = VkMemoryRequirements.calloc(stack);
            vkGetBufferMemoryRequirements(dev.vk(), buffer, req);
            // Cached memory: the CPU reads all of it, which is very slow from uncached (write-combined) memory.
            int coherent = VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT;
            int type = dev.memoryType(req.memoryTypeBits(), coherent | VK_MEMORY_PROPERTY_HOST_CACHED_BIT, coherent);
            VulkanDevice.check(
                vkAllocateMemory(
                    dev.vk(),
                    VkMemoryAllocateInfo.calloc(stack)
                        .sType$Default()
                        .allocationSize(req.size())
                        .memoryTypeIndex(type),
                    null,
                    handle),
                "allocate the HUD copy buffer");
            memory = handle.get(0);
            vkBindBufferMemory(dev.vk(), buffer, memory, 0);
            PointerBuffer p = stack.mallocPointer(1);
            VulkanDevice.check(vkMapMemory(dev.vk(), memory, 0, VK_WHOLE_SIZE, 0, p), "map the HUD copy buffer");
            address = p.get(0);
            bufferSize = size;
        }
    }

    private void free() {
        if (buffer == 0) return;
        final long b = buffer, m = memory;
        buffer = memory = address = 0;
        bufferSize = 0;
        dev.later(() -> {
            vkDestroyBuffer(dev.vk(), b, null);
            vkFreeMemory(dev.vk(), m, null);
        });
    }

    /**
     * Finds the tiles with any visible pixel and merges them into rectangles (texture coordinates). Null when there
     * would be too many rectangles: the whole screen is pasted then.
     */
    static float[] scan(long at, int w, int h, boolean topDown) {
        int tw = (w + TILE - 1) / TILE, th = (h + TILE - 1) / TILE;
        boolean[] used = new boolean[tw * th];
        int longsPerRow = w / 2;
        for (int y = 0; y < h; y++) {
            int ty = y / TILE;
            long row = at + (long) y * w * 4;
            for (int tx = 0; tx < tw; tx++) {
                if (used[ty * tw + tx]) continue;
                int from = tx * TILE / 2, to = Math.min(longsPerRow, (tx + 1) * TILE / 2);
                for (int i = from; i < to; i++) {
                    // Two pixels per long; the alpha bytes are the top byte of each 32-bit half.
                    if ((MemoryUtil.memGetLong(row + i * 8L) & 0xFF000000FF000000L) != 0) {
                        used[ty * tw + tx] = true;
                        break;
                    }
                }
                if ((w & 1) != 0 && tx == tw - 1
                    && !used[ty * tw + tx]
                    && (MemoryUtil.memGetInt(row + (w - 1) * 4L) & 0xFF000000) != 0) used[ty * tw + tx] = true;
            }
        }
        // Runs of tiles in each tile row, then runs with the same columns in consecutive rows joined.
        java.util.List<int[]> open = new java.util.ArrayList<>(), done = new java.util.ArrayList<>();
        for (int ty = 0; ty <= th; ty++) {
            java.util.List<int[]> runs = new java.util.ArrayList<>();
            if (ty < th) {
                for (int tx = 0; tx < tw; tx++) {
                    if (!used[ty * tw + tx]) continue;
                    int start = tx;
                    while (tx + 1 < tw && used[ty * tw + tx + 1]) tx++;
                    runs.add(new int[] { start, tx + 1, ty, ty + 1 });
                }
            }
            java.util.List<int[]> next = new java.util.ArrayList<>();
            for (int[] r : runs) {
                int[] joined = null;
                for (int[] o : open) {
                    if (o[0] == r[0] && o[1] == r[1] && o[3] == ty) {
                        joined = o;
                        break;
                    }
                }
                if (joined != null) {
                    joined[3] = ty + 1;
                    open.remove(joined);
                    next.add(joined);
                } else next.add(r);
            }
            done.addAll(open);
            open = next;
        }
        if (done.size() > VulkanShaders.MAX_RECTS) return null;
        float[] out = new float[done.size() * 4];
        int k = 0;
        for (int[] r : done) {
            float x0 = Math.min(w, r[0] * TILE) / (float) w, x1 = Math.min(w, r[1] * TILE) / (float) w;
            float y0 = Math.min(h, r[2] * TILE) / (float) h, y1 = Math.min(h, r[3] * TILE) / (float) h;
            // Memory rows are bottom-up (OpenGL) unless the image is kept top-down.
            if (topDown) {
                float t = 1f - y1;
                y1 = 1f - y0;
                y0 = t;
            }
            out[k++] = x0;
            out[k++] = y0;
            out[k++] = x1;
            out[k++] = y1;
        }
        return out;
    }
}
