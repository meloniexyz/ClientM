package com.clientm.mixins;

import java.util.IdentityHashMap;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.RendererLivingEntity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.IChatComponent;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.clientm.module.impl.NametagColoursModule;

/**
 * The nametag text of each entity is worked out once per game tick instead of on every frame. Vanilla formats the
 * display
 * name's chat component into a string every frame for every nametag, which costs about as much as drawing the tag;
 * names change at most once a tick.
 */
@Mixin(RendererLivingEntity.class)
public abstract class MixinRendererLivingEntity_NameCache {

    private static final IdentityHashMap<EntityLivingBase, String> clientm$names = new IdentityHashMap<>();
    private static long clientm$namesTick = Long.MIN_VALUE;

    @Redirect(
        method = "passSpecialRender",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/util/IChatComponent;getFormattedText()Ljava/lang/String;"),
        require = 0)
    private String clientm$cachedName(IChatComponent name, EntityLivingBase entity, double x, double y, double z) {
        Minecraft mc = Minecraft.getMinecraft();
        long tick = mc.theWorld == null ? 0 : mc.theWorld.getTotalWorldTime();
        if (tick != clientm$namesTick) {
            clientm$namesTick = tick;
            clientm$names.clear();
        }
        String s = clientm$names.get(entity);
        if (s == null) {
            s = NametagColoursModule.recolour(entity, name.getFormattedText());
            clientm$names.put(entity, s);
        }
        return s;
    }
}
