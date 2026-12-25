package com.clientm.vulkan.meclipse;

import static org.lwjgl.system.MemoryStack.stackPush;
import static org.lwjgl.vulkan.VK10.*;

import java.nio.LongBuffer;

import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkCommandBufferAllocateInfo;
import org.lwjgl.vulkan.VkCommandBufferBeginInfo;
import org.lwjgl.vulkan.VkCommandPoolCreateInfo;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkSemaphoreCreateInfo;

import me.eigenraven.lwjgl3ify.api.Lwjgl3Aware;

/**
 * What converting pictures on a queue beside the game's takes: commands and a signal for each input picture of the
 * encoder. An input is only used again once the encoder is done with it, and so are its commands and signal.
 */
@Lwjgl3Aware
final class Aside {

    private final VkDevice device;
    private final long pool;
    private final VkCommandBuffer[] commands;
    /** Signalled when the game has drawn the picture. */
    final long[] drawn;

    Aside(VkDevice device, int family, int inputs) {
        this.device = device;
        commands = new VkCommandBuffer[inputs];
        drawn = new long[inputs];
        try (MemoryStack stack = stackPush()) {
            LongBuffer p = stack.mallocLong(1);
            check(
                vkCreateCommandPool(
                    device,
                    VkCommandPoolCreateInfo.calloc(stack)
                        .sType$Default()
                        .flags(VK_COMMAND_POOL_CREATE_RESET_COMMAND_BUFFER_BIT)
                        .queueFamilyIndex(family),
                    null,
                    p));
            pool = p.get(0);
            PointerBuffer made = stack.mallocPointer(inputs);
            check(
                vkAllocateCommandBuffers(
                    device,
                    VkCommandBufferAllocateInfo.calloc(stack)
                        .sType$Default()
                        .commandPool(pool)
                        .level(VK_COMMAND_BUFFER_LEVEL_PRIMARY)
                        .commandBufferCount(inputs),
                    made));
            for (int i = 0; i < inputs; i++) {
                commands[i] = new VkCommandBuffer(made.get(i), device);
                check(
                    vkCreateSemaphore(
                        device,
                        VkSemaphoreCreateInfo.calloc(stack)
                            .sType$Default(),
                        null,
                        p));
                drawn[i] = p.get(0);
            }
        }
    }

    VkCommandBuffer begin(int input) {
        try (MemoryStack stack = stackPush()) {
            check(
                vkBeginCommandBuffer(
                    commands[input],
                    VkCommandBufferBeginInfo.calloc(stack)
                        .sType$Default()
                        .flags(VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT)));
        }
        return commands[input];
    }

    void destroy() {
        for (long s : drawn) vkDestroySemaphore(device, s, null);
        vkDestroyCommandPool(device, pool, null);
    }

    private static void check(int result) {
        if (result != VK_SUCCESS)
            throw new IllegalStateException("Could not convert beside the game (Vulkan error " + result + ")");
    }
}
