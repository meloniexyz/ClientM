package com.clientm.module.impl;

import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.network.NetworkManager;

import com.clientm.ClientM;
import com.clientm.mixins.AccessorNetworkManager_Received;
import com.clientm.module.Category;
import com.clientm.module.Module;
import com.clientm.setting.BoolSetting;

/**
 * 1.7 handles what the server sends once per game tick (every 50 ms); 1.8 handles it on every rendered frame. With
 * this on, every frame runs the game's own packet handling (NetworkManager.processReceivedPackets) right before it
 * is put on screen, so everything the server has sent is handled right away, the same way the tick does it.
 */
public class HitFixModule extends Module {

    private static HitFixModule instance;

    private final BoolSetting hurtCamera17 = add(new BoolSetting("hurtcam17", "1.7 hurt camera", false));

    private boolean logged;
    private boolean errorLogged;

    public HitFixModule() {
        super("hitfix", "Hit Fix", Category.MOVEMENT, true);
        instance = this;
    }

    @Override
    public String description() {
        return "Server updates on every frame instead of every tick, like 1.8";
    }

    /** Whether the hurt camera should keep its 1.7 look; see MixinEntityRenderer_HurtCam17. */
    public static boolean hurtCamera17() {
        HitFixModule m = instance;
        return m != null && m.enabled && m.hurtCamera17.value;
    }

    /** Called right before each frame is put on screen; see MixinMinecraft_HitFix. */
    public static void frame() {
        HitFixModule m = instance;
        if (m != null && m.enabled) m.run();
    }

    private void run() {
        try {
            if (mc.theWorld == null || mc.thePlayer == null) return;
            // A paused singleplayer game handles nothing until it is unpaused.
            if (mc.currentScreen != null && mc.isSingleplayer() && mc.currentScreen.doesGuiPauseGame()) return;
            NetHandlerPlayClient handler = mc.getNetHandler();
            if (handler == null) handler = mc.thePlayer.sendQueue;
            if (handler == null) return;
            NetworkManager network = handler.getNetworkManager();
            if (network == null || !network.isChannelOpen()) return;
            // Most frames have nothing waiting; the full handling would still flush the connection every frame.
            if (((AccessorNetworkManager_Received) network).clientm$getReceivedPackets()
                .isEmpty()) return;
            network.processReceivedPackets();
            if (!logged) {
                logged = true;
                ClientM.LOG.info("Hit Fix is active");
            }
        } catch (Throwable t) {
            // A failed frame is skipped; the next frame tries again.
            if (!errorLogged) {
                errorLogged = true;
                ClientM.LOG.warn("Hit Fix frame failed", t);
            }
        }
    }
}
