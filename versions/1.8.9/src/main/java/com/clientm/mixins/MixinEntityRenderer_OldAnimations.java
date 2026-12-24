package com.clientm.mixins;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.entity.Entity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.clientm.module.impl.OldAnimationsModule;

/** 1.7 Animations: the camera glides down and up when sneaking, and snaps into its tilt when hurt. */
@Mixin(EntityRenderer.class)
public abstract class MixinEntityRenderer_OldAnimations {

    @Redirect(
        method = "orientCamera",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/Entity;getEyeHeight()F"))
    private float clientm$sneak(Entity viewer, float partialTicks) {
        return OldAnimationsModule.eyeHeight(viewer, viewer.getEyeHeight(), partialTicks);
    }

    @ModifyVariable(method = "hurtCameraEffect", at = @At("HEAD"), argsOnly = true)
    private float clientm$hurtTilt(float partialTicks) {
        return OldAnimationsModule.hurtTiltTicks(Minecraft.getMinecraft().getRenderViewEntity(), partialTicks);
    }
}
