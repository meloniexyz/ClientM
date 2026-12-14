package com.clientm.mixins;

import net.minecraft.client.Minecraft;

import org.lwjgl.opengl.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.clientm.module.impl.FrameSubmitModule;
import com.clientm.render.ThreadSwap;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

/** The swap side of {@link FrameSubmitModule#skipShow()}. */
@Mixin(Minecraft.class)
public abstract class MixinMinecraft_ShowCap {

    @WrapOperation(
        method = "func_147120_f",
        at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/Display;update()V", remap = false),
        require = 0)
    private void clientm$show(Operation<Void> original) {
        com.clientm.render.FramePace.frame();
        // A skipped frame still reads the keyboard and mouse; only the hand-over to Windows is left out.
        if (FrameSubmitModule.skipShow()) Display.processMessages();
        else if (!ThreadSwap.swap()) {
            ThreadSwap.waitDone(); // a hand-over still running when the helper was just turned off
            original.call();
        }
    }
}
