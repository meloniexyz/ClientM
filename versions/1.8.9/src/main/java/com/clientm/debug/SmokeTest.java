package com.clientm.debug;

import net.minecraft.client.Minecraft;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import com.clientm.ClientM;

/**
 * Debug only, enabled with -Dclientm.smoke=true. Checks the 1.8.9 build without a person at the keyboard, saving
 * screenshots into screenshots/:
 * <ol>
 * <li>clientm-smoke-title.png: ClientM's title screen;</li>
 * <li>clientm-smoke.png: a flat creative world with the HUD, an enchanted sword (item glint), a named zombie
 * (nametag) and a chat line;</li>
 * <li>clientm-smoke-armour.png: third person from the front, in enchanted armour (armour glint);</li>
 * <li>clientm-smoke-menu.png: the ClientM menu.</li>
 * </ol>
 * Then it quits.
 */
public class SmokeTest {

    public static boolean requested() {
        return Boolean.getBoolean("clientm.smoke");
    }

    private int titleTicks;
    private boolean started;
    private int t;

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (!started && mc.currentScreen != null && mc.currentScreen.getClass().getName().contains("MainMenu")) {
            if (++titleTicks == 40) shot("clientm-smoke-title.png");
            if (titleTicks < 60) return;
            started = true;
            ClientM.LOG.info("Smoke test: opening a test world");
            WorldSettings ws = new WorldSettings(1L, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT);
            ws.enableCommands();
            mc.launchIntegratedServer("clientm-smoke", "clientm-smoke", ws);
        }
        if (mc.thePlayer == null) return;
        // Nobody is at the keyboard: losing focus must not pause the game or the pictures show the pause menu.
        mc.gameSettings.pauseOnLostFocus = false;
        if (mc.currentScreen instanceof net.minecraft.client.gui.GuiIngameMenu && t < 190) mc.displayGuiScreen(null);
        t++;
        if (t < 120) {
            // Face south (towards the zombie summoned 4 blocks that way), looking slightly down.
            mc.thePlayer.rotationYaw = mc.thePlayer.prevRotationYaw = 0f;
            mc.thePlayer.rotationPitch = mc.thePlayer.prevRotationPitch = 10f;
            mc.thePlayer.inventory.currentItem = 0;
        }
        if (t == 40) {
            cmd("/time set 6000");
            cmd("/gamerule doDaylightCycle false");
            // A clear stone platform, so every run sees the same scene whatever the world generated here.
            cmd("/fill ~-8 ~ ~-8 ~8 ~8 ~8 air");
            cmd("/fill ~-8 ~-1 ~-8 ~8 ~-1 ~8 stone");
            cmd("/replaceitem entity @p slot.hotbar.0 diamond_sword 1 0 {ench:[{id:16,lvl:5}]}");
            cmd("/replaceitem entity @p slot.armor.chest diamond_chestplate 1 0 {ench:[{id:0,lvl:4}]}");
            cmd("/replaceitem entity @p slot.armor.head diamond_helmet 1 0 {ench:[{id:0,lvl:4}]}");
            cmd("/summon Zombie ~ ~ ~4 {CustomName:\"ClientM nametag\",CustomNameVisible:1,NoAI:1,Silent:1}");
            cmd("/say ClientM chat on 1.8.9");
        } else if (t == 120) {
            shot("clientm-smoke.png");
            mc.gameSettings.thirdPersonView = 2;
        } else if (t == 150) {
            shot("clientm-smoke-armour.png");
            mc.gameSettings.thirdPersonView = 0;
            mc.displayGuiScreen(new com.clientm.gui.ClientScreen());
        } else if (t == 190) {
            shot("clientm-smoke-menu.png");
            // The game's own option screens, which load classes ClientM's mixins change (the pack screen above all).
            packInFolder(mc);
            options = new net.minecraft.client.gui.GuiOptions(null, mc.gameSettings);
            mc.displayGuiScreen(options);
        } else if (t == 210) {
            shot("clientm-smoke-options.png");
            mc.displayGuiScreen(new net.minecraft.client.gui.GuiScreenResourcePacks(options));
        } else if (t == 240) {
            shot("clientm-smoke-packs.png");
            mc.displayGuiScreen(new net.minecraft.client.gui.GuiVideoSettings(options, mc.gameSettings));
        } else if (t == 260) {
            shot("clientm-smoke-video.png");
            mc.displayGuiScreen(new net.minecraft.client.gui.GuiControls(options, mc.gameSettings));
        } else if (t == 280) {
            shot("clientm-smoke-controls.png");
            ClientM.LOG.info("Smoke test: done");
            mc.shutdown();
        }
    }

    private net.minecraft.client.gui.GuiScreen options;

    /** A pack kept in a folder of its own, so the pack screen shows a folder entry. */
    private static void packInFolder(Minecraft mc) {
        java.io.File pack = new java.io.File(mc.mcDataDir, "resourcepacks/ClientM test folder/Test pack");
        pack.mkdirs();
        try {
            java.nio.file.Files.write(
                new java.io.File(pack, "pack.mcmeta").toPath(),
                "{\"pack\":{\"pack_format\":1,\"description\":\"ClientM smoke test\"}}".getBytes("UTF-8"));
        } catch (java.io.IOException e) {
            ClientM.LOG.warn("Smoke test: could not write the test pack", e);
        }
    }

    private static void cmd(String command) {
        Minecraft.getMinecraft().thePlayer.sendChatMessage(command);
    }

    private static void shot(String name) {
        Minecraft mc = Minecraft.getMinecraft();
        ScreenShotHelper.saveScreenshot(mc.mcDataDir, name, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
        ClientM.LOG.info("Smoke test: saved screenshots/{}", name);
    }
}
