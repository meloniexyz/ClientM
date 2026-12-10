package com.clientm.mixins;

import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.util.ResourceLocation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The lightmap texture's name, which the native player renderer binds itself. */
@Mixin(EntityRenderer.class)
public interface AccessorEntityRenderer_Lightmap {

    @Accessor("locationLightMap")
    ResourceLocation clientm$getLightmapLocation();
}
