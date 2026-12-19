package com.clientm.mixins;

import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.culling.ICamera;
import net.minecraft.entity.Entity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.module.impl.NametagsModule;
import com.clientm.render.NametagCache;
import com.kangetsulyrics.render.SkyRenderer;

/** Start and end of the world's entity pass (the nametag sheet sends all names together) and the lyrics sky. */
@Mixin(RenderGlobal.class)
public abstract class MixinRenderGlobal {

    @Inject(method = "renderEntities", at = @At("HEAD"))
    private void clientm$beginNametags(Entity viewer, ICamera camera, float partialTicks, CallbackInfo ci) {
        NametagsModule.drawingWorld = true;
        NametagCache.beginEntities();
    }

    @Inject(method = "renderEntities", at = @At("RETURN"))
    private void clientm$endNametags(Entity viewer, ICamera camera, float partialTicks, CallbackInfo ci) {
        NametagsModule.drawingWorld = false;
        NametagCache.endEntities();
    }

    /** The 観月 Lyrics sky animation, at the end of the sky pass: the terrain drawn afterwards covers it. */
    @Inject(method = "renderSky(FI)V", at = @At("RETURN"))
    private void clientm$lyricsSky(float partialTicks, int pass, CallbackInfo ci) {
        SkyRenderer.render(partialTicks);
    }
}
