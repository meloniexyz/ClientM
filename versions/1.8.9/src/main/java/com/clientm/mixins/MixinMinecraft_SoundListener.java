package com.clientm.mixins;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.SoundHandler;
import net.minecraft.entity.player.EntityPlayer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Vanilla moves the sound system's listener (the player's ears) every frame, which hands several commands to the
 * sound thread each time: about 5 us per frame, over 1% of a frame at fight frame rates. Sound cannot follow the
 * head faster than a few hundred times a second anyway, so it is moved at most every 4 ms, and at once when the
 * player changes.
 */
@Mixin(Minecraft.class)
public abstract class MixinMinecraft_SoundListener {

    @Unique
    private long clientm$lastListener;

    @Unique
    private EntityPlayer clientm$listener;

    @Redirect(
        method = "runGameLoop",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/audio/SoundHandler;setListener(Lnet/minecraft/entity/player/EntityPlayer;F)V"),
        require = 0)
    private void clientm$setListenerLessOften(SoundHandler sounds, EntityPlayer player, float partialTicks) {
        long now = System.nanoTime();
        if (player == clientm$listener && now - clientm$lastListener < 4_000_000L) return;
        clientm$listener = player;
        clientm$lastListener = now;
        sounds.setListener(player, partialTicks);
    }
}
