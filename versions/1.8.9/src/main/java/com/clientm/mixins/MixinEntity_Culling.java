package com.clientm.mixins;

import net.minecraft.entity.Entity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import com.clientm.render.EntityCulling;

/** Remembers what {@link EntityCulling} last found out about the entity. */
@Mixin(Entity.class)
public abstract class MixinEntity_Culling implements EntityCulling.Holder {

    @Unique
    private long clientm$next = System.nanoTime();
    @Unique
    private boolean clientm$isHidden;

    @Override
    public long clientm$nextLook() {
        return clientm$next;
    }

    @Override
    public boolean clientm$hidden() {
        return clientm$isHidden;
    }

    @Override
    public void clientm$look(long next, boolean hidden) {
        clientm$next = next;
        clientm$isHidden = hidden;
    }
}
