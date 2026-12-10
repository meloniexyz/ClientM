package com.clientm.mixins;

import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.culling.ICamera;
import net.minecraft.entity.EntityLivingBase;
import net.minecraftforge.client.MinecraftForgeClient;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.module.impl.NativePlayersModule;
import com.clientm.render.players.NativePlayers;

/**
 * Opens the native player batch when the world's entities start and draws it once they are done. Priority above
 * Angelica's so the flush runs after Angelica has drawn its own entity batch at the same point.
 */
@Mixin(value = RenderGlobal.class, priority = 1100)
public abstract class MixinRenderGlobal_NativePlayers {

    @Inject(method = "renderEntities", at = @At("HEAD"), require = 0)
    private void clientm$beginNativePlayers(EntityLivingBase viewer, ICamera camera, float partialTicks,
        CallbackInfo ci) {
        NativePlayers.begin(NativePlayersModule.on(), MinecraftForgeClient.getRenderPass());
    }

    @Inject(
        method = "renderEntities",
        at = @At(
            value = "INVOKE_STRING",
            target = "Lnet/minecraft/profiler/Profiler;endStartSection(Ljava/lang/String;)V",
            args = "ldc=blockentities"),
        require = 0)
    private void clientm$drawNativePlayers(EntityLivingBase viewer, ICamera camera, float partialTicks,
        CallbackInfo ci) {
        NativePlayers.flush();
    }

    @Inject(method = "renderEntities", at = @At("RETURN"), require = 0)
    private void clientm$endNativePlayers(EntityLivingBase viewer, ICamera camera, float partialTicks,
        CallbackInfo ci) {
        NativePlayers.flush();
    }
}
