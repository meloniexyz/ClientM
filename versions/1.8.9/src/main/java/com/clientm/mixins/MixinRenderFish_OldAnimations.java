package com.clientm.mixins;

import net.minecraft.client.renderer.entity.RenderFish;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

import com.clientm.module.impl.OldAnimationsModule;

/** 1.7 Animations: the fishing line starts at the tip of the rod where 1.7 draws it. */
@Mixin(RenderFish.class)
public abstract class MixinRenderFish_OldAnimations {

    private static final String RENDER = "doRender(Lnet/minecraft/entity/projectile/EntityFishHook;DDDFF)V";

    // First person: 1.8 starts at (-0.36, 0.03, 0.35) from the eyes, 1.7 at (-0.5, 0.03, 0.8)
    @ModifyConstant(method = RENDER, constant = @Constant(doubleValue = -0.36D))
    private double clientm$side(double v) {
        return OldAnimationsModule.firstPerson() ? -0.5D : v;
    }

    @ModifyConstant(method = RENDER, constant = @Constant(doubleValue = 0.35D, ordinal = 0))
    private double clientm$ahead(double v) {
        return OldAnimationsModule.firstPerson() ? 0.8D : v;
    }

    // On a player: 0.8 blocks in front of the body in 1.8, 0.85 in 1.7
    @ModifyConstant(method = RENDER, constant = @Constant(doubleValue = 0.8D))
    private double clientm$onPlayer(double v) {
        return OldAnimationsModule.thirdPerson() ? 0.85D : v;
    }
}
