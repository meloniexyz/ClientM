package com.clientm.mixins;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.BlockModelRenderer;
import net.minecraft.client.renderer.BlockRendererDispatcher;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.resources.model.IBakedModel;
import net.minecraft.util.BlockPos;
import net.minecraft.world.IBlockAccess;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.clientm.module.impl.HideFoliageModule;

/**
 * Skips drawing tall grass and similar plants when the Hide Foliage module is on. Plants are model blocks, so the
 * model draw is the one to skip; redirecting it (rather than a cancellable inject) makes no object per block.
 */
@Mixin(BlockRendererDispatcher.class)
public abstract class MixinBlockRendererDispatcher_HideFoliage {

    @Redirect(
        method = "renderBlock",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/BlockModelRenderer;renderModel(Lnet/minecraft/world/IBlockAccess;Lnet/minecraft/client/resources/model/IBakedModel;Lnet/minecraft/block/state/IBlockState;Lnet/minecraft/util/BlockPos;Lnet/minecraft/client/renderer/WorldRenderer;)Z"))
    private boolean clientm$hideFoliage(BlockModelRenderer renderer, IBlockAccess world, IBakedModel model,
        IBlockState state, BlockPos pos, WorldRenderer buffer) {
        if (HideFoliageModule.hides(state.getBlock(), world, pos.getX(), pos.getY(), pos.getZ())) return false;
        return renderer.renderModel(world, model, state, pos, buffer);
    }
}
