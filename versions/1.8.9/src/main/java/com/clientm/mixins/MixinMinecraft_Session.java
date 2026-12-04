package com.clientm.mixins;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Session;

import com.clientm.compat.AccessorMinecraft_Session;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(Minecraft.class)
public abstract class MixinMinecraft_Session implements AccessorMinecraft_Session {

    @Shadow
    @Final
    @Mutable
    private Session session;

    @Override
    public void clientm$setSession(Session session) {
        this.session = session;
    }
}
