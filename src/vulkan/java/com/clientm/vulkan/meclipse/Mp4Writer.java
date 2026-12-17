package com.clientm.vulkan.meclipse;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;

/**
 * Writes one H.264 video track to an MP4 file. Times are counted in frames of the chosen rate, so a picture that was
 * left out only makes the one before it last longer.
 */
final class Mp4Writer implements Closeable {

    final File file;
    private final FileChannel out;
    private final VideoEncoder.Config config;
    private final byte[] header;
    private long at;
    private final long mdatAt;
    private int count;
    private int[] sizes = new int[4096];
    private long[] times = new long[4096];
    private boolean[] keys = new boolean[4096];

    /** @param header the encoder's SPS and PPS with start codes */
    Mp4Writer(File file, VideoEncoder.Config config, byte[] header) throws IOException {
        this.file = file;
        this.config = config;
        this.header = header;
        out = FileChannel.open(file.toPath(), StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        Box ftyp = new Box("ftyp");
        ftyp.text("isom")
            .i32(0x200)
            .text("isom")
            .text("iso2")
            .text("avc1")
            .text("mp41");
        write(ByteBuffer.wrap(ftyp.bytes()));
        mdatAt = at;
        // A 64-bit length, filled in at the end.
        write(ByteBuffer.wrap(new byte[] { 0, 0, 0, 1, 'm', 'd', 'a', 't', 0, 0, 0, 0, 0, 0, 0, 0 }));
    }

    private void write(ByteBuffer data) throws IOException {
        while (data.hasRemaining()) at += out.write(data);
    }

    void add(ByteBuffer data, long time, boolean key) throws IOException {
        if (count == sizes.length) {
            int n = count * 2;
            sizes = Arrays.copyOf(sizes, n);
            times = Arrays.copyOf(times, n);
            keys = Arrays.copyOf(keys, n);
        }
        sizes[count] = data.remaining();
        times[count] = time;
        keys[count] = key;
        write(data);
        count++;
    }

    int count() {
        return count;
    }

    long bytes() {
        return at;
    }

    /** Length of the video so far, in frames of the chosen rate. */
    long length() {
        return count == 0 ? 0 : times[count - 1] - times[0] + 1;
    }

    /** Finishes the file; an empty one is deleted. */
    @Override
    public void close() throws IOException {
        try {
            if (count > 0) {
                long end = at;
                write(ByteBuffer.wrap(moov().bytes()));
                ByteBuffer size = ByteBuffer.allocate(8);
                size.putLong(0, end - mdatAt);
                out.write(size, mdatAt + 8);
            }
        } finally {
            out.close();
            if (count == 0) file.delete();
        }
    }

    private Box moov() {
        int fps = config.fps;
        long length = length();
        long seconds = System.currentTimeMillis() / 1000 + 2082844800L;
        Box mvhd = new Box("mvhd").i32(0x01000000)
            .i64(seconds)
            .i64(seconds)
            .i32(fps)
            .i64(length)
            .i32(0x10000)
            .i16(0x100)
            .zeros(10)
            .matrix()
            .zeros(24)
            .i32(2);
        Box tkhd = new Box("tkhd").i32(0x01000003)
            .i64(seconds)
            .i64(seconds)
            .i32(1)
            .i32(0)
            .i64(length)
            .zeros(16)
            .matrix()
            .i32(config.width << 16)
            .i32(config.height << 16);
        Box mdhd = new Box("mdhd").i32(0x01000000)
            .i64(seconds)
            .i64(seconds)
            .i32(fps)
            .i64(length)
            .i16(0x55C4)
            .i16(0);
        Box hdlr = new Box("hdlr").i32(0)
            .i32(0)
            .text("vide")
            .zeros(12)
            .text("MeClipse")
            .i8(0);
        Box url = new Box("url ").i32(1);
        Box dref = new Box("dref").i32(0)
            .i32(1)
            .box(url);
        Box vmhd = new Box("vmhd").i32(1)
            .zeros(8);
        Box minf = new Box("minf").box(vmhd)
            .box(new Box("dinf").box(dref))
            .box(table());
        Box mdia = new Box("mdia").box(mdhd)
            .box(hdlr)
            .box(minf);
        return new Box("moov").box(mvhd)
            .box(
                new Box("trak").box(tkhd)
                    .box(mdia));
    }

    private Box table() {
        Box stts = new Box("stts").i32(0);
        int entries = 0, run = 0;
        long lastStep = -1;
        Box steps = new Box("");
        for (int i = 0; i < count; i++) {
            long step = i + 1 < count ? times[i + 1] - times[i] : 1;
            if (step != lastStep && run > 0) {
                steps.i32(run)
                    .i32((int) lastStep);
                entries++;
                run = 0;
            }
            lastStep = step;
            run++;
        }
        steps.i32(run)
            .i32((int) lastStep);
        stts.i32(entries + 1)
            .raw(steps.content());

        int keyCount = 0;
        for (int i = 0; i < count; i++) if (keys[i]) keyCount++;
        Box stss = new Box("stss").i32(0)
            .i32(keyCount);
        for (int i = 0; i < count; i++) if (keys[i]) stss.i32(i + 1);

        // About a tenth of a second per chunk.
        int per = Math.max(1, config.fps / 10), chunks = (count + per - 1) / per, last = count - (chunks - 1) * per;
        Box stsc = new Box("stsc").i32(0)
            .i32(last == per || chunks == 1 ? 1 : 2)
            .i32(1)
            .i32(chunks == 1 ? last : per)
            .i32(1);
        if (last != per && chunks > 1) stsc.i32(chunks)
            .i32(last)
            .i32(1);
        Box stsz = new Box("stsz").i32(0)
            .i32(0)
            .i32(count);
        Box co64 = new Box("co64").i32(0)
            .i32(chunks);
        long position = mdatAt + 16;
        for (int i = 0; i < count; i++) {
            if (i % per == 0) co64.i64(position);
            stsz.i32(sizes[i]);
            position += sizes[i];
        }
        return new Box("stbl").box(
            new Box("stsd").i32(0)
                .i32(1)
                .box(avc1()))
            .box(stts)
            .box(stss)
            .box(stsc)
            .box(stsz)
            .box(co64);
    }

    private Box avc1() {
        // Split the header into its SPS and PPS.
        byte[] sps = null, pps = null;
        int start = -1;
        for (int i = 0; i <= header.length; i++) {
            boolean code = i + 3 <= header.length && header[i] == 0 && header[i + 1] == 0 && header[i + 2] == 1;
            if (!code && i < header.length) continue;
            if (start >= 0) {
                int end = i;
                while (end > start && header[end - 1] == 0) end--;
                byte[] unit = Arrays.copyOfRange(header, start, end);
                if ((unit[0] & 31) == 7) sps = unit;
                else if ((unit[0] & 31) == 8) pps = unit;
            }
            start = i + 3;
            i += 2;
        }
        if (sps == null || pps == null) throw new IllegalStateException("The encoder's header is incomplete");
        Box avcC = new Box("avcC").i8(1)
            .i8(sps[1])
            .i8(sps[2])
            .i8(sps[3])
            .i8(0xFF)
            .i8(0xE1)
            .i16(sps.length)
            .raw(sps)
            .i8(1)
            .i16(pps.length)
            .raw(pps);
        if (config.yuv444 || config.high) avcC.i8(config.yuv444 ? 0xFF : 0xFD)
            .i8(0xF8)
            .i8(0xF8)
            .i8(0);
        int primaries = config.bt601 ? 6 : 1;
        Box colr = new Box("colr").text("nclx")
            .i16(primaries)
            .i16(primaries)
            .i16(primaries)
            .i8(config.fullRange ? 0x80 : 0);
        return new Box("avc1").zeros(6)
            .i16(1)
            .zeros(16)
            .i16(config.width)
            .i16(config.height)
            .i32(0x480000)
            .i32(0x480000)
            .i32(0)
            .i16(1)
            .zeros(32)
            .i16(24)
            .i16(0xFFFF)
            .box(avcC)
            .box(colr);
    }

    private static final class Box {

        private final String name;
        private final ByteArrayOutputStream data = new ByteArrayOutputStream();

        Box(String name) {
            this.name = name;
        }

        Box i8(int v) {
            data.write(v);
            return this;
        }

        Box i16(int v) {
            return i8(v >> 8).i8(v);
        }

        Box i32(int v) {
            return i16(v >> 16).i16(v);
        }

        Box i64(long v) {
            return i32((int) (v >> 32)).i32((int) v);
        }

        Box text(String s) {
            for (int i = 0; i < s.length(); i++) i8(s.charAt(i));
            return this;
        }

        Box raw(byte[] b) {
            data.write(b, 0, b.length);
            return this;
        }

        Box zeros(int n) {
            return raw(new byte[n]);
        }

        Box matrix() {
            return i32(0x10000).zeros(12)
                .i32(0x10000)
                .zeros(12)
                .i32(0x40000000);
        }

        Box box(Box b) {
            return raw(b.bytes());
        }

        byte[] content() {
            return data.toByteArray();
        }

        byte[] bytes() {
            Box b = new Box("");
            b.i32(data.size() + 8)
                .text(name)
                .raw(content());
            return b.content();
        }
    }
}
