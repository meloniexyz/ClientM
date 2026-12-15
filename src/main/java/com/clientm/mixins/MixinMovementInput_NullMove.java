package com.clientm.mixins;

import net.minecraft.util.MovementInput;
import net.minecraft.util.MovementInputFromOptions;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.module.impl.NullMoveModule;

/** Null Move decides what two opposite movement keys mean, right after the game read them. */
@Mixin(MovementInputFromOptions.class)
public abstract class MixinMovementInput_NullMove {

    @Inject(method = "updatePlayerMoveState", at = @At("RETURN"))
    private void clientm$nullMove(CallbackInfo ci) {
        NullMoveModule.apply((MovementInput) (Object) this);
    }
}
