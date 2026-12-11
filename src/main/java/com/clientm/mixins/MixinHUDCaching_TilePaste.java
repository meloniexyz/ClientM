package com.clientm.mixins;

import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import com.clientm.render.GlHudPaste;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

/** Angelica's paste of the cached HUD goes through {@link GlHudPaste}. */
@Pseudo
@Mixin(targets = "com.gtnewhorizons.angelica.hudcaching.HUDCaching", remap = false)
public abstract class MixinHUDCaching_TilePaste {

    @Shadow
    private static long nextHudRefresh;

    @WrapOperation(
        method = "composite",
        at = @At(value = "INVOKE", target = "Lcom/gtnewhorizons/angelica/glsm/GLSMDraws;glDrawArrays(III)V"),
        require = 0)
    private static void clientm$paste(int mode, int first, int count, Operation<Void> original) {
        Minecraft mc = Minecraft.getMinecraft();
        if (!GlHudPaste.draw(mc.displayWidth, mc.displayHeight, nextHudRefresh)) original.call(mode, first, count);
    }
}
