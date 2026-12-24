package com.clientm.mixins;

import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.clientm.module.impl.HitFixModule;

/** Hit Fix v3: your own look direction comes from rotationYaw (Entity's version), not rotationYawHead. */
@Mixin(EntityLivingBase.class)
public abstract class MixinEntityLivingBase_AimDelay extends Entity {

    private MixinEntityLivingBase_AimDelay(World world) {
        super(world);
    }

    @Inject(method = "getLook", at = @At("HEAD"), cancellable = true)
    private void clientm$currentLook(float partialTicks, CallbackInfoReturnable<Vec3> cir) {
        if ((Object) this instanceof EntityPlayerSP && HitFixModule.currentAim()) cir.setReturnValue(super.getLook(partialTicks));
    }
}
