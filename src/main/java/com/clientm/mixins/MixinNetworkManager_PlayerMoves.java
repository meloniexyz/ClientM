package com.clientm.mixins;

import java.util.Queue;

import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.network.INetHandler;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.input.PlayerMoves;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;

/** The network side of {@link PlayerMoves}. The singleplayer server's connections are left alone. */
@Mixin(NetworkManager.class)
public abstract class MixinNetworkManager_PlayerMoves {

    @Shadow
    @Final
    private Queue<Packet> receivedPacketsQueue;
    @Shadow
    private Channel channel;
    @Shadow
    private INetHandler netHandler;

    @Inject(
        method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/Packet;)V",
        at = @At("HEAD"),
        cancellable = true)
    private void clientm$arrived(ChannelHandlerContext context, Packet packet, CallbackInfo ci) {
        if (netHandler instanceof NetHandlerPlayClient && channel.isOpen()
            && PlayerMoves.arrived(packet, netHandler, receivedPacketsQueue)) ci.cancel();
    }

    @Inject(method = "processReceivedPackets", at = @At("HEAD"))
    private void clientm$handling(CallbackInfo ci) {
        if (netHandler instanceof NetHandlerPlayClient) PlayerMoves.busy(true);
    }

    @Inject(method = "processReceivedPackets", at = @At("RETURN"))
    private void clientm$handled(CallbackInfo ci) {
        if (netHandler instanceof NetHandlerPlayClient) PlayerMoves.busy(false);
    }
}
