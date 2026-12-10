package com.clientm.mixins;

import java.util.Queue;

import net.minecraft.network.NetworkManager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The packets received and not yet handled, so Hit Fix can skip frames that have none. */
@Mixin(NetworkManager.class)
public interface AccessorNetworkManager_Received {

    @Accessor("receivedPacketsQueue")
    Queue<?> clientm$getReceivedPackets();
}
