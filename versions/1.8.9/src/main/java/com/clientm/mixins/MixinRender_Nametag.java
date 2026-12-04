package com.clientm.mixins;

import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.module.impl.TexturedBackgroundsModule;
import com.clientm.render.NametagCache;

/**
 * Nametags: handed to {@link NametagCache} first (vanilla draws them when it declines), and the dark box behind a
 * vanilla nametag can be left out (Textured Backgrounds' "Hide nametag box").
 */
@Mixin(Render.class)
public abstract class MixinRender_Nametag {

    @Shadow
    @Final
    protected RenderManager renderManager;

    @Inject(method = "renderLivingLabel", at = @At("HEAD"), cancellable = true)
    private void clientm$nametagFromImage(Entity entity, String name, double x, double y, double z, int maxDistance,
        CallbackInfo ci) {
        if (NametagCache.draw(renderManager, entity, name, x, y, z, maxDistance)) ci.cancel();
    }

    /** The first draw in renderLivingLabel is the box; skipping it still finishes the batch so the next one starts clean. */
    @Redirect(
        method = "renderLivingLabel",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/Tessellator;draw()V", ordinal = 0))
    private void clientm$nametagBox(Tessellator tessellator) {
        if (!TexturedBackgroundsModule.skipNametagBox()) {
            tessellator.draw();
            return;
        }
        tessellator.getWorldRenderer().finishDrawing();
        tessellator.getWorldRenderer().reset();
    }
}
