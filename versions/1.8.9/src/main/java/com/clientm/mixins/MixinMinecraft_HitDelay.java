package com.clientm.mixins;

import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

import com.clientm.module.impl.HitDelayModule;

/**
 * No Hit Delay: a missed click sets leftClickCounter to 0 instead of 10. Only that number changes; the game also uses
 * the counter to ignore the click that closes a screen, which has to stay.
 */
@Mixin(Minecraft.class)
public abstract class MixinMinecraft_HitDelay {

    @ModifyConstant(method = "clickMouse", constant = @Constant(intValue = 10))
    private int clientm$afterMiss(int ticks) {
        return HitDelayModule.afterMiss(ticks);
    }
}
