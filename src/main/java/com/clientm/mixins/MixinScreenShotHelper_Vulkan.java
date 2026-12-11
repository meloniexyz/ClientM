package com.clientm.mixins;

import java.io.File;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

import net.minecraft.client.Minecraft;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.ScreenShotHelper;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * ClientM's Vulkan renderer draws frames straight into the window, so between frames Minecraft's framebuffer does not
 * hold the picture a screenshot reads. The frame is drawn once more then, this time into the framebuffer.
 */
@Mixin(ScreenShotHelper.class)
public abstract class MixinScreenShotHelper_Vulkan {

    @Unique
    private static MethodHandle clientm$begin, clientm$end;
    @Unique
    private static boolean clientm$looked;

    @Inject(
        method = "saveScreenshot(Ljava/io/File;Ljava/lang/String;IILnet/minecraft/client/shader/Framebuffer;)Lnet/minecraft/util/IChatComponent;",
        at = @At("HEAD"))
    private static void clientm$drawAgain(File dir, String name, int width, int height, Framebuffer buffer,
        CallbackInfoReturnable<IChatComponent> cir) {
        Minecraft mc = Minecraft.getMinecraft();
        if (buffer == null || buffer != mc.getFramebuffer()) return;
        if (!clientm$looked) {
            clientm$looked = true;
            try {
                Class<?> gate = Class.forName("com.clientm.vulkan.VulkanGate");
                MethodHandles.Lookup lookup = MethodHandles.publicLookup();
                clientm$begin = lookup.findStatic(gate, "beginPicture", MethodType.methodType(boolean.class));
                clientm$end = lookup.findStatic(gate, "endPicture", MethodType.methodType(void.class));
            } catch (Throwable t) {
                clientm$begin = null; // not an LWJGL 3 launch
            }
        }
        if (clientm$begin == null) return;
        try {
            if (!(boolean) clientm$begin.invokeExact()) return;
            try {
                buffer.bindFramebuffer(true);
                mc.entityRenderer.updateCameraAndRender(1f);
            } finally {
                clientm$end.invokeExact();
            }
        } catch (Throwable t) {
            // The screenshot is taken as it is.
        }
    }
}
