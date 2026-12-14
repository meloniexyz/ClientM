package com.clientm.mixins;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.shader.Framebuffer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.clientm.render.GlFastFrame;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

/** The game loop's part of {@link GlFastFrame}. */
@Mixin(Minecraft.class)
public abstract class MixinMinecraft_GlFastFrame {

    @WrapOperation(
        method = "runGameLoop",
        at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11;glClear(I)V", remap = false),
        require = 0)
    private void clientm$windowClear(int mask, Operation<Void> original) {
        if (!GlFastFrame.inWorld()) original.call(mask);
    }

    @WrapOperation(
        method = "runGameLoop",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/shader/Framebuffer;bindFramebuffer(Z)V"),
        require = 0)
    private void clientm$bind(Framebuffer fb, boolean viewport, Operation<Void> original) {
        GlFastFrame.frameStart((Minecraft) (Object) this);
        original.call(fb, viewport);
    }

    @WrapOperation(
        method = "runGameLoop",
        at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11;glFlush()V", remap = false),
        require = 0)
    private void clientm$drawn(Operation<Void> original) {
        GlFastFrame.drawn((Minecraft) (Object) this);
        if (!GlFastFrame.inWorld()) original.call();
    }

    @WrapOperation(
        method = "runGameLoop",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/shader/Framebuffer;framebufferRender(II)V"),
        require = 0)
    private void clientm$copy(Framebuffer fb, int width, int height, Operation<Void> original) {
        if (!GlFastFrame.skipCopy(width, height)) original.call(fb, width, height);
    }

    @WrapOperation(
        method = "runGameLoop",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/EntityRenderer;func_152430_c(F)V"),
        require = 0)
    private void clientm$streamOverlay(EntityRenderer renderer, float partialTicks, Operation<Void> original) {
        if (!GlFastFrame.inWorld()) original.call(renderer, partialTicks);
    }
}
