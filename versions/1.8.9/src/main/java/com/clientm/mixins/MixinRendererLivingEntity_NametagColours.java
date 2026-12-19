package com.clientm.mixins;

import net.minecraft.client.renderer.entity.RendererLivingEntity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.IChatComponent;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.clientm.module.impl.NametagColoursModule;

/** Nametag Colours: the text of a nametag, before it is drawn. */
@Mixin(RendererLivingEntity.class)
public abstract class MixinRendererLivingEntity_NametagColours {

    @Redirect(
        method = "renderName(Lnet/minecraft/entity/EntityLivingBase;DDD)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/util/IChatComponent;getFormattedText()Ljava/lang/String;"))
    private String clientm$nametagColour(IChatComponent name, EntityLivingBase entity, double x, double y, double z) {
        return NametagColoursModule.recolour(entity, name.getFormattedText());
    }
}
