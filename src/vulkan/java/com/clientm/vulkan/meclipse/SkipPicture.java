package com.clientm.vulkan.meclipse;

import java.nio.ByteBuffer;
import java.util.Arrays;

/**
 * A picture that says "the same as the last one", about 12 bytes of H.264. Editors take a video for one with a steady
 * frame rate, so a frame the game or the encoder was too late for must not be missing; the encoder does not have to
 * do anything for it, as it may be what is too slow. Nothing is compared with these pictures, so the encoder does not
 * need to know of them either.
 */
final class SkipPicture {

    private final int numberBits, orderBits, parameters, blocks;
    private final boolean deblocking, redundant;

    private byte[] bytes = new byte[64];
    private int bits;

    private SkipPicture(int numberBits, int orderBits, int parameters, int blocks, boolean deblocking,
        boolean redundant) {
        this.numberBits = numberBits;
        this.orderBits = orderBits;
        this.parameters = parameters;
        this.blocks = blocks;
        this.deblocking = deblocking;
        this.redundant = redundant;
    }

    /** @return null when the video is not of the kind this can write (CABAC, for example) */
    static SkipPicture of(byte[] header) {
        Reader sps = null, pps = null;
        for (int i = 0; i + 3 < header.length; i++) {
            if (header[i] != 0 || header[i + 1] != 0 || header[i + 2] != 1) continue;
            int type = header[i + 3] & 31;
            if (type == 7) sps = new Reader(header, i + 4);
            if (type == 8) pps = new Reader(header, i + 4);
        }
        if (sps == null || pps == null) return null;
        int profile = sps.bits(8);
        sps.bits(16);
        sps.number();
        if (profile != 66 && profile != 77 && profile != 88) {
            if (sps.number() == 3 && sps.bits(1) != 0) return null;
            sps.number();
            sps.number();
            sps.bits(1);
            if (sps.bits(1) != 0) return null;
        }
        int numberBits = sps.number() + 4;
        if (sps.number() != 0) return null;
        int orderBits = sps.number() + 4;
        sps.number();
        sps.bits(1);
        int blocks = (sps.number() + 1) * (sps.number() + 1);
        boolean frames = sps.bits(1) == 1;

        int parameters = pps.number();
        pps.number();
        boolean cabac = pps.bits(1) == 1, bottom = pps.bits(1) == 1;
        if (!frames || cabac || bottom || pps.number() != 0) return null;
        pps.number();
        pps.number();
        boolean weighted = pps.bits(1) == 1;
        pps.bits(2);
        pps.number();
        pps.number();
        pps.number();
        boolean deblocking = pps.bits(1) == 1;
        pps.bits(1);
        boolean redundant = pps.bits(1) == 1;
        return weighted ? null : new SkipPicture(numberBits, orderBits, parameters, blocks, deblocking, redundant);
    }

    /**
     * @param number how many encoded pictures there are between the key frame and the one to repeat
     * @param frame  how many frames after the key frame this one is shown
     */
    ByteBuffer write(long number, long frame) {
        Arrays.fill(bytes, (byte) 0);
        bits = 0;
        // Starts with the first block, predicted from earlier pictures.
        number(0);
        number(0);
        number(parameters);
        bits((int) (number + 1 & (1L << numberBits) - 1), numberBits);
        bits((int) (frame * 2 & (1L << orderBits) - 1), orderBits);
        if (redundant) number(0);
        // Only compared with the last picture, in the usual order.
        bits(1, 1);
        number(0);
        bits(0, 1);
        // The same quality, and no smoothing between blocks.
        number(0);
        if (deblocking) number(1);
        // All blocks are skipped.
        number(blocks);
        bits(1, 1);
        int n = bits + 7 >> 3;
        ByteBuffer out = ByteBuffer.allocateDirect(8 + n * 3 / 2);
        out.put(new byte[] { 0, 0, 0, 1, 1 });
        for (int i = 0, zeros = 0; i < n; i++) {
            // Nothing inside may look like the start of a unit.
            if (zeros == 2 && (bytes[i] & 0xFF) <= 3) {
                out.put((byte) 3);
                zeros = 0;
            }
            out.put(bytes[i]);
            zeros = bytes[i] == 0 ? zeros + 1 : 0;
        }
        out.flip();
        return out;
    }

    private void bits(int value, int n) {
        for (int i = n - 1; i >= 0; i--, bits++) if ((value >> i & 1) != 0) bytes[bits >> 3] |= 128 >> (bits & 7);
    }

    /** An unsigned Exp-Golomb number. */
    private void number(int value) {
        int n = 32 - Integer.numberOfLeadingZeros(value + 1);
        bits(0, n - 1);
        bits(value + 1, n);
    }

    private static final class Reader {

        private final byte[] bytes;
        private int at;

        Reader(byte[] from, int start) {
            byte[] b = new byte[from.length - start];
            int n = 0;
            for (int i = start, zeros = 0; i < from.length; i++) {
                if (zeros == 2 && from[i] == 3) {
                    zeros = 0;
                    continue;
                }
                if (zeros == 2 && from[i] == 1) break;
                b[n++] = from[i];
                zeros = from[i] == 0 ? Math.min(2, zeros + 1) : 0;
            }
            bytes = Arrays.copyOf(b, n + 8);
        }

        int bits(int n) {
            int v = 0;
            for (; n > 0; n--, at++) v = v << 1 | (at >> 3 < bytes.length ? bytes[at >> 3] >> 7 - (at & 7) & 1 : 1);
            return v;
        }

        int number() {
            int n = 0;
            while (n < 31 && bits(1) == 0) n++;
            return (1 << n) - 1 + bits(n);
        }
    }
}
