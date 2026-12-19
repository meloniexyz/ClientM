package com.clientm.mixins;

import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.util.ResourceLocation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import com.clientm.gui.SkinChanger;
import com.clientm.module.impl.CapesModule;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;

/**
 * Which cape a player wears (the Capes module), and your own skin and cape right after changing them on the title
 * screen.
 */
@Mixin(AbstractClientPlayer.class)
public abstract class MixinAbstractClientPlayer_Looks {

    @Shadow
    private ResourceLocation locationCape;

    @ModifyReturnValue(method = "getLocationCape()Lnet/minecraft/util/ResourceLocation;", at = @At("RETURN"))
    private ResourceLocation clientm$cape(ResourceLocation own) {
        AbstractClientPlayer p = (AbstractClientPlayer) (Object) this;
        return CapesModule.choose(p.getCommandSenderName(), SkinChanger.capeOf(p, own));
    }

    /** "Has a cape" */
    @ModifyReturnValue(method = "func_152122_n()Z", at = @At("RETURN"))
    private boolean clientm$hasCape(boolean own) {
        AbstractClientPlayer p = (AbstractClientPlayer) (Object) this;
        return CapesModule.choose(p.getCommandSenderName(), SkinChanger.capeOf(p, locationCape)) != null;
    }

    @ModifyReturnValue(method = "getLocationSkin()Lnet/minecraft/util/ResourceLocation;", at = @At("RETURN"))
    private ResourceLocation clientm$newSkin(ResourceLocation skin) {
        ResourceLocation worn = SkinChanger.wornBy((AbstractClientPlayer) (Object) this);
        return worn != null ? worn : skin;
    }
}
