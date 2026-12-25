package com.clientm.mixins;

import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.server.S01PacketJoinGame;
import net.minecraft.network.play.server.S07PacketRespawn;
import net.minecraft.network.play.server.S3FPacketCustomPayload;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.net.ApolloNametags;

/**
 * Tells {@link ApolloNametags} when a proxy moves you to another server, whose players have other nametags. Done as
 * the packets are read, on the network thread: the nametags are read there too, so the two stay in order.
 */
@Mixin({ S01PacketJoinGame.class, S07PacketRespawn.class, S3FPacketCustomPayload.class })
public abstract class MixinPackets_ServerSwitch {

    @Inject(method = "readPacketData", at = @At("RETURN"))
    private void clientm$arrived(PacketBuffer data, CallbackInfo ci) {
        Object packet = this;
        if (packet instanceof S01PacketJoinGame) ApolloNametags.joined();
        else if (packet instanceof S07PacketRespawn) ApolloNametags.movedWorld();
        else if ("MC|Brand".equals(((S3FPacketCustomPayload) packet).getChannelName())) ApolloNametags.serverNamed();
    }
}
