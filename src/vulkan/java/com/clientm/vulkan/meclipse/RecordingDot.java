package com.clientm.vulkan.meclipse;

import static org.lwjgl.system.MemoryStack.stackPush;
import static org.lwjgl.vulkan.VK10.*;

import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.vulkan.VkBufferImageCopy;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkPhysicalDevice;

import me.eigenraven.lwjgl3ify.api.Lwjgl3Aware;

/**
 * A red dot in the window's top right corner while recording. It is copied onto the window's image after the picture
 * was taken, so the player sees it and the video does not have it.
 */
@Lwjgl3Aware
final class RecordingDot {

    private static final int SIZE = 14, MARGIN = 10;

    private final HostBuffer buffer;

    RecordingDot(VkPhysicalDevice gpu, VkDevice device) {
        buffer = new HostBuffer(gpu, device, SIZE * 8);
        // One row of red for each order of the colours; every row of the dot is cut from it.
        for (int i = 0; i < SIZE; i++) {
            MemoryUtil.memPutInt(buffer.address + 4 * i, 0xFF3030FF);
            MemoryUtil.memPutInt(buffer.address + 4 * (SIZE + i), 0xFFFF3030);
        }
    }

    void draw(VkCommandBuffer cmd, long image, int layout, boolean bgr, int width, int height) {
        if (width < 64 || height < 64) return;
        try (MemoryStack stack = stackPush()) {
            VkBufferImageCopy.Buffer rows = VkBufferImageCopy.calloc(SIZE, stack);
            float r = SIZE / 2f;
            for (int y = 0; y < SIZE; y++) {
                float dy = y + 0.5f - r;
                int half = Math.max(1, Math.round((float) Math.sqrt(r * r - dy * dy)));
                VkBufferImageCopy c = rows.get(y);
                c.bufferOffset(bgr ? SIZE * 4 : 0)
                    .imageSubresource()
                    .aspectMask(VK_IMAGE_ASPECT_COLOR_BIT)
                    .layerCount(1);
                c.imageOffset()
                    .set(width - MARGIN - SIZE / 2 - half, MARGIN + y, 0);
                c.imageExtent()
                    .set(half * 2, 1, 1);
            }
            vkCmdCopyBufferToImage(cmd, buffer.buffer, image, layout, rows);
        }
    }

    void destroy() {
        buffer.destroy();
    }
}
