package com.clientm.vulkan.meclipse;

import static org.lwjgl.system.MemoryStack.stackPush;
import static org.lwjgl.vulkan.VK10.*;

import java.nio.IntBuffer;
import java.nio.LongBuffer;

import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkBufferCreateInfo;
import org.lwjgl.vulkan.VkBufferImageCopy;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkMemoryAllocateInfo;
import org.lwjgl.vulkan.VkMemoryRequirements;
import org.lwjgl.vulkan.VkPhysicalDevice;
import org.lwjgl.vulkan.VkPhysicalDeviceMemoryProperties;

import me.eigenraven.lwjgl3ify.api.Lwjgl3Aware;

/**
 * A red dot in the window's top right corner while recording. It is copied onto the window's image after the picture
 * was taken, so the player sees it and the video does not have it.
 */
@Lwjgl3Aware
final class RecordingDot {

    private static final int SIZE = 14, MARGIN = 10;

    private final VkDevice device;
    private long buffer, memory;

    RecordingDot(VkPhysicalDevice gpu, VkDevice device) {
        this.device = device;
        try (MemoryStack stack = stackPush()) {
            LongBuffer p = stack.mallocLong(1);
            check(
                vkCreateBuffer(
                    device,
                    VkBufferCreateInfo.calloc(stack)
                        .sType$Default()
                        .size(SIZE * 8)
                        .usage(VK_BUFFER_USAGE_TRANSFER_SRC_BIT),
                    null,
                    p));
            buffer = p.get(0);
            VkMemoryRequirements needs = VkMemoryRequirements.malloc(stack);
            vkGetBufferMemoryRequirements(device, buffer, needs);
            VkPhysicalDeviceMemoryProperties types = VkPhysicalDeviceMemoryProperties.calloc(stack);
            vkGetPhysicalDeviceMemoryProperties(gpu, types);
            int want = VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT, type = 0;
            while (type < types.memoryTypeCount()
                && ((needs.memoryTypeBits() & 1 << type) == 0 || (types.memoryTypes(type)
                    .propertyFlags() & want) != want))
                type++;
            check(
                vkAllocateMemory(
                    device,
                    VkMemoryAllocateInfo.calloc(stack)
                        .sType$Default()
                        .allocationSize(needs.size())
                        .memoryTypeIndex(type),
                    null,
                    p));
            memory = p.get(0);
            check(vkBindBufferMemory(device, buffer, memory, 0));
            PointerBuffer map = stack.mallocPointer(1);
            check(vkMapMemory(device, memory, 0, VK_WHOLE_SIZE, 0, map));
            // One row of red for each order of the colours; every row of the dot is cut from it.
            IntBuffer row = map.getIntBuffer(0, SIZE * 2);
            for (int i = 0; i < SIZE; i++) {
                row.put(i, 0xFF3030FF);
                row.put(SIZE + i, 0xFFFF3030);
            }
            vkUnmapMemory(device, memory);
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
            vkCmdCopyBufferToImage(cmd, buffer, image, layout, rows);
        }
    }

    void destroy() {
        vkDestroyBuffer(device, buffer, null);
        vkFreeMemory(device, memory, null);
    }

    private static void check(int result) {
        if (result != VK_SUCCESS)
            throw new IllegalStateException("Could not set up the recording dot (Vulkan error " + result + ")");
    }
}
