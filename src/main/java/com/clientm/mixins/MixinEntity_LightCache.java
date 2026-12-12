package com.clientm.mixins;

import net.minecraft.entity.Entity;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.clientm.module.impl.LightCacheModule;

/**
 * Keeps the brightness an entity or particle was given for the rest of the game tick. Both world lookups inside
 * {@code getBrightnessForRender} are answered from the kept value, so no objects are made per call. The same goes for
 * {@code getBrightness} (used to cull and shade particles and mobs).
 */
@Mixin(Entity.class)
public abstract class MixinEntity_LightCache {

    @Unique
    private int clientm$lightTick;

    @Unique
    private int clientm$light;

    @Redirect(
        method = "getBrightnessForRender",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;blockExists(III)Z"),
        require = 0)
    private boolean clientm$skipChunkCheck(World world, int x, int y, int z) {
        int tick = LightCacheModule.tick();
        if (tick != 0 && tick == clientm$lightTick) return true;
        return world.blockExists(x, y, z);
    }

    @Redirect(
        method = "getBrightnessForRender",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;getLightBrightnessForSkyBlocks(IIII)I"),
        require = 0)
    private int clientm$lightOncePerTick(World world, int x, int y, int z, int min) {
        int tick = LightCacheModule.tick();
        if (tick == 0) return world.getLightBrightnessForSkyBlocks(x, y, z, min);
        if (tick != clientm$lightTick) {
            clientm$light = world.getLightBrightnessForSkyBlocks(x, y, z, min);
            clientm$lightTick = tick;
        }
        return clientm$light;
    }

    /** CLIENTM_BRIGHT_CACHE=0 leaves getBrightness uncached. */
    @Unique
    private static final boolean clientm$BRIGHT_OFF = "0".equals(System.getenv("CLIENTM_BRIGHT_CACHE"));

    @Unique
    private int clientm$brightTick;

    @Unique
    private float clientm$bright;

    @Redirect(
        method = "getBrightness",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;blockExists(III)Z"),
        require = 0)
    private boolean clientm$skipBrightChunkCheck(World world, int x, int y, int z) {
        int tick = clientm$BRIGHT_OFF ? 0 : LightCacheModule.tick();
        if (tick != 0 && tick == clientm$brightTick) return true;
        return world.blockExists(x, y, z);
    }

    @Redirect(
        method = "getBrightness",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;getLightBrightness(III)F"),
        require = 0)
    private float clientm$brightOncePerTick(World world, int x, int y, int z) {
        int tick = clientm$BRIGHT_OFF ? 0 : LightCacheModule.tick();
        if (tick == 0) return world.getLightBrightness(x, y, z);
        if (tick != clientm$brightTick) {
            clientm$bright = world.getLightBrightness(x, y, z);
            clientm$brightTick = tick;
        }
        return clientm$bright;
    }
}
