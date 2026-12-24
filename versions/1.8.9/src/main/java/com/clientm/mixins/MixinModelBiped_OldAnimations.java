package com.clientm.mixins;

import net.minecraft.client.model.ModelBiped;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

import com.clientm.module.impl.OldAnimationsModule;

/** 1.7 Animations: 1.8 turns a blocking arm inwards by 30 degrees; 1.7 only raises it. */
@Mixin(ModelBiped.class)
public abstract class MixinModelBiped_OldAnimations {

    @ModifyConstant(method = "setRotationAngles", constant = @Constant(floatValue = -0.5235988F))
    private float clientm$blockingArm(float turn) {
        return OldAnimationsModule.blockPose() ? 0 : turn;
    }
}
