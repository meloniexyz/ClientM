package com.clientm.vulkan.meclipse;

import org.lwjgl.system.MemoryUtil;

import me.eigenraven.lwjgl3ify.api.Lwjgl3Aware;

/**
 * Turns sound with any number of speakers into stereo. Windows can do it too, but makes it much quieter for a 5.1 or
 * 7.1
 * output, also when only the two front speakers are used.
 */
@Lwjgl3Aware
final class StereoMix {

    private static final float SIDE = 0.7071f;
    /** A loud moment in all speakers at once is turned down at once, and back up over about a tenth of a second. */
    private static final float RECOVER = 1f / 4800;

    final int channels, mask;
    private final float[] left, right;
    private long out;
    private int room;
    private float gain = 1;

    /** @param mask which speakers there are, as Windows counts them; 0 when unknown */
    StereoMix(int channels, int mask) {
        this.channels = channels;
        if (Integer.bitCount(mask) != channels) mask = channels == 1 ? 4 : channels == 2 ? 3 : (1 << channels) - 1;
        this.mask = mask;
        left = new float[channels];
        right = new float[channels];
        for (int i = 0, rest = mask; i < channels; i++, rest &= rest - 1) {
            switch (Integer.lowestOneBit(rest)) {
                case 0x1: // Front
                    left[i] = 1;
                    break;
                case 0x2:
                    right[i] = 1;
                    break;
                case 0x4: // Center
                    left[i] = right[i] = channels == 1 ? 1 : SIDE;
                    break;
                case 0x100: // Back center
                    left[i] = right[i] = 0.5f;
                    break;
                case 0x10: // Back, next to the center, side
                case 0x40:
                case 0x200:
                    left[i] = SIDE;
                    break;
                case 0x20:
                case 0x80:
                case 0x400:
                    right[i] = SIDE;
                    break;
                default: // The subwoofer only repeats what the others play; speakers overhead are not used by games.
            }
        }
    }

    /** @return 16-bit stereo, valid until the next call */
    long mix(long floats, int count) {
        if (count > room) {
            MemoryUtil.nmemFree(out);
            out = MemoryUtil.nmemAlloc(4L * count);
            room = count;
        }
        for (int i = 0; i < count; i++) {
            float l = 0, r = 0;
            for (int c = 0; c < channels; c++, floats += 4) {
                float v = MemoryUtil.memGetFloat(floats);
                l += v * left[c];
                r += v * right[c];
            }
            gain += (1 - gain) * RECOVER;
            float peak = Math.max(Math.abs(l), Math.abs(r));
            if (peak * gain > 1) gain = 1 / peak;
            MemoryUtil.memPutShort(out + 4L * i, (short) Math.round(l * gain * 32767));
            MemoryUtil.memPutShort(out + 4L * i + 2, (short) Math.round(r * gain * 32767));
        }
        return out;
    }

    void destroy() {
        MemoryUtil.nmemFree(out);
        out = 0;
        room = 0;
    }
}
