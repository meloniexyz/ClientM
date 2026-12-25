package com.clientm.mixins;

import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.clientm.render.EntityCulling;

/** Entities of the world that {@link EntityCulling} finds hidden are not drawn. */
@Mixin(RenderManager.class)
public abstract class MixinRenderManager_Culling {

    @Inject(method = "renderEntitySimple", at = @At("HEAD"), cancellable = true)
    private void clientm$skipHidden(Entity entity, float partialTicks, CallbackInfoReturnable<Boolean> cir) {
        if (EntityCulling.hidden(entity)) cir.setReturnValue(false);
    }
}
