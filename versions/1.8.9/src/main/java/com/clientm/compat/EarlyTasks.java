package com.clientm.compat;

/** Minecraft, through MixinMinecraft_FramePackets: runs what waits for the game's thread, which on 1.8.9 is packets. */
public interface EarlyTasks {

    void clientm$runTasks(int most, boolean midFrame);
}
