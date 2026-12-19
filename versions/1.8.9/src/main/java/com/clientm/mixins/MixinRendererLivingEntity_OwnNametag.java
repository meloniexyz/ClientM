package com.clientm.mixins;

import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.entity.RendererLivingEntity;
import net.minecraft.entity.EntityLivingBase;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.clientm.module.impl.NametagsModule;

/** Your own nametag in third person, and nametags that face the camera when it looks at you from the front. */
@Mixin(RendererLivingEntity.class)
public abstract class MixinRendererLivingEntity_OwnNametag<T extends EntityLivingBase> extends Render<T> {

    private boolean clientm$flipped;

    protected MixinRendererLivingEntity_OwnNametag(RenderManager manager) {
        super(manager);
    }

    @Inject(
        method = "canRenderName(Lnet/minecraft/entity/EntityLivingBase;)Z",
        at = @At("RETURN"),
        cancellable = true)
    private void clientm$ownNametag(T entity, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue() && NametagsModule.showOwn(entity)) cir.setReturnValue(true);
    }

    @Inject(method = "renderName(Lnet/minecraft/entity/EntityLivingBase;DDD)V", at = @At("HEAD"))
    private void clientm$tiltStart(T entity, double x, double y, double z, CallbackInfo ci) {
        clientm$flipped = NametagsModule.flipTilt();
        if (clientm$flipped) renderManager.playerViewX = -renderManager.playerViewX;
    }

    @Inject(method = "renderName(Lnet/minecraft/entity/EntityLivingBase;DDD)V", at = @At("RETURN"))
    private void clientm$tiltEnd(T entity, double x, double y, double z, CallbackInfo ci) {
        if (clientm$flipped) renderManager.playerViewX = -renderManager.playerViewX;
        clientm$flipped = false;
    }
}
