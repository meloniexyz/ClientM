package com.clientm.vulkan.meclipse;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import me.eigenraven.lwjgl3ify.api.Lwjgl3Aware;

/**
 * Writes a video track (H.264, H.265 or AV1) and any number of sound tracks (AAC) to an MP4 file. Times are counted in
 * frames of the chosen rate, so a
 * picture that was left out only makes the one before it last longer.
 */
@Lwjgl3Aware
final class Mp4Writer implements Closeable {

    // The file is playable at any moment: it is written in fragments, each with a small table of its own, so a crash
    // only costs the last second. Finishing it adds the one big table ordinary MP4 files have (it seeks faster, and
    // more editors open it) and turns the empty box before the fragments into one that contains all of them, which
    // hides their tables.

    final File file;
    private final DirectFile out;
    private final VideoEncoder.Config config;
    private final byte[] header;
    private final long mdatAt;
    private int count, fragments;
    private int[] sizes = new int[4096];
    private long[] times = new long[4096];
    private boolean[] keys = new boolean[4096];
    /** Where every fragment's pictures start, and how many there are. */
    private final Chunks chunks = new Chunks();
    private final List<Audio> sound = new ArrayList<>();

    /** The places of a track's pieces in the file, and how many pictures or packets each has. */
    private static final class Chunks {

        private long[] at = new long[256];
        private int[] counts = new int[256];
        private int n;

        void add(long place, int count) {
            if (count == 0) return;
            if (n == at.length) {
                at = Arrays.copyOf(at, n * 2);
                counts = Arrays.copyOf(counts, n * 2);
            }
            at[n] = place;
            counts[n++] = count;
        }

        Box places() {
            Box co64 = new Box("co64").i32(0)
                .i32(n);
            for (int i = 0; i < n; i++) co64.i64(at[i]);
            return co64;
        }

        /** Neighbours with the same number share an entry. */
        Box sizes() {
            Box runs = new Box("");
            int entries = 0;
            for (int i = 0; i < n; i++) {
                if (i > 0 && counts[i] == counts[i - 1]) continue;
                runs.i32(i + 1)
                    .i32(counts[i])
                    .i32(1);
                entries++;
            }
            return new Box("stsc").i32(0)
                .i32(entries)
                .raw(runs.content());
        }
    }

    @Lwjgl3Aware
    private static final class Audio {

        final SoundTrack track;
        /** The first packet in the file, and how many samples of it come before the video. */
        final long first;
        final int skip;
        long next;
        int[] sizes = new int[1024];
        int count;
        final Chunks chunks = new Chunks();
        /** The packets of the fragment being written. */
        List<byte[]> now = new ArrayList<>();

        Audio(SoundTrack track, long sample) {
            this.track = track;
            first = next = sample / AacEncoder.PACKET;
            skip = (int) (sample % AacEncoder.PACKET);
        }
    }

    /**
     * @param header the encoder's headers, see {@link VideoEncoder#header}
     * @param gentle see {@link DirectFile}
     * @param tracks the sound to go with it
     * @param start  the time of the first picture
     */
    Mp4Writer(File file, VideoEncoder.Config config, byte[] header, java.util.function.BooleanSupplier gentle,
        List<SoundTrack> tracks, long start) throws IOException {
        this.file = file;
        this.config = config;
        this.header = header;
        for (SoundTrack t : tracks) sound.add(new Audio(t, sample(start)));
        out = new DirectFile(file, gentle);
        Box ftyp = new Box("ftyp");
        ftyp.text("isom")
            .i32(0x200)
            .text("isom")
            .text("iso5")
            .text("iso2")
            .text(config.codec == VideoEncoder.Codec.AV1 ? "av01" : entry())
            .text("mp41");
        out.write(ByteBuffer.wrap(ftyp.bytes()));
        mdatAt = out.size();
        out.write(
            ByteBuffer.wrap(
                new Box("free").zeros(8)
                    .bytes()));
        out.write(ByteBuffer.wrap(moov(true).bytes()));
    }

    /** The place in the encoded sound that belongs to a picture. */
    private long sample(long tag) {
        return tag * AacEncoder.RATE / config.fps;
    }

    /**
     * Begins a fragment; its pictures have to be added right after.
     *
     * @param next the time of the picture after the fragment
     * @param last whether it is the last one, which waits for the rest of the sound
     */
    void fragment(int[] size, long[] time, boolean[] key, int n, long next, boolean last)
        throws IOException, InterruptedException {
        long start = count == 0 ? time[0] : times[0];
        long video = 0, bytes = 0;
        for (int i = 0; i < n; i++) video += size[i];
        bytes = video;
        for (Audio a : sound) {
            // Sound is encoded a little later than pictures: what is not there yet goes into the next fragment.
            a.now = a.track.packets(a.next, sample(next) / AacEncoder.PACKET + 1, last ? 1500 : 0);
            for (byte[] p : a.now) bytes += p.length;
        }
        byte[] moof = moof(size, time, key, n, next, start, video, 0);
        out.write(ByteBuffer.wrap(moof(size, time, key, n, next, start, video, moof.length + 16)));
        out.write(
            ByteBuffer.wrap(
                new Box("").i32(1)
                    .text("mdat")
                    .i64(bytes + 16)
                    .content()));
        fragments++;
        chunks.add(out.size(), n);
    }

    /** @param at where the pictures start, seen from the fragment's start */
    private byte[] moof(int[] size, long[] time, boolean[] key, int n, long next, long start, long video, int at) {
        Box trun = new Box("trun").i32(0x701)
            .i32(n)
            .i32(at);
        for (int i = 0; i < n; i++) trun.i32((int) ((i + 1 < n ? time[i + 1] : next) - time[i]))
            .i32(size[i])
            .i32(key[i] ? 0x02000000 : 0x01010000);
        Box moof = new Box("moof").box(
            new Box("mfhd").i32(0)
                .i32(fragments + 1))
            .box(
                new Box("traf").box(
                    new Box("tfhd").i32(0x020000)
                        .i32(1))
                    .box(
                        new Box("tfdt").i32(0x01000000)
                            .i64(time[0] - start))
                    .box(trun));
        long place = at + video;
        for (int i = 0; i < sound.size(); i++) {
            Audio a = sound.get(i);
            if (a.now.isEmpty()) continue;
            trun = new Box("trun").i32(0x201)
                .i32(a.now.size())
                .i32((int) place);
            for (byte[] p : a.now) {
                trun.i32(p.length);
                place += p.length;
            }
            moof.box(
                new Box("traf").box(
                    new Box("tfhd").i32(0x020000)
                        .i32(i + 2))
                    .box(
                        new Box("tfdt").i32(0x01000000)
                            .i64((a.next - a.first) * AacEncoder.PACKET))
                    .box(trun));
        }
        return moof.bytes();
    }

    /** After a fragment's last picture: its sound follows. */
    void endFragment() throws IOException {
        for (Audio a : sound) {
            a.chunks.add(out.size(), a.now.size());
            for (byte[] p : a.now) {
                if (a.count == a.sizes.length) a.sizes = Arrays.copyOf(a.sizes, a.count * 2);
                a.sizes[a.count++] = p.length;
                out.write(ByteBuffer.wrap(p));
            }
            a.next += a.now.size();
        }
        out.flush();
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
        out.write(data);
        count++;
    }

    int count() {
        return count;
    }

    long bytes() {
        return out.size();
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
                long end = out.size();
                out.write(ByteBuffer.wrap(moov(false).bytes()));
                out.finish(
                    mdatAt,
                    new Box("").i32(1)
                        .text("mdat")
                        .i64(end - mdatAt)
                        .content());
            }
        } finally {
            out.close();
            if (count == 0) file.delete();
        }
    }

    /** @param start the one at the start of the file, with no pictures yet and the promise of fragments */
    private Box moov(boolean start) {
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
            .i32(2 + sound.size());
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
            .box(start ? noTable() : table());
        Box mdia = new Box("mdia").box(mdhd)
            .box(hdlr)
            .box(minf);
        Box moov = new Box("moov").box(mvhd)
            .box(
                new Box("trak").box(tkhd)
                    .box(mdia));
        for (int i = 0; i < sound.size(); i++) moov.box(soundTrack(sound.get(i), i + 2, seconds, length, start));
        if (start) {
            Box mvex = new Box("mvex");
            for (int i = 0; i <= sound.size(); i++) mvex.box(
                new Box("trex").i32(0)
                    .i32(i + 1)
                    .i32(1)
                    .i32(i == 0 ? 0 : AacEncoder.PACKET)
                    .zeros(8));
            moov.box(mvex);
        }
        return moov;
    }

    private Box soundTrack(Audio a, int id, long seconds, long length, boolean start) {
        long samples = (long) a.count * AacEncoder.PACKET;
        Box tkhd = new Box("tkhd").i32(0x01000003)
            .i64(seconds)
            .i64(seconds)
            .i32(id)
            .i32(0)
            .i64(length)
            .zeros(12)
            .i16(0x100)
            .i16(0)
            .matrix()
            .zeros(8);
        // Starts the sound at the sample that belongs to the first picture, which is inside a packet.
        Box edts = new Box("edts").box(
            new Box("elst").i32(0)
                .i32(1)
                .i32((int) length)
                .i32(a.skip)
                .i32(0x10000));
        Box mdhd = new Box("mdhd").i32(0x01000000)
            .i64(seconds)
            .i64(seconds)
            .i32(AacEncoder.RATE)
            .i64(samples)
            .i16(0x55C4)
            .i16(0);
        Box hdlr = new Box("hdlr").i32(0)
            .i32(0)
            .text("soun")
            .zeros(12)
            .text(id == 2 ? "MeClipse" : "Microphone")
            .i8(0);
        Box esds = new Box("esds").i32(0)
            .i8(3)
            .i8(25)
            .i16(id)
            .i8(0)
            .i8(4)
            .i8(17)
            .i8(0x40)
            .i8(0x15)
            .i8(0)
            .i16(0x1800)
            .i32(192000)
            .i32(192000)
            .i8(5)
            .i8(2)
            .raw(AacEncoder.CONFIG)
            .i8(6)
            .i8(1)
            .i8(2);
        Box stsd = new Box("stsd").i32(0)
            .i32(1)
            .box(
                new Box("mp4a").zeros(6)
                    .i16(1)
                    .zeros(8)
                    .i16(2)
                    .i16(16)
                    .zeros(4)
                    .i32(AacEncoder.RATE << 16)
                    .box(esds));
        Box stbl;
        if (start) {
            stbl = emptyTable(stsd);
        } else {
            Box stsz = new Box("stsz").i32(0)
                .i32(0)
                .i32(a.count);
            for (int i = 0; i < a.count; i++) stsz.i32(a.sizes[i]);
            stbl = new Box("stbl").box(stsd)
                .box(
                    new Box("stts").i32(0)
                        .i32(1)
                        .i32(a.count)
                        .i32(AacEncoder.PACKET))
                .box(a.chunks.sizes())
                .box(stsz)
                .box(a.chunks.places());
        }
        Box dinf = new Box("dinf").box(
            new Box("dref").i32(0)
                .i32(1)
                .box(new Box("url ").i32(1)));
        return new Box("trak").box(tkhd)
            .box(edts)
            .box(
                new Box("mdia").box(mdhd)
                    .box(hdlr)
                    .box(
                        new Box("minf").box(new Box("smhd").zeros(8))
                            .box(dinf)
                            .box(stbl)));
    }

    private Box noTable() {
        return emptyTable(
            new Box("stsd").i32(0)
                .i32(1)
                .box(sample()));
    }

    private static Box emptyTable(Box stsd) {
        return new Box("stbl").box(stsd)
            .box(new Box("stts").zeros(8))
            .box(new Box("stsc").zeros(8))
            .box(new Box("stsz").zeros(12))
            .box(new Box("stco").zeros(8));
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

        Box stsz = new Box("stsz").i32(0)
            .i32(0)
            .i32(count);
        for (int i = 0; i < count; i++) stsz.i32(sizes[i]);
        return new Box("stbl").box(
            new Box("stsd").i32(0)
                .i32(1)
                .box(sample()))
            .box(stts)
            .box(stss)
            .box(chunks.sizes())
            .box(stsz)
            .box(chunks.places());
    }

    /** The name of the track's format. */
    private String entry() {
        switch (config.codec) {
            case H265:
                return "hvc1";
            case AV1:
                return "av01";
            default:
                return "avc1";
        }
    }

    /** The header's units, without their start codes. */
    private java.util.List<byte[]> units() {
        java.util.List<byte[]> units = new java.util.ArrayList<>();
        int start = -1;
        for (int i = 0; i <= header.length; i++) {
            boolean code = i + 3 <= header.length && header[i] == 0 && header[i + 1] == 0 && header[i + 2] == 1;
            if (!code && i < header.length) continue;
            if (start >= 0) {
                int end = i;
                while (end > start && header[end - 1] == 0) end--;
                units.add(Arrays.copyOfRange(header, start, end));
            }
            start = i + 3;
            i += 2;
        }
        return units;
    }

    private Box avcC() {
        byte[] sps = null, pps = null;
        for (byte[] unit : units()) {
            if ((unit[0] & 31) == 7) sps = unit;
            else if ((unit[0] & 31) == 8) pps = unit;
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
        return avcC;
    }

    private Box hvcC() {
        byte[][] sets = new byte[3][];
        for (byte[] unit : units()) {
            int type = (unit[0] >> 1 & 63) - 32;
            if (type >= 0 && type < 3) sets[type] = unit;
        }
        if (sets[0] == null || sets[1] == null || sets[2] == null)
            throw new IllegalStateException("The encoder's header is incomplete");
        // Profile, tier and level are copied from the SPS: 12 bytes after the unit's 2 and one more. The bytes 3 that
        // only keep start codes from appearing do not count.
        byte[] sps = sets[1], level = new byte[12];
        for (int i = 2, at = -1, zeros = 0; at < 12; i++) {
            if (zeros >= 2 && sps[i] == 3) {
                zeros = 0;
                continue;
            }
            zeros = sps[i] == 0 ? zeros + 1 : 0;
            if (at >= 0) level[at] = sps[i];
            at++;
        }
        Box hvcC = new Box("hvcC").i8(1)
            .raw(level)
            .i16(0xF000)
            .i8(0xFC)
            .i8(config.yuv444 ? 0xFF : 0xFD)
            .i8(0xF8)
            .i8(0xF8)
            .i16(0)
            .i8(0x0F)
            .i8(3);
        for (int i = 0; i < 3; i++) hvcC.i8(0x80 | 32 + i)
            .i16(1)
            .i16(sets[i].length)
            .raw(sets[i]);
        return hvcC;
    }

    private Box av1C() {
        // Without its delimiter, if there is one.
        byte[] sequence = header.length > 2 && header[0] == 0x12 && header[1] == 0
            ? Arrays.copyOfRange(header, 2, header.length)
            : header;
        // The sequence header starts with a type byte and its length (a byte, unless it is very long). Then, with no
        // timing information: profile (3 bits), 4 flags, operating points (5), what the point is for (12), level (5)
        // and, from level 8 on, the tier (1).
        int profile = sequence[2] >> 5 & 7, level = sequence[5] >> 3 & 31;
        int tier = level > 7 ? sequence[5] >> 2 & 1 : 0;
        return new Box("av1C").i8(0x81)
            .i8(profile << 5 | level)
            .i8(tier << 7 | (config.yuv444 ? 0 : 0x0C))
            .i8(0)
            .raw(sequence);
    }

    private Box sample() {
        Box codec = config.codec == VideoEncoder.Codec.H265 ? hvcC()
            : config.codec == VideoEncoder.Codec.AV1 ? av1C() : avcC();
        int primaries = config.bt601 ? 6 : 1;
        Box colr = new Box("colr").text("nclx")
            .i16(primaries)
            .i16(config.transfer())
            .i16(primaries)
            .i8(config.fullRange ? 0x80 : 0);
        return new Box(entry()).zeros(6)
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
            .box(codec)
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
