package com.clientm.input;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.entity.Entity;
import net.minecraft.network.NetworkManager;

import com.clientm.ClientM;
import com.clientm.module.impl.HitFixModule;

import io.netty.channel.Channel;
import io.netty.channel.ChannelOption;

/**
 * Hit Fix K1, K2 and K3: handles what the server sent at more points of a frame than the game does. Handling is always
 * the game's own, in the order the packets arrived.
 * <ul>
 * <li>K1: right before and right after a frame is put on screen.</li>
 * <li>K2: right after a frame is put on screen, and right before the next one is drawn.</li>
 * <li>K3: as K2. With Multi Drain also right before a frame is put on screen, and between the parts of a frame (world,
 * hand, HUD) when the last time is at least 1 ms ago. With Network Thread see {@link PlayerMoves}.</li>
 * </ul>
 * Everything here runs on the game's thread, called from MixinMinecraft_FramePackets and
 * MixinEntityRenderer_FramePackets.
 */
public final class FramePackets {

    private static final long MIN_GAP = 1_000_000L; // 1 ms
    private static final int MOST_AT_ONCE = 1000; // as the game

    /** Between {@link #beforeDraw} and {@link #beforeShow}; other clears are loading screens and the like. */
    private static boolean drawing;
    private static boolean handling;
    private static long lastHandled;
    private static boolean errorLogged;

    /** Render Mask: the hurt timer frames show, and the player whose real one is put aside while a frame is drawn. */
    private static int shownHurtTime;
    private static boolean ticked = true;
    private static EntityPlayerSP masked;
    private static int realHurtTime;

    private static Channel noDelay;
    private static boolean delayBefore;

    private static boolean wasSwinging = true;

    private FramePackets() {}

    /** The finished frame is about to be put on screen. */
    public static void beforeShow() {
        drawing = false;
        unmask();
        int version = HitFixModule.version();
        boolean k3 = version == HitFixModule.K3;
        // #if MC189
        // #else
        PlayerMoves.update(k3 && HitFixModule.networkThread());
        // #endif
        if (version == HitFixModule.K1 || k3 && HitFixModule.multiDrain()) handle(false);
        if (HitFixModule.betterHitreg()) lookAgain();
    }

    /** The frame was put on screen; the next thing the game does is the next frame, starting with its ticks. */
    public static void afterShow() {
        if (HitFixModule.version() >= HitFixModule.K1) handle(false);
    }

    /** The ticks are done and the next frame is about to be drawn. */
    public static void beforeDraw() {
        boolean k2or3 = HitFixModule.version() >= HitFixModule.K2;
        sendAtOnce(k2or3);
        if (!k2or3) {
            // Whatever is shown first after switching to K2 or K3 is the real timer.
            ticked = true;
            return;
        }
        handle(false);
        drawing = true;
        mask();
    }

    /** Between two parts of a frame. */
    public static void midFrame() {
        if (!drawing || handling || HitFixModule.version() != HitFixModule.K3 || !HitFixModule.multiDrain()) return;
        if (Minecraft.getMinecraft().currentScreen != null || System.nanoTime() - lastHandled < MIN_GAP) return;
        unmask();
        handle(true);
        mask();
    }

    /** The end of a game tick. */
    public static void tick() {
        ticked = true;
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerSP player = mc.thePlayer;
        boolean started = player.isSwingInProgress && !wasSwinging;
        wasSwinging = player.isSwingInProgress;
        if (!started || !HitFixModule.betterSprint() || !player.isSprinting()) return;
        if (mc.objectMouseOver == null || mc.objectMouseOver.entityHit == null) return;
        player.motionX *= 0.8;
        player.motionZ *= 0.8;
        player.setSprinting(false);
    }

    /**
     * @param midFrame part of the frame is already drawn: stops before a packet that swaps the world, which the rest of
     *                 the frame could not deal with; it is handled at the end of the frame
     */
    private static void handle(boolean midFrame) {
        Minecraft mc = Minecraft.getMinecraft();
        // #if MC189
        // $$ if (mc.theWorld == null) WorldSwap.reset();
        // #endif
        if (handling || mc.theWorld == null || mc.thePlayer == null) return;
        // A paused singleplayer game handles nothing until it is unpaused.
        if (mc.currentScreen != null && mc.isSingleplayer() && mc.currentScreen.doesGuiPauseGame()) return;
        handling = true;
        try {
            // #if MC189
            // $$ ((com.clientm.compat.EarlyTasks) mc).clientm$runTasks(MOST_AT_ONCE, midFrame);
            // #else
            NetworkManager network = network(mc);
            if (network == null || !network.isChannelOpen()) return;
            java.util.Queue<?> received = ((com.clientm.mixins.AccessorNetworkManager_Received) network)
                .clientm$getReceivedPackets();
            // Most frames have nothing waiting; the full handling would still flush the connection every time.
            if (received.isEmpty()) return;
            if (!midFrame) {
                network.processReceivedPackets();
                return;
            }
            for (int i = 0; i < MOST_AT_ONCE; i++) {
                net.minecraft.network.Packet next = (net.minecraft.network.Packet) received.peek();
                if (next == null || next instanceof net.minecraft.network.play.server.S07PacketRespawn
                    || next instanceof net.minecraft.network.play.server.S01PacketJoinGame) return;
                PlayerMoves.busy(true);
                received.poll();
                next.processPacket(network.getNetHandler());
            }
            // #endif
        } catch (Throwable t) {
            // This time is skipped; the next one tries again.
            if (!errorLogged) {
                errorLogged = true;
                ClientM.LOG.warn("Hit Fix could not handle packets early", t);
            }
        } finally {
            // #if MC189
            // #else
            PlayerMoves.busy(false);
            // #endif
            handling = false;
            lastHandled = System.nanoTime();
        }
    }

    private static NetworkManager network(Minecraft mc) {
        NetHandlerPlayClient handler = mc.getNetHandler();
        if (handler == null && mc.thePlayer != null) handler = mc.thePlayer.sendQueue;
        return handler == null ? null : handler.getNetworkManager();
    }

    /** Better Hitreg: the game's own check of what the crosshair is on, with its own reach and hitboxes. */
    private static void lookAgain() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null || mc.thePlayer == null || mc.currentScreen != null) return;
        mc.entityRenderer.getMouseOver(1f);
    }

    /**
     * Render Mask: a hit that is handled between two ticks starts the red screen tilt at once, in the middle of the
     * game's movement. Frames keep the old hurt timer until a tick has passed; the real one is back before any tick.
     */
    private static void mask() {
        EntityPlayerSP player = Minecraft.getMinecraft().thePlayer;
        if (player == null) return;
        if (ticked || !HitFixModule.renderMask()) {
            shownHurtTime = player.hurtTime;
            ticked = false;
        }
        if (player.hurtTime == shownHurtTime) return;
        masked = player;
        realHurtTime = player.hurtTime;
        player.hurtTime = shownHurtTime;
    }

    private static void unmask() {
        if (masked == null) return;
        masked.hurtTime = realHurtTime;
        masked = null;
    }

    /**
     * K2 and K3 turn off the connection's wait for more data (Nagle's algorithm), which 1.7.10 leaves on: a hit then
     * goes out at once also when the server has not confirmed the packet before it yet. Other versions put it back.
     */
    private static void sendAtOnce(boolean on) {
        NetworkManager network = on ? network(Minecraft.getMinecraft()) : null;
        Channel channel = network == null ? null : network.channel();
        if (channel == noDelay) return;
        try {
            if (noDelay != null && noDelay.isOpen()) noDelay.config()
                .setOption(ChannelOption.TCP_NODELAY, delayBefore);
            noDelay = channel;
            if (channel == null) return;
            Boolean before = channel.config()
                .getOption(ChannelOption.TCP_NODELAY);
            // Singleplayer has no such option.
            delayBefore = before == null || before;
            if (!delayBefore) channel.config()
                .setOption(ChannelOption.TCP_NODELAY, true);
        } catch (RuntimeException e) {
            ClientM.LOG.debug("Could not change TCP_NODELAY", e);
        }
    }

    /** Whether this is another player, not you. */
    static boolean otherPlayer(Entity entity) {
        return entity instanceof net.minecraft.client.entity.EntityOtherPlayerMP;
    }
}
