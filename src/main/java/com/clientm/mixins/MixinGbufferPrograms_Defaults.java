package com.clientm.mixins;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.ClientM;

/**
 * Before entities and block entities, Iris sets four vertex values that only shader-pack shaders read; each is a
 * driver call, three times a frame (about 1.4% of a fight frame). With no shader pack loaded nothing reads them, so
 * they are left alone; once a pack is loaded they are set as before.
 */
@Pseudo
@Mixin(targets = "net.coderbot.iris.layer.GbufferPrograms", remap = false)
public abstract class MixinGbufferPrograms_Defaults {

    private static MethodHandle clientm$currentPack;
    private static boolean clientm$looked, clientm$logged;

    @Inject(method = "setBlockEntityDefaults", at = @At("HEAD"), cancellable = true, require = 0)
    private static void clientm$skipWithoutPack(CallbackInfo ci) {
        if (!clientm$looked) {
            clientm$looked = true;
            try {
                java.lang.reflect.Field f = Class.forName("net.coderbot.iris.Iris")
                    .getDeclaredField("currentPack");
                f.setAccessible(true);
                clientm$currentPack = MethodHandles.lookup()
                    .unreflectGetter(f);
            } catch (Throwable t) {
                return; // cannot tell: keep Iris's behaviour
            }
        }
        if (clientm$currentPack == null) return;
        try {
            if ((Object) clientm$currentPack.invoke() != null) return;
        } catch (Throwable t) {
            clientm$currentPack = null;
            return;
        }
        if (!clientm$logged) {
            clientm$logged = true;
            ClientM.LOG.info("Shader-pack vertex defaults are skipped while no shader pack is loaded");
        }
        ci.cancel();
    }
}
