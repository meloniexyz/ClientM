package com.clientm.vulkan.meclipse;

import static org.lwjgl.system.MemoryStack.stackPush;
import static org.lwjgl.vulkan.VK10.*;

import java.nio.LongBuffer;

import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkBufferCreateInfo;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkMemoryAllocateInfo;
import org.lwjgl.vulkan.VkMemoryRequirements;
import org.lwjgl.vulkan.VkPhysicalDevice;
import org.lwjgl.vulkan.VkPhysicalDeviceMemoryProperties;

import me.eigenraven.lwjgl3ify.api.Lwjgl3Aware;

/** Pixels written by the processor and copied onto the window by the graphics card. */
@Lwjgl3Aware
final class HostBuffer {

    private final VkDevice device;
    private final long memory;
    final long buffer;
    /** Where to write the pixels. */
    final long address;

    HostBuffer(VkPhysicalDevice gpu, VkDevice device, long size) {
        this.device = device;
        try (MemoryStack stack = stackPush()) {
            LongBuffer p = stack.mallocLong(1);
            check(
                vkCreateBuffer(
                    device,
                    VkBufferCreateInfo.calloc(stack)
                        .sType$Default()
                        .size(size)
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
            address = map.get(0);
        }
    }

    void destroy() {
        vkDestroyBuffer(device, buffer, null);
        vkFreeMemory(device, memory, null);
    }

    private static void check(int result) {
        if (result != VK_SUCCESS) throw new IllegalStateException(
            "Could not set up the messages on the screen (Vulkan error " + result + ")");
    }
}
