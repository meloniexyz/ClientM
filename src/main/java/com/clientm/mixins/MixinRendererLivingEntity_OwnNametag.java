package com.clientm.mixins;

import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RendererLivingEntity;
import net.minecraft.entity.EntityLivingBase;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.module.impl.NametagsModule;
import com.clientm.render.NametagLines;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;

/** Your own nametag in third person, and nametags that face the camera when it looks at you from the front. */
@Mixin(RendererLivingEntity.class)
public abstract class MixinRendererLivingEntity_OwnNametag extends Render {

    private boolean clientm$flipped;

    /** func_110813_b: whether the entity's nametag is drawn. */
    @ModifyReturnValue(method = "func_110813_b", at = @At("RETURN"))
    private boolean clientm$ownNametag(boolean shown, EntityLivingBase entity) {
        return (shown || NametagsModule.showOwn(entity)) && !NametagLines.hidden(entity);
    }

    @Inject(method = "passSpecialRender", at = @At("HEAD"))
    private void clientm$tiltStart(EntityLivingBase entity, double x, double y, double z, CallbackInfo ci) {
        clientm$flipped = NametagsModule.flipTilt();
        if (clientm$flipped) renderManager.playerViewX = -renderManager.playerViewX;
    }

    @Inject(method = "passSpecialRender", at = @At("RETURN"))
    private void clientm$tiltEnd(EntityLivingBase entity, double x, double y, double z, CallbackInfo ci) {
        if (clientm$flipped) renderManager.playerViewX = -renderManager.playerViewX;
        clientm$flipped = false;
    }
}
