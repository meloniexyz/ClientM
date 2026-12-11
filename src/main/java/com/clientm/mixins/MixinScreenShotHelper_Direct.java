package com.clientm.mixins;

import java.io.File;

import net.minecraft.client.shader.Framebuffer;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.ScreenShotHelper;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.clientm.render.GlFastFrame;

/** Screenshots read Minecraft's framebuffer, which {@link GlFastFrame} does not draw into: draws it for them. */
@Mixin(ScreenShotHelper.class)
public abstract class MixinScreenShotHelper_Direct {

    @Inject(
        method = "saveScreenshot(Ljava/io/File;Ljava/lang/String;IILnet/minecraft/client/shader/Framebuffer;)Lnet/minecraft/util/IChatComponent;",
        at = @At("HEAD"))
    private static void clientm$draw(File dir, String name, int width, int height, Framebuffer buffer,
        CallbackInfoReturnable<IChatComponent> cir) {
        GlFastFrame.drawForScreenshot(buffer);
    }
}
