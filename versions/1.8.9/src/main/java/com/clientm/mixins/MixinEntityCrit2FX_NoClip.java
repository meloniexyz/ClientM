package com.clientm.mixins;

import net.minecraft.client.particle.EntityCrit2FX;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.module.impl.FastParticlesModule;

/** Fast Particles' "crit particles skip block collision" (see the 1.7.10 MixinEntityCritFX_NoClip). */
@Mixin(EntityCrit2FX.class)
public abstract class MixinEntityCrit2FX_NoClip extends EntityFX {

    private MixinEntityCrit2FX_NoClip(World world, double x, double y, double z) {
        super(world, x, y, z);
    }

    @Inject(method = "<init>(Lnet/minecraft/world/World;DDDDDDF)V", at = @At("RETURN"))
    private void clientm$skipBlocks(CallbackInfo ci) {
        if (FastParticlesModule.critsSkipBlocks()) this.noClip = true;
    }
}
