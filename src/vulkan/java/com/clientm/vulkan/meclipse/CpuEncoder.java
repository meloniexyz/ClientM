package com.clientm.vulkan.meclipse;

import static org.lwjgl.system.MemoryStack.stackPush;
import static org.lwjgl.vulkan.VK13.*;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.LongBuffer;
import java.util.ArrayDeque;

import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkBufferCopy;
import org.lwjgl.vulkan.VkBufferCreateInfo;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkMemoryAllocateInfo;
import org.lwjgl.vulkan.VkMemoryBarrier;
import org.lwjgl.vulkan.VkMemoryRequirements;
import org.lwjgl.vulkan.VkPhysicalDevice;
import org.lwjgl.vulkan.VkPhysicalDeviceMemoryProperties;
import org.lwjgl.vulkan.VkSemaphoreWaitInfo;

import me.eigenraven.lwjgl3ify.api.Lwjgl3Aware;

/**
 * Encodes on the processor, for graphics cards that cannot: the converted pictures are copied into ordinary memory and
 * given to {@link WindowsH264}. Much slower than a graphics card, and it takes processor time from the game.
 */
@Lwjgl3Aware
final class CpuEncoder extends PictureEncoder {

    private static final int INPUTS = 4;
    /** Windows refuses high framerates, but only uses them to share out the bitrate. */
    private static final int MOST_FPS = 60;

    private static final class Waiting {

        int input;
        long tag, semaphore, value;
    }

    private final VideoEncoder.Config config;
    private final VkDevice device;
    private final long[] buffers = new long[INPUTS], memories = new long[INPUTS], addresses = new long[INPUTS];
    private final ArrayDeque<Waiting> waiting = new ArrayDeque<>();
    private final long bytes;
    private final VideoEncoder.Packet packet = new VideoEncoder.Packet();
    private WindowsH264 encoder;
    private byte[] header;
    private long frame;
    private int sinceKey;
    private volatile boolean keyWanted;

    CpuEncoder(VkPhysicalDevice gpu, VkDevice device, VideoEncoder.Config config) {
        this.config = config;
        this.device = device;
        config.codec = VideoEncoder.Codec.H264;
        config.yuv444 = false;
        config.width &= ~3;
        bytes = (long) config.width * config.height * 3 / 2;
        boolean done = false;
        try {
            create(gpu);
            int fps = Math.min(MOST_FPS, config.fps);
            // Windows counts quality from 1 to 100; this gives files of about the size the same CQ level gives on a
            // graphics card.
            int quality = config.rate != VideoEncoder.Rate.CQP ? 0
                : Math.max(1, Math.min(100, Math.round(62 + (26 - config.qp) * 3.6f)));
            encoder = new WindowsH264(
                config.width,
                config.height,
                fps,
                config.bitrate * fps / config.fps,
                quality,
                config.rate == VideoEncoder.Rate.CBR,
                config.high,
                config.keyframeEvery);
            done = true;
        } finally {
            if (!done) destroy();
        }
    }

    private void create(VkPhysicalDevice gpu) {
        try (MemoryStack stack = stackPush()) {
            LongBuffer p = stack.mallocLong(1);
            VkPhysicalDeviceMemoryProperties types = VkPhysicalDeviceMemoryProperties.calloc(stack);
            vkGetPhysicalDeviceMemoryProperties(gpu, types);
            for (int i = 0; i < INPUTS; i++) {
                check(
                    vkCreateBuffer(
                        device,
                        VkBufferCreateInfo.calloc(stack)
                            .sType$Default()
                            .size(bytes)
                            .usage(VK_BUFFER_USAGE_TRANSFER_DST_BIT),
                        null,
                        p));
                buffers[i] = p.get(0);
                VkMemoryRequirements needs = VkMemoryRequirements.malloc(stack);
                vkGetBufferMemoryRequirements(device, buffers[i], needs);
                // Cached memory is far quicker to read; every card has the other kind.
                int usable = VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT;
                int type = find(types, needs.memoryTypeBits(), usable | VK_MEMORY_PROPERTY_HOST_CACHED_BIT);
                if (type < 0) type = find(types, needs.memoryTypeBits(), usable);
                check(
                    vkAllocateMemory(
                        device,
                        VkMemoryAllocateInfo.calloc(stack)
                            .sType$Default()
                            .allocationSize(needs.size())
                            .memoryTypeIndex(type),
                        null,
                        p));
                memories[i] = p.get(0);
                check(vkBindBufferMemory(device, buffers[i], memories[i], 0));
                PointerBuffer map = stack.mallocPointer(1);
                check(vkMapMemory(device, memories[i], 0, VK_WHOLE_SIZE, 0, map));
                addresses[i] = map.get(0);
            }
        }
    }

    private static int find(VkPhysicalDeviceMemoryProperties types, int allowed, int want) {
        for (int i = 0; i < types.memoryTypeCount(); i++) if ((allowed & 1 << i) != 0 && (types.memoryTypes(i)
            .propertyFlags() & want) == want) return i;
        return -1;
    }

    @Override
    int codedWidth() {
        return config.width;
    }

    @Override
    int codedHeight() {
        return config.height;
    }

    @Override
    int inputs() {
        return INPUTS;
    }

    @Override
    byte[] header() {
        return header;
    }

    @Override
    void fill(MemoryStack stack, VkCommandBuffer cmd, long buffer, int input) {
        VkBufferCopy.Buffer copy = VkBufferCopy.calloc(1, stack)
            .size(bytes);
        vkCmdCopyBuffer(cmd, buffer, buffers[input], copy);
        VkMemoryBarrier.Buffer visible = VkMemoryBarrier.calloc(1, stack);
        visible.get(0)
            .sType$Default()
            .srcAccessMask(VK_ACCESS_TRANSFER_WRITE_BIT)
            .dstAccessMask(VK_ACCESS_HOST_READ_BIT);
        vkCmdPipelineBarrier(cmd, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_PIPELINE_STAGE_HOST_BIT, 0, visible, null, null);
    }

    @Override
    boolean ready() {
        return waiting.size() < INPUTS;
    }

    @Override
    void requestKey() {
        keyWanted = true;
    }

    @Override
    void encode(int input, long tag, long wait, long waitValue, boolean again) {
        Waiting w = new Waiting();
        w.input = input;
        w.tag = tag;
        w.semaphore = wait;
        w.value = waitValue;
        waiting.add(w);
    }

    @Override
    VideoEncoder.Packet collect(long timeoutNanos) {
        Waiting w = waiting.peek();
        if (w == null) return null;
        if (w.semaphore != 0) try (MemoryStack stack = stackPush()) {
            int r = vkWaitSemaphores(
                device,
                VkSemaphoreWaitInfo.calloc(stack)
                    .sType$Default()
                    .semaphoreCount(1)
                    .pSemaphores(stack.longs(w.semaphore))
                    .pValues(stack.longs(w.value)),
                timeoutNanos);
            if (r == VK_TIMEOUT) return null;
            check(r);
        }
        waiting.remove();
        // The encoder counts its own key frames by a framerate that is not ours.
        if (keyWanted || sinceKey >= config.keyframeEvery) encoder.requestKey();
        ByteBuffer data = encoder.encode(addresses[w.input], frame++);
        if (data == null) throw new IllegalStateException("The processor's encoder gave no picture back");
        packet.data = data;
        packet.tag = w.tag;
        packet.key = look(data);
        if (packet.key) {
            keyWanted = false;
            sinceKey = 0;
        }
        sinceKey++;
        return packet;
    }

    /** Whether it is a key frame; takes the headers from the first one. */
    private boolean look(ByteBuffer d) {
        ByteArrayOutputStream found = new ByteArrayOutputStream();
        int start = -1, type = 0;
        // Everything before the picture itself is small.
        for (int i = 0; i + 3 < d.remaining() && i < 4096; i++) {
            if (d.get(i) != 0 || d.get(i + 1) != 0 || d.get(i + 2) != 1) continue;
            if (start >= 0 && (type == 7 || type == 8)) for (int k = start; k < i; k++) found.write(d.get(k));
            start = i;
            type = d.get(i + 3) & 31;
            if (type == 1 || type == 5) break;
        }
        if (header == null && found.size() > 0) header = found.toByteArray();
        return type == 5;
    }

    @Override
    void destroy() {
        if (encoder != null) encoder.destroy();
        for (int i = 0; i < INPUTS; i++) {
            vkDestroyBuffer(device, buffers[i], null);
            vkFreeMemory(device, memories[i], null);
        }
    }

    private static void check(int result) {
        if (result != VK_SUCCESS) throw new IllegalStateException(
            "Could not set up recording on the processor (Vulkan error " + result + ")");
    }
}
