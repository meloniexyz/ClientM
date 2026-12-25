package com.clientm.mixins;

import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.render.NametagLines;

/** The lines the server puts over a player's name, such as the faction. */
@Mixin(Render.class)
public abstract class MixinRender_NametagLines<T extends Entity> {

    @Shadow
    protected abstract void renderLivingLabel(T entity, String name, double x, double y, double z, int maxDistance);

    /** Draws a standing player's nametag, moved up already where a score goes under it. */
    @Inject(method = "renderOffsetLivingLabel", at = @At("RETURN"))
    private void clientm$linesAbove(T entity, double x, double y, double z, String name, float scale, double distance,
        CallbackInfo ci) {
        if (!(entity instanceof EntityLivingBase)) return;
        String[] above = NametagLines.above((EntityLivingBase) entity);
        for (int i = 0; i < above.length; i++)
            renderLivingLabel(entity, above[i], x, y + NametagLines.height(i + 1), z, 64);
    }
}
