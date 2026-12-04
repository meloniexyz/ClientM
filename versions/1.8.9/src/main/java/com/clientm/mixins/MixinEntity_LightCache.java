package com.clientm.mixins;

import net.minecraft.entity.Entity;
import net.minecraft.util.BlockPos;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.clientm.module.impl.LightCacheModule;

/** Keeps the brightness an entity or particle was given for the rest of the game tick (see LightCacheModule). */
@Mixin(Entity.class)
public abstract class MixinEntity_LightCache {

    @Unique
    private int clientm$lightTick;
    @Unique
    private int clientm$light;

    @Redirect(
        method = "getBrightnessForRender",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;isBlockLoaded(Lnet/minecraft/util/BlockPos;)Z"))
    private boolean clientm$skipChunkCheck(World world, BlockPos pos) {
        int tick = LightCacheModule.tick();
        if (tick != 0 && tick == clientm$lightTick) return true;
        return world.isBlockLoaded(pos);
    }

    @Redirect(
        method = "getBrightnessForRender",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;getCombinedLight(Lnet/minecraft/util/BlockPos;I)I"))
    private int clientm$lightOncePerTick(World world, BlockPos pos, int min) {
        int tick = LightCacheModule.tick();
        if (tick == 0) return world.getCombinedLight(pos, min);
        if (tick != clientm$lightTick) {
            clientm$light = world.getCombinedLight(pos, min);
            clientm$lightTick = tick;
        }
        return clientm$light;
    }
}
