package com.clientm.debug;

import java.io.File;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import com.clientm.ClientM;

/**
 * Debug only, enabled with -Dclientm.smoke=true: opens a flat creative world from the main menu, waits for the HUD to
 * settle, saves a screenshot to screenshots/clientm-smoke.png and quits. Used to check the 1.8.9 port without a person
 * at the keyboard.
 */
public class SmokeTest {

    public static boolean requested() {
        return Boolean.getBoolean("clientm.smoke");
    }

    private boolean started;
    private int inWorldTicks;
    private boolean shot;

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (!started && mc.currentScreen instanceof GuiMainMenu) {
            started = true;
            ClientM.LOG.info("Smoke test: opening a test world");
            WorldSettings ws = new WorldSettings(1L, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT);
            mc.launchIntegratedServer("clientm-smoke", "clientm-smoke", ws);
        }
        if (mc.thePlayer != null && mc.currentScreen == null) inWorldTicks++;
    }

    @SubscribeEvent
    public void onRender(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.END || shot || inWorldTicks < 100) return;
        shot = true;
        Minecraft mc = Minecraft.getMinecraft();
        ScreenShotHelper.saveScreenshot(mc.mcDataDir, "clientm-smoke.png", mc.displayWidth, mc.displayHeight,
            mc.getFramebuffer());
        ClientM.LOG.info("Smoke test: screenshot saved to {}", new File(mc.mcDataDir, "screenshots/clientm-smoke.png"));
        mc.shutdown();
    }
}
