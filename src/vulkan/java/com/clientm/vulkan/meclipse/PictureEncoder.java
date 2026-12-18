package com.clientm.vulkan.meclipse;

import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkCommandBuffer;

import me.eigenraven.lwjgl3ify.api.Lwjgl3Aware;

/** What turns the game's pictures into video: {@link VideoEncoder} (graphics card) or {@link CpuEncoder}. */
@Lwjgl3Aware
abstract class PictureEncoder {

    /** The size pictures are handed over in. */
    abstract int codedWidth();

    abstract int codedHeight();

    /** How many pictures can be under way at once. */
    abstract int inputs();

    /** The format's headers: SPS and PPS (and VPS) with start codes, or AV1's sequence header. */
    abstract byte[] header();

    /** Records the copy of a converted picture into one of the inputs. */
    abstract void fill(MemoryStack stack, VkCommandBuffer cmd, long buffer, int input);

    /** Whether {@link #encode} can be called now. */
    abstract boolean ready();

    /** Makes the next picture a key frame. */
    abstract void requestKey();

    /**
     * Encodes an input picture once the semaphore has reached the value. It must not be written again before it was
     * collected.
     *
     * @param again the picture was encoded just before and is still in place: once more, it fills a frame the game
     *              was too late for
     */
    abstract void encode(int input, long tag, long wait, long waitValue, boolean again);

    /** The oldest picture under way, or null when it is not finished in time. */
    abstract VideoEncoder.Packet collect(long timeoutNanos);

    abstract void destroy();
}
