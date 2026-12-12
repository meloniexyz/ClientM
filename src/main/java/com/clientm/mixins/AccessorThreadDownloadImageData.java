package com.clientm.mixins;

import java.awt.image.BufferedImage;

import net.minecraft.client.renderer.ThreadDownloadImageData;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The downloaded (and already processed) skin image, null until the download is done. */
@Mixin(ThreadDownloadImageData.class)
public interface AccessorThreadDownloadImageData {

    @Accessor("bufferedImage")
    BufferedImage clientm$getBufferedImage();
}
