package com.clientm.vulkan.meclipse;

import static org.lwjgl.system.MemoryStack.stackPush;
import static org.lwjgl.vulkan.EXTMemoryBudget.VK_EXT_MEMORY_BUDGET_EXTENSION_NAME;
import static org.lwjgl.vulkan.VK11.*;

import java.nio.IntBuffer;
import java.nio.LongBuffer;
import java.util.ArrayList;
import java.util.List;

import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkBufferCopy;
import org.lwjgl.vulkan.VkBufferCreateInfo;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkCommandBufferAllocateInfo;
import org.lwjgl.vulkan.VkCommandBufferBeginInfo;
import org.lwjgl.vulkan.VkCommandPoolCreateInfo;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkExtensionProperties;
import org.lwjgl.vulkan.VkFenceCreateInfo;
import org.lwjgl.vulkan.VkMemoryAllocateInfo;
import org.lwjgl.vulkan.VkMemoryBarrier;
import org.lwjgl.vulkan.VkMemoryRequirements;
import org.lwjgl.vulkan.VkPhysicalDevice;
import org.lwjgl.vulkan.VkPhysicalDeviceMemoryBudgetPropertiesEXT;
import org.lwjgl.vulkan.VkPhysicalDeviceMemoryProperties;
import org.lwjgl.vulkan.VkPhysicalDeviceMemoryProperties2;
import org.lwjgl.vulkan.VkPhysicalDeviceProperties;
import org.lwjgl.vulkan.VkQueue;
import org.lwjgl.vulkan.VkSubmitInfo;

import me.eigenraven.lwjgl3ify.api.Lwjgl3Aware;

/**
 * Room for encoded pictures in the graphics card's own memory. The game leaves gigabytes of it unused, while the PC's
 * memory is often full; there the same buffer would be a few seconds long. Copies go through the card's copy engine,
 * beside the game's drawing.
 */
@Lwjgl3Aware
final class CardMemory {

    private static final org.apache.logging.log4j.Logger LOG = org.apache.logging.log4j.LogManager
        .getLogger("ClientM/MeClipse");

    /** Left for the game and other programs. */
    private static final long KEEP_FREE = 1L << 30;
    /** Chunks in one allocation. */
    static final int BLOCK = 8;

    private final VkPhysicalDevice gpu;
    private final VkDevice device;
    private final int family;
    private final Object deviceLock;
    private final VkQueue queue;
    private final int chunk;
    private final List<long[]> blocks = new ArrayList<>();
    /** Bytes in the blocks of all sessions. */
    private static final java.util.concurrent.atomic.AtomicLong HELD = new java.util.concurrent.atomic.AtomicLong();
    private boolean told;

    CardMemory(VkPhysicalDevice gpu, VkDevice device, int family, Object deviceLock, int chunk) {
        this.gpu = gpu;
        this.device = device;
        this.family = family;
        this.deviceLock = deviceLock;
        this.chunk = chunk;
        try (MemoryStack stack = stackPush()) {
            PointerBuffer p = stack.mallocPointer(1);
            vkGetDeviceQueue(device, family, 0, p);
            queue = new VkQueue(p.get(0), device);
        }
    }

    private static VkPhysicalDevice asked;
    private static boolean canTell;

    /** What all sessions together have taken; one that is ending gives its part back. */
    static long held() {
        return HELD.get();
    }

    /** How much there is right now for this buffer to grow by. */
    long room() {
        return usable(gpu);
    }

    /** How much may be taken right now; 0 when this card has no memory of its own or does not tell. */
    static synchronized long usable(VkPhysicalDevice gpu) {
        try (MemoryStack stack = stackPush()) {
            if (asked != gpu) {
                asked = gpu;
                VkPhysicalDeviceProperties props = VkPhysicalDeviceProperties.malloc(stack);
                vkGetPhysicalDeviceProperties(gpu, props);
                canTell = props.deviceType() == VK_PHYSICAL_DEVICE_TYPE_DISCRETE_GPU && hasBudget(gpu, stack);
            }
            if (!canTell) return 0;
            VkPhysicalDeviceMemoryBudgetPropertiesEXT budget = VkPhysicalDeviceMemoryBudgetPropertiesEXT.calloc(stack)
                .sType$Default();
            VkPhysicalDeviceMemoryProperties2 all = VkPhysicalDeviceMemoryProperties2.calloc(stack)
                .sType$Default()
                .pNext(budget.address());
            vkGetPhysicalDeviceMemoryProperties2(gpu, all);
            int type = type(all.memoryProperties(), -1, VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT);
            if (type < 0) return 0;
            int heap = all.memoryProperties()
                .memoryTypes(type)
                .heapIndex();
            return Math.max(0, budget.heapBudget(heap) - budget.heapUsage(heap) - KEEP_FREE);
        }
    }

    /** All of the card's memory but what is left for others; a buffer never gets bigger. */
    static long size(VkPhysicalDevice gpu) {
        try (MemoryStack stack = stackPush()) {
            VkPhysicalDeviceMemoryProperties all = VkPhysicalDeviceMemoryProperties.malloc(stack);
            vkGetPhysicalDeviceMemoryProperties(gpu, all);
            int type = type(all, -1, VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT);
            return type < 0 ? 0
                : Math.max(
                    0,
                    all.memoryHeaps(
                        all.memoryTypes(type)
                            .heapIndex())
                        .size() - KEEP_FREE);
        }
    }

    private static boolean hasBudget(VkPhysicalDevice gpu, MemoryStack stack) {
        IntBuffer n = stack.mallocInt(1);
        vkEnumerateDeviceExtensionProperties(gpu, (String) null, n, null);
        VkExtensionProperties.Buffer found = VkExtensionProperties.malloc(n.get(0));
        try {
            vkEnumerateDeviceExtensionProperties(gpu, (String) null, n, found);
            for (int i = 0; i < n.get(0); i++) if (found.get(i)
                .extensionNameString()
                .equals(VK_EXT_MEMORY_BUDGET_EXTENSION_NAME)) return true;
            return false;
        } finally {
            found.free();
        }
    }

    private static int type(VkPhysicalDeviceMemoryProperties types, int allowed, int want) {
        for (int i = 0; i < types.memoryTypeCount(); i++) if ((allowed & 1 << i) != 0 && (types.memoryTypes(i)
            .propertyFlags() & want) == want) return i;
        return -1;
    }

    /** Makes room for {@link #BLOCK} more chunks; false when the card has no more to spare. */
    boolean grow() {
        long room = usable(gpu);
        // The first block may use some of what is left for others: a session that is ending may still hold the rest.
        if (room + (blocks.isEmpty() && HELD.get() > 0 ? KEEP_FREE / 2 : 0) < (long) BLOCK * chunk) {
            if (!told) LOG.info(
                "The graphics card has no more room for the buffer: {} MB in it, {} MB left",
                size() >> 20,
                room >> 20);
            told = true;
            return false;
        }
        long[] b = buffer(
            (long) BLOCK * chunk,
            VK_BUFFER_USAGE_TRANSFER_SRC_BIT | VK_BUFFER_USAGE_TRANSFER_DST_BIT,
            VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT);
        if (b == null && !told) LOG.info("The graphics card refused more room for the buffer at {} MB", size() >> 20);
        told = b == null;
        if (b != null) synchronized (blocks) {
            blocks.add(b);
            HELD.addAndGet((long) BLOCK * chunk);
        }
        return b != null;
    }

    private long size() {
        synchronized (blocks) {
            return (long) blocks.size() * BLOCK * chunk;
        }
    }

    /** A buffer and its memory, or null when there is not enough. */
    private long[] buffer(long size, int usage, int... wishes) {
        try (MemoryStack stack = stackPush()) {
            LongBuffer p = stack.mallocLong(1);
            VkBufferCreateInfo info = VkBufferCreateInfo.calloc(stack)
                .sType$Default()
                .size(size)
                .usage(usage);
            if (vkCreateBuffer(device, info, null, p) != VK_SUCCESS) return null;
            long buffer = p.get(0);
            VkMemoryRequirements needs = VkMemoryRequirements.malloc(stack);
            vkGetBufferMemoryRequirements(device, buffer, needs);
            VkPhysicalDeviceMemoryProperties types = VkPhysicalDeviceMemoryProperties.malloc(stack);
            vkGetPhysicalDeviceMemoryProperties(gpu, types);
            for (int want : wishes) {
                int type = type(types, needs.memoryTypeBits(), want);
                if (type < 0) continue;
                int r = vkAllocateMemory(
                    device,
                    VkMemoryAllocateInfo.calloc(stack)
                        .sType$Default()
                        .allocationSize(needs.size())
                        .memoryTypeIndex(type),
                    null,
                    p);
                if (r != VK_SUCCESS) continue;
                long memory = p.get(0);
                if (vkBindBufferMemory(device, buffer, memory, 0) == VK_SUCCESS) return new long[] { buffer, memory };
                vkFreeMemory(device, memory, null);
            }
            vkDestroyBuffer(device, buffer, null);
            return null;
        }
    }

    private void free(long[] buffer) {
        vkDestroyBuffer(device, buffer[0], null);
        vkFreeMemory(device, buffer[1], null);
    }

    /** Only once nothing is being copied any more. */
    void destroy() {
        HELD.addAndGet(-size());
        for (long[] b : blocks) free(b);
        blocks.clear();
    }

    /** One chunk in the PC's memory, on its way to the card or back. Used by one thread at a time. */
    @Lwjgl3Aware
    final class Transfer {

        private final long[] buffer;
        private final long pool, fence;
        private final VkCommandBuffer cmd;
        final long address;
        private boolean busy;

        Transfer() {
            // Memory the processor also reads quickly, where there is such.
            int shared = VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT;
            buffer = buffer(
                chunk,
                VK_BUFFER_USAGE_TRANSFER_SRC_BIT | VK_BUFFER_USAGE_TRANSFER_DST_BIT,
                shared | VK_MEMORY_PROPERTY_HOST_CACHED_BIT,
                shared);
            if (buffer == null) throw new IllegalStateException("Not enough free memory for recording");
            try (MemoryStack stack = stackPush()) {
                PointerBuffer pp = stack.mallocPointer(1);
                check(vkMapMemory(device, buffer[1], 0, VK_WHOLE_SIZE, 0, pp));
                address = pp.get(0);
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
                check(
                    vkAllocateCommandBuffers(
                        device,
                        VkCommandBufferAllocateInfo.calloc(stack)
                            .sType$Default()
                            .commandPool(pool)
                            .level(VK_COMMAND_BUFFER_LEVEL_PRIMARY)
                            .commandBufferCount(1),
                        pp));
                cmd = new VkCommandBuffer(pp.get(0), device);
                check(
                    vkCreateFence(
                        device,
                        VkFenceCreateInfo.calloc(stack)
                            .sType$Default(),
                        null,
                        p));
                fence = p.get(0);
            }
        }

        /** Starts copying the first bytes to a chunk on the card, or from it. */
        void start(boolean toCard, int number, long bytes) {
            finish();
            if (bytes == 0) return;
            long[] block = blocks(number / BLOCK);
            long at = (long) (number % BLOCK) * chunk;
            try (MemoryStack stack = stackPush()) {
                check(
                    vkBeginCommandBuffer(
                        cmd,
                        VkCommandBufferBeginInfo.calloc(stack)
                            .sType$Default()
                            .flags(VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT)));
                // After earlier copies to the same place.
                barrier(
                    stack,
                    VK_PIPELINE_STAGE_TRANSFER_BIT,
                    VK_ACCESS_TRANSFER_READ_BIT | VK_ACCESS_TRANSFER_WRITE_BIT);
                VkBufferCopy.Buffer copy = VkBufferCopy.calloc(1, stack)
                    .srcOffset(toCard ? 0 : at)
                    .dstOffset(toCard ? at : 0)
                    .size(bytes);
                vkCmdCopyBuffer(cmd, toCard ? buffer[0] : block[0], toCard ? block[0] : buffer[0], copy);
                if (!toCard) barrier(stack, VK_PIPELINE_STAGE_HOST_BIT, VK_ACCESS_HOST_READ_BIT);
                check(vkEndCommandBuffer(cmd));
                check(vkResetFences(device, fence));
                synchronized (deviceLock) {
                    check(
                        vkQueueSubmit(
                            queue,
                            VkSubmitInfo.calloc(stack)
                                .sType$Default()
                                .pCommandBuffers(stack.pointers(cmd)),
                            fence));
                }
                busy = true;
            }
        }

        private void barrier(MemoryStack stack, int stage, int access) {
            VkMemoryBarrier.Buffer b = VkMemoryBarrier.calloc(1, stack)
                .sType$Default()
                .srcAccessMask(VK_ACCESS_TRANSFER_WRITE_BIT)
                .dstAccessMask(access);
            vkCmdPipelineBarrier(cmd, VK_PIPELINE_STAGE_TRANSFER_BIT, stage, 0, b, null, null);
        }

        boolean done() {
            if (busy && vkGetFenceStatus(device, fence) == VK_SUCCESS) busy = false;
            return !busy;
        }

        /** Waits for the copy. */
        void finish() {
            if (!busy) return;
            check(vkWaitForFences(device, fence, true, 5_000_000_000L));
            busy = false;
        }

        void destroy() {
            if (busy) vkWaitForFences(device, fence, true, 5_000_000_000L);
            vkDestroyFence(device, fence, null);
            vkDestroyCommandPool(device, pool, null);
            free(buffer);
        }
    }

    private long[] blocks(int i) {
        // The list grows on the encoder's thread while files are read on others.
        synchronized (blocks) {
            return blocks.get(i);
        }
    }

    private static void check(int result) {
        if (result != VK_SUCCESS) throw new IllegalStateException(
            "Copying the video on the graphics card failed (Vulkan error " + result + ")");
    }
}
