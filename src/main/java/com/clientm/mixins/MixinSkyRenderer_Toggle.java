package com.clientm.mixins;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.module.impl.CustomSkiesModule;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

/** Angelica's pack-sky renderer decides each frame whether a custom sky is active; the Custom Skies switch can veto. */
@Pseudo
@Mixin(targets = "com.prupe.mcpatcher.sky.SkyRenderer", remap = false)
public abstract class MixinSkyRenderer_Toggle {

    @Shadow
    public static boolean active;

    private static long clientm$packCheckNext;
    private static boolean clientm$defaultPack;

    /**
     * "Is only the default pack loaded?" walks every resource pack of every domain; the sky asks it each frame. The
     * answer only changes when packs are reloaded, which takes seconds, so it is worked out twice a second at most.
     */
    @WrapOperation(
        method = "setup",
        at = @At(value = "INVOKE", target = "Lcom/prupe/mcpatcher/mal/resource/TexturePackAPI;isDefaultTexturePack()Z"),
        require = 0)
    private static boolean clientm$cachedPackCheck(Operation<Boolean> original) {
        long now = System.nanoTime();
        if (now - clientm$packCheckNext >= 0) {
            clientm$packCheckNext = now + 500_000_000L;
            clientm$defaultPack = original.call();
        }
        return clientm$defaultPack;
    }

    @Inject(method = "setup", at = @At("RETURN"), require = 0)
    private static void clientm$customSkiesSwitch(CallbackInfo ci) {
        CustomSkiesModule.loadedThisStart = true;
        if (!CustomSkiesModule.active()) active = false;
    }
}
