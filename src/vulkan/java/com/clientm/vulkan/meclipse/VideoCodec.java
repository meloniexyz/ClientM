package com.clientm.vulkan.meclipse;

import org.lwjgl.system.MemoryStack;

import me.eigenraven.lwjgl3ify.api.Lwjgl3Aware;

/**
 * What is different from one video format to the next when encoding on the graphics card. Every method returns the
 * address of a Vulkan structure on the given stack, for {@link VideoEncoder} to attach to the common ones.
 */
@Lwjgl3Aware
abstract class VideoCodec {

    final VideoEncoder.Config config;

    VideoCodec(VideoEncoder.Config config) {
        this.config = config;
    }

    static VideoCodec of(VideoEncoder.Config config) {
        switch (config.codec) {
            case H265:
                return new H265Codec(config);
            case AV1:
                return new Av1Codec(config);
            default:
                return new H264Codec(config);
        }
    }

    /** Pictures are encoded in sizes that are a multiple of this. */
    abstract int blockSize();

    abstract long profile(MemoryStack stack, long next);

    /** An empty structure the driver fills with its limits. */
    abstract long limits(MemoryStack stack);

    /** Fits the settings to the limits, before the stack they are on is gone. */
    abstract void applyLimits();

    abstract long parameters(MemoryStack stack, long next);

    /** Which headers to read back, or 0 when there is only one. */
    abstract long headers(MemoryStack stack);

    /** How many earlier pictures one can be compared with; known once the limits were read. */
    int references() {
        return 1;
    }

    /** Tells when a picture is shown, in frames after its key frame, before it is encoded. */
    void time(int number, long frame) {}

    /** @param number pictures since the key frame */
    abstract long reference(MemoryStack stack, int number, boolean key);

    abstract long rateLayer(MemoryStack stack);

    abstract long rate(MemoryStack stack);

    /**
     * @param setup      the slot this picture is kept in for the next ones
     * @param references the slots with the pictures before it, newest first; none for key frames
     */
    abstract long picture(MemoryStack stack, int number, boolean key, int keyCount, int setup, int[] references);
}
