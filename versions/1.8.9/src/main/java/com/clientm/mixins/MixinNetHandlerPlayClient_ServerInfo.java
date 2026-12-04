package com.clientm.mixins;

import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.entity.Entity;
import net.minecraft.network.play.server.S01PacketJoinGame;
import net.minecraft.network.play.server.S03PacketTimeUpdate;
import net.minecraft.network.play.server.S19PacketEntityStatus;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.module.impl.HitMarkerModule;
import com.clientm.module.impl.ServerInfoModule;

/**
 * Feeds the Ping & TPS display (server time updates) and the Hit Marker (entities reported hurt). On 1.8 each handler
 * first runs on the network thread only to hand itself to the game thread, so the hooks sit after that hand-over.
 */
@Mixin(NetHandlerPlayClient.class)
public abstract class MixinNetHandlerPlayClient_ServerInfo {

    private static final String ON_GAME_THREAD = "Lnet/minecraft/network/PacketThreadUtil;checkThreadAndEnqueue(Lnet/minecraft/network/Packet;Lnet/minecraft/network/INetHandler;Lnet/minecraft/util/IThreadListener;)V";

    @Inject(method = "handleTimeUpdate", at = @At(value = "INVOKE", target = ON_GAME_THREAD, shift = At.Shift.AFTER))
    private void clientm$timeUpdate(S03PacketTimeUpdate packet, CallbackInfo ci) {
        ServerInfoModule.timeUpdate(packet.getTotalWorldTime());
    }

    @Inject(method = "handleJoinGame", at = @At(value = "INVOKE", target = ON_GAME_THREAD, shift = At.Shift.AFTER))
    private void clientm$joinGame(S01PacketJoinGame packet, CallbackInfo ci) {
        ServerInfoModule.reset();
    }

    @Inject(method = "handleEntityStatus", at = @At(value = "INVOKE", target = ON_GAME_THREAD, shift = At.Shift.AFTER))
    private void clientm$entityStatus(S19PacketEntityStatus packet, CallbackInfo ci) {
        byte status = packet.getOpCode();
        if (status != 2 && status != 3) return; // 2: was hurt, 3: died (the killing blow is a hit too)
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null) return;
        Entity entity = packet.getEntity(mc.theWorld);
        if (entity != null) HitMarkerModule.hurt(entity.getEntityId());
    }
}
