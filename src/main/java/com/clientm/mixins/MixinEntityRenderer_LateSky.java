package com.clientm.mixins;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.RenderGlobal;

import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

/**
 * Minecraft draws the sky first, over the whole screen, and then covers most of it with the world: at 1080p that is
 * about two million pixels of sky shaded every frame for nothing. Here the sky is drawn right after the solid world
 * instead, pushed to the far end of the depth range, so the graphics card skips every pixel the world already covers
 * before shading it. The picture is the same: the sky only ever shows where nothing solid is in front of it.
 *
 * Not done when clouds are on (they are see-through and are drawn before the world, so the sky must be under them) or
 * while the lyrics sky is shown (it draws without depth testing). {@code CLIENTM_LATE_SKY=0} turns it off.
 */
@Mixin(EntityRenderer.class)
public abstract class MixinEntityRenderer_LateSky {

    @Unique
    private static final boolean CLIENTM$OFF = "0".equals(System.getenv("CLIENTM_LATE_SKY"));

    @Shadow
    private Minecraft mc;

    @Shadow
    protected abstract void setupFog(int mode, float partialTicks);

    @Unique
    private boolean clientm$skyPending;

    @WrapOperation(
        method = "renderWorld",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/RenderGlobal;renderSky(F)V"),
        require = 0)
    private void clientm$deferSky(RenderGlobal renderGlobal, float partialTicks, Operation<Void> original) {
        if (CLIENTM$OFF || mc.gameSettings.clouds
            || com.kangetsulyrics.render.SkyRenderer.shouldDraw(com.kangetsulyrics.KangetsuLyrics.SETTINGS)) {
            original.call(renderGlobal, partialTicks);
            return;
        }
        clientm$skyPending = true;
    }

    /** Right after the solid world (and before entities and water), with the camera's transform in place. */
    @Inject(
        method = "renderWorld",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/RenderGlobal;renderEntities(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/client/renderer/culling/ICamera;F)V"),
        require = 0)
    private void clientm$lateSky(float partialTicks, long finishTime, CallbackInfo ci) {
        if (!clientm$skyPending) return;
        clientm$skyPending = false;
        boolean depthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        int depthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
        setupFog(-1, partialTicks);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDepthFunc(GL11.GL_LEQUAL);
        // Every sky pixel lands on the far plane, where only the cleared depth (nothing drawn) lets it through.
        GL11.glDepthRange(1.0, 1.0);
        try {
            mc.renderGlobal.renderSky(partialTicks);
        } finally {
            GL11.glDepthRange(0.0, 1.0);
            GL11.glDepthFunc(depthFunc);
            if (!depthTest) GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glColor4f(1f, 1f, 1f, 1f);
            setupFog(0, partialTicks);
            GL11.glEnable(GL11.GL_FOG);
        }
    }
}
