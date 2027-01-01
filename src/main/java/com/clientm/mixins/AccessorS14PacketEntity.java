package com.clientm.mixins;

import net.minecraft.network.play.server.S14PacketEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Whose movement a packet holds, for Hit Fix K3. */
@Mixin(S14PacketEntity.class)
public interface AccessorS14PacketEntity {

    @Accessor("field_149074_a")
    int clientm$getEntityId();
}
