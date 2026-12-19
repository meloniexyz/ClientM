package com.clientm.mixins;

import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.util.ResourceLocation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.clientm.gui.SkinChanger;
import com.clientm.module.impl.CapesModule;

/** Which cape a player wears (the Capes module), and your own skin and cape right after changing them on the title screen. */
@Mixin(AbstractClientPlayer.class)
public abstract class MixinAbstractClientPlayer_Looks {

    /** OptiFine is installed: it has its own cape loading, so none is done here. */
    private static final boolean clientm$optifine = CapesModule.class.getClassLoader()
        .getResource("optifine/OptiFineClassTransformer.class") != null;

    @Shadow
    protected abstract NetworkPlayerInfo getPlayerInfo();

    @Inject(method = "getLocationCape", at = @At("RETURN"), cancellable = true)
    private void clientm$cape(CallbackInfoReturnable<ResourceLocation> cir) {
        ResourceLocation shown = cir.getReturnValue();
        ResourceLocation cape;
        AbstractClientPlayer p = (AbstractClientPlayer) (Object) this;
        if (clientm$optifine) {
            NetworkPlayerInfo info = getPlayerInfo();
            cape = CapesModule
                .chooseWithOptiFine(shown, SkinChanger.capeOf(p, info == null ? null : info.getLocationCape()));
        } else {
            cape = CapesModule.choose(p.getName(), SkinChanger.capeOf(p, shown));
        }
        if (cape != shown) cir.setReturnValue(cape);
    }

    @Inject(
        method = "getLocationSkin()Lnet/minecraft/util/ResourceLocation;",
        at = @At("HEAD"),
        cancellable = true)
    private void clientm$newSkin(CallbackInfoReturnable<ResourceLocation> cir) {
        ResourceLocation worn = SkinChanger.wornBy((AbstractClientPlayer) (Object) this);
        if (worn != null) cir.setReturnValue(worn);
    }

    @Inject(method = "getSkinType", at = @At("HEAD"), cancellable = true)
    private void clientm$newArms(CallbackInfoReturnable<String> cir) {
        if (SkinChanger.wornBy((AbstractClientPlayer) (Object) this) != null)
            cir.setReturnValue(SkinChanger.wornSlim() ? "slim" : "default");
    }
}
