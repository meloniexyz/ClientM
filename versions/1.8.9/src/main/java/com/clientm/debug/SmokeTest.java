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

    /** -Dclientm.bench=true: instead of the screenshots, measure FPS in a fixed scene (see bench()). */
    private static final boolean BENCH = Boolean.getBoolean("clientm.bench");

    private int titleTicks;
    private boolean started;
    private int t;
    private final java.util.List<Integer> fps = new java.util.ArrayList<>();

    /**
     * Benchmark: the same view of the same seed (render distance 8, noon, looking along the terrain) for 20 seconds
     * after 10 seconds to let chunks load. Logs the average and the lowest FPS reading, one reading per second.
     */
    private void bench(Minecraft mc) {
        mc.gameSettings.pauseOnLostFocus = false;
        if (mc.currentScreen instanceof net.minecraft.client.gui.GuiIngameMenu) mc.displayGuiScreen(null);
        t++;
        mc.thePlayer.rotationYaw = mc.thePlayer.prevRotationYaw = 45f;
        mc.thePlayer.rotationPitch = mc.thePlayer.prevRotationPitch = 0f;
        if (t == 20) {
            mc.gameSettings.renderDistanceChunks = 8;
            mc.gameSettings.limitFramerate = 260; // unlimited
            mc.gameSettings.enableVsync = false;
            org.lwjgl.opengl.Display.setVSyncEnabled(false);
            cmd("/time set 6000");
            cmd("/gamerule doDaylightCycle false");
            cmd("/weather clear 100000");
        }
        if (t > 200 && t <= 600 && t % 20 == 0) fps.add(Minecraft.getDebugFPS());
        if (t == 601) {
            long sum = 0;
            int min = Integer.MAX_VALUE;
            for (int f : fps) {
                sum += f;
                min = Math.min(min, f);
            }
            ClientM.LOG.info("Smoke test: BENCH avg={} min={} samples={} all={}", sum / fps.size(), min, fps.size(), fps);
            shot("clientm-bench.png");
            mc.shutdown();
        }
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        // Kangetsu Lyrics costs FPS: off in every test run (not saved)
        com.kangetsulyrics.LyricsSettings lyrics = com.kangetsulyrics.KangetsuLyrics.SETTINGS;
        if (lyrics != null && lyrics.isEnabled()) lyrics.setEnabled(false);
        Minecraft mc = Minecraft.getMinecraft();
        if (!started && mc.currentScreen != null && mc.currentScreen.getClass().getName().contains("MainMenu")) {
            if (++titleTicks == 40) shot("clientm-smoke-title.png");
            if (titleTicks < 60) return;
            started = true;
            ClientM.LOG.info(
                "Smoke test: OpenGL {} on {} ({})",
                org.lwjgl.opengl.GL11.glGetString(org.lwjgl.opengl.GL11.GL_VERSION),
                org.lwjgl.opengl.GL11.glGetString(org.lwjgl.opengl.GL11.GL_RENDERER),
                org.lwjgl.opengl.GL11.glGetString(org.lwjgl.opengl.GL11.GL_VENDOR));
            if (BENCH) {
                // Real terrain from a fixed seed, so every run draws the same world.
                WorldSettings ws = new WorldSettings(1234L, WorldSettings.GameType.CREATIVE, true, false, WorldType.DEFAULT);
                ws.enableCommands();
                mc.launchIntegratedServer("clientm-bench", "clientm-bench", ws);
                return;
            }
            ClientM.LOG.info("Smoke test: opening a test world");
            WorldSettings ws = new WorldSettings(1L, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT);
            ws.enableCommands();
            mc.launchIntegratedServer("clientm-smoke", "clientm-smoke", ws);
        }
        if (mc.thePlayer == null) return;
        if (BENCH) {
            if ("benchfight".equals(System.getenv("CLIENTM_TOUR"))) FightBench.tick(mc);
            else if ("benchfirst".equals(System.getenv("CLIENTM_TOUR"))) FirstUseBench.tick(mc);
            else bench(mc);
            return;
        }
        // Nobody is at the keyboard: losing focus must not pause the game or the pictures show the pause menu.
        mc.gameSettings.pauseOnLostFocus = false;
        if (mc.currentScreen instanceof net.minecraft.client.gui.GuiIngameMenu && t < 190) mc.displayGuiScreen(null);
        if (NametagsTest.running()) {
            NametagsTest.tick(mc);
            return;
        }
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
            if ("effects".equals(System.getenv("CLIENTM_TOUR"))) {
                t = 1000; // the effects test takes over, and quits
                EffectsTest.start();
                return;
            }
            if ("animations".equals(System.getenv("CLIENTM_TOUR"))) {
                t = 1000; // the animations test takes over, and quits
                AnimationsTest.start();
                return;
            }
            if ("nametags".equals(System.getenv("CLIENTM_TOUR"))) {
                t = 1000; // the nametags test takes over, and quits
                NametagsTest.start();
                return;
            }
            if ("fullbright".equals(System.getenv("CLIENTM_TOUR"))) {
                t = 1000; // the Fullbright test takes over, and quits
                FullbrightTest.start();
                return;
            }
            if ("fireheight".equals(System.getenv("CLIENTM_TOUR"))) {
                t = 1000; // the Fire Height test takes over, and quits
                FireHeightTest.start();
                return;
            }
            if ("hitfix".equals(System.getenv("CLIENTM_TOUR"))) {
                t = 1000; // the Hit Fix test takes over, and quits
                HitFixTest.start();
                return;
            }
            if ("aim".equals(System.getenv("CLIENTM_TOUR"))) {
                t = 1000; // the aim test takes over, and quits
                AimTest.start();
                return;
            }
            if ("teamview".equals(System.getenv("CLIENTM_TOUR"))) {
                t = 1000; // the Team View test takes over, and quits
                TeamViewTest.start();
                return;
            }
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
