package com.clientm.vulkan.meclipse;

import static org.lwjgl.system.MemoryStack.stackPush;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.vulkan.VK10;
import org.lwjgl.vulkan.VkBufferImageCopy;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkPhysicalDevice;

import me.eigenraven.lwjgl3ify.api.Lwjgl3Aware;

/**
 * A short message at the top of the window, such as "Clip saved". Like the recording dot it is put on the window after
 * the picture was taken, so it is not in the video.
 */
@Lwjgl3Aware
final class ScreenMessage {

    private static final int WIDTH = 960, HEIGHT = 44, BYTES = WIDTH * HEIGHT * 4;
    private static final long SHOWN = 4_000_000_000L;

    private final HostBuffer buffer;
    /** Where the next message goes: each has its own place, so one still being shown is not painted over. */
    private int place;
    private volatile int shownPlace, shownWidth;
    private volatile long until;
    private boolean destroyed;

    private static final java.util.concurrent.ExecutorService PAINTER = java.util.concurrent.Executors
        .newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "ClientM MeClipse message");
            t.setDaemon(true);
            return t;
        });

    ScreenMessage(VkPhysicalDevice gpu, VkDevice device) {
        // Four places, each with both orders of the colours.
        buffer = new HostBuffer(gpu, device, BYTES * 8L);
    }

    /** Any thread; drawing the text takes longer than a frame, so it happens on a thread of its own. */
    void show(String text) {
        PAINTER.execute(() -> paint(text));
    }

    /** The message is at the left; the rest of the picture is black. */
    static BufferedImage picture(String text) {
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 18));
        FontMetrics f = g.getFontMetrics();
        while (f.stringWidth(text) > WIDTH - 32 && text.length() > 4)
            text = text.substring(0, text.length() - 4) + "...";
        int w = f.stringWidth(text) + 32;
        g.setColor(new Color(0x12121A));
        g.fillRect(0, 0, w, HEIGHT);
        g.setColor(new Color(0xFF4D5E));
        g.fillRect(0, 0, w, 3);
        g.setColor(Color.WHITE);
        g.drawString(text, 16, (HEIGHT + f.getAscent() - f.getDescent()) / 2 + 1);
        g.dispose();
        return image;
    }

    private synchronized void paint(String text) {
        if (destroyed) return;
        BufferedImage image = picture(text);
        // The line along the top is as wide as the message.
        int w = 0;
        while (w < WIDTH && (image.getRGB(w, 0) & 0xFFFFFF) != 0) w++;
        int[] pixels = image.getRGB(0, 0, WIDTH, HEIGHT, null, 0, WIDTH);
        place = place + 1 & 3;
        long to = buffer.address + place * 2L * BYTES;
        for (int i = 0; i < pixels.length; i++) {
            int c = pixels[i] | 0xFF000000;
            MemoryUtil.memPutInt(to + 4L * i, c & 0xFF00FF00 | c >> 16 & 0xFF | (c & 0xFF) << 16);
            MemoryUtil.memPutInt(to + BYTES + 4L * i, c);
        }
        shownWidth = w;
        shownPlace = place;
        until = System.nanoTime() + SHOWN;
    }

    void draw(VkCommandBuffer cmd, long image, int layout, boolean bgr, int width, int height) {
        int w = shownWidth;
        if (w == 0 || until - System.nanoTime() < 0 || width < w || height < HEIGHT * 2) return;
        try (MemoryStack stack = stackPush()) {
            VkBufferImageCopy.Buffer copy = VkBufferImageCopy.calloc(1, stack)
                .bufferOffset(shownPlace * 2L * BYTES + (bgr ? BYTES : 0))
                .bufferRowLength(WIDTH);
            copy.imageSubresource()
                .aspectMask(VK10.VK_IMAGE_ASPECT_COLOR_BIT)
                .layerCount(1);
            copy.imageOffset()
                .set((width - w) / 2, height / 12, 0);
            copy.imageExtent()
                .set(w, HEIGHT, 1);
            VK10.vkCmdCopyBufferToImage(cmd, buffer.buffer, image, layout, copy);
        }
    }

    synchronized void destroy() {
        destroyed = true;
        buffer.destroy();
    }
}
