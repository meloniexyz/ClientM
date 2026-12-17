package com.clientm.vulkan.meclipse;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.OpenOption;
import java.nio.file.StandardOpenOption;

import org.lwjgl.system.MemoryUtil;

import me.eigenraven.lwjgl3ify.api.Lwjgl3Aware;

/**
 * A new file that is written past Windows' file cache, in large blocks. A recording writes faster than many disks can
 * keep up with for long; through the cache it fills the memory with unwritten data until the whole computer, the game
 * included, stands still for a second at a time. Like this only the writing thread waits.
 */
@Lwjgl3Aware
final class DirectFile implements Closeable {

    /** What such files need: places, sizes and memory addresses in multiples of the disk's sector size. */
    private static final int ALIGN = 4096;
    private static final int BLOCK = 4 << 20;

    private final File file;
    private final FileChannel channel;
    private final ByteBuffer block;
    private final java.util.function.BooleanSupplier gentle;
    private long blockAt, lastWrite = System.nanoTime();

    /** @param gentle whether to leave the disk time for others after a block: slower, when there is no hurry */
    DirectFile(File file, java.util.function.BooleanSupplier gentle) throws IOException {
        this.gentle = gentle;
        this.file = file;
        channel = open(file);
        long memory = MemoryUtil.nmemAlignedAlloc(ALIGN, BLOCK);
        if (memory == 0) {
            channel.close();
            throw new IOException("Not enough free memory");
        }
        block = MemoryUtil.memByteBuffer(memory, BLOCK);
    }

    private static FileChannel open(File file) throws IOException {
        try {
            // Java 10 and newer, found by name because this is compiled for Java 8.
            @SuppressWarnings({ "unchecked", "rawtypes" })
            OpenOption direct = (OpenOption) Enum
                .valueOf((Class) Class.forName("com.sun.nio.file.ExtendedOpenOption"), "DIRECT");
            return FileChannel.open(file.toPath(), StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE, direct);
        } catch (ReflectiveOperationException | IllegalArgumentException | UnsupportedOperationException e) {
            return FileChannel.open(file.toPath(), StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        }
    }

    long size() {
        return blockAt + block.position();
    }

    void write(ByteBuffer data) throws IOException {
        while (data.hasRemaining()) {
            int n = Math.min(data.remaining(), block.remaining());
            ByteBuffer part = data.duplicate();
            part.limit(part.position() + n);
            block.put(part);
            data.position(data.position() + n);
            if (block.hasRemaining()) return;
            block.flip();
            long start = System.nanoTime();
            writeBlock();
            if (gentle.getAsBoolean())
                java.util.concurrent.locks.LockSupport.parkNanos(Math.min(200_000_000L, System.nanoTime() - start));
            block.clear();
            blockAt += BLOCK;
        }
    }

    private void writeBlock() throws IOException {
        long to = blockAt;
        while (block.hasRemaining()) to += channel.write(block, to);
        lastWrite = System.nanoTime();
    }

    /**
     * Writes the unfinished block too when nothing was written for a second, so that a crash does not cost more than
     * that. It is written again once it is full.
     */
    void flush() throws IOException {
        int filled = block.position();
        if (filled == 0 || System.nanoTime() - lastWrite < 1_000_000_000L) return;
        while (block.position() % ALIGN != 0) block.put((byte) 0);
        block.flip();
        writeBlock();
        block.clear();
        block.position(filled);
    }

    /** Writes what is left, and {@code over} over the bytes at {@code at}. */
    void finish(long at, byte[] over) throws IOException {
        channel.close();
        try (FileChannel rest = FileChannel.open(file.toPath(), StandardOpenOption.WRITE)) {
            block.flip();
            long to = blockAt;
            while (block.hasRemaining()) to += rest.write(block, to);
            rest.truncate(to);
            ByteBuffer b = ByteBuffer.wrap(over);
            while (b.hasRemaining()) at += rest.write(b, at);
        }
    }

    @Override
    public void close() throws IOException {
        MemoryUtil.nmemAlignedFree(MemoryUtil.memAddress0(block));
        channel.close();
    }
}
