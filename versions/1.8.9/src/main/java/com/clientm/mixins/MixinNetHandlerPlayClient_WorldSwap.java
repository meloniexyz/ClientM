package com.clientm.mixins;

import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.network.play.server.S01PacketJoinGame;
import net.minecraft.network.play.server.S07PacketRespawn;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.input.WorldSwap;

/** Tells Hit Fix K3 about packets it must not handle in the middle of a frame. */
@Mixin(NetHandlerPlayClient.class)
public abstract class MixinNetHandlerPlayClient_WorldSwap {

    @Inject(method = "handleJoinGame", at = @At("HEAD"))
    private void clientm$join(S01PacketJoinGame packet, CallbackInfo ci) {
        WorldSwap.handler();
    }

    @Inject(method = "handleRespawn", at = @At("HEAD"))
    private void clientm$respawn(S07PacketRespawn packet, CallbackInfo ci) {
        WorldSwap.handler();
    }
}
