package com.clientm.mixins;

import net.minecraft.client.renderer.ItemRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

import com.clientm.module.impl.FireHeightModule;

/** Fire Height: -0.3 is how far down the game moves the fire over the screen. */
@Mixin(ItemRenderer.class)
public abstract class MixinItemRenderer_FireHeight {

    @ModifyConstant(method = "renderFireInFirstPerson", constant = @Constant(floatValue = -0.3F))
    private float clientm$fireHeight(float normal) {
        return FireHeightModule.position(normal);
    }
}
