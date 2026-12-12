package com.clientm.render.players;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ThreadDownloadImageData;
import net.minecraft.client.renderer.texture.ITextureObject;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.client.resources.IReloadableResourceManager;
import net.minecraft.util.ResourceLocation;

import com.clientm.mixins.AccessorThreadDownloadImageData;

/**
 * Which player boxes are fully opaque in their texture. The back faces of such a box can never be seen (its own front
 * faces cover them and nothing of it is see-through), so the shader drops them instead of shading them. That is the
 * same picture for less work on the graphics card. Anything unknown (a skin still downloading, a texture that is not a
 * plain image) counts as see-through, which keeps vanilla's way of drawing both sides.
 */
final class BoxOpacity {

    /** The shader discards texels with alpha at or below 0.1. */
    private static final int MIN_ALPHA = 26;

    private static final class Entry {

        BufferedImage image;
        boolean loaded;
        final Map<NativePlayers.BoxInfo, Boolean> boxes = new IdentityHashMap<>();
    }

    private static final Map<ResourceLocation, Entry> entries = new HashMap<>();
    private static boolean listening;

    private BoxOpacity() {}

    static boolean opaque(ResourceLocation texture, NativePlayers.BoxInfo b) {
        if (!b.closed) return false;
        Entry e = entries.get(texture);
        if (e == null) {
            listen();
            if (entries.size() > 512) entries.clear();
            e = new Entry();
            entries.put(texture, e);
        }
        BufferedImage image = image(texture, e);
        if (image == null) return false;
        if (image != e.image) {
            e.image = image;
            e.boxes.clear();
        }
        Boolean known = e.boxes.get(b);
        if (known == null) {
            known = check(image, b);
            e.boxes.put(b, known);
        }
        return known;
    }

    private static BufferedImage image(ResourceLocation texture, Entry e) {
        ITextureObject t = Minecraft.getMinecraft()
            .getTextureManager()
            .getTexture(texture);
        if (t instanceof ThreadDownloadImageData)
            return ((AccessorThreadDownloadImageData) t).clientm$getBufferedImage();
        if (t == null || t.getClass() != SimpleTexture.class) return null;
        if (!e.loaded) {
            e.loaded = true;
            try (InputStream in = Minecraft.getMinecraft()
                .getResourceManager()
                .getResource(texture)
                .getInputStream()) {
                e.image = ImageIO.read(in);
            } catch (Exception ex) {
                e.image = null;
            }
        }
        return e.image;
    }

    /** True when every texel of the box's six faces is drawn (not discarded). */
    private static boolean check(BufferedImage image, NativePlayers.BoxInfo b) {
        int w = image.getWidth(), h = image.getHeight();
        float[] r = b.faceUv;
        for (int f = 0; f < 6; f++) {
            int x0 = Math.round(r[f * 4] * w), y0 = Math.round(r[f * 4 + 1] * h);
            int x1 = Math.round(r[f * 4 + 2] * w), y1 = Math.round(r[f * 4 + 3] * h);
            if (x0 < 0 || y0 < 0 || x1 > w || y1 > h || x1 <= x0 || y1 <= y0) return false;
            for (int y = y0; y < y1; y++) {
                for (int x = x0; x < x1; x++) {
                    if ((image.getRGB(x, y) >>> 24) < MIN_ALPHA) return false;
                }
            }
        }
        return true;
    }

    private static void listen() {
        if (listening) return;
        listening = true;
        if (Minecraft.getMinecraft()
            .getResourceManager() instanceof IReloadableResourceManager) {
            ((IReloadableResourceManager) Minecraft.getMinecraft()
                .getResourceManager()).registerReloadListener(manager -> entries.clear());
        }
    }
}
