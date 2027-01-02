package com.clientm.debug;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.storage.SaveFormatComparator;

import com.clientm.ClientM;
import com.clientm.compat.PerformancePreset;
import com.clientm.gui.ClientScreen;
import com.clientm.module.Category;
import com.clientm.module.HudModule;
import com.clientm.module.Module;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/**
 * Developer tool, only active when the CLIENTM_TOUR environment variable is set. It loads the first saved world,
 * walks through every ClientM screen, saves a screenshot of each into the screenshots folder, then closes the game.
 */
public final class ScreenshotTour {

    private final Minecraft mc = Minecraft.getMinecraft();
    private boolean launched;
    private int menuTicks;
    private int step;
    private int wait = String.valueOf(System.getenv("CLIENTM_TOUR"))
        .startsWith("bench") ? 400 : 140;
    private ClientScreen screen;

    /**
     * CLIENTM_WINDOW_DISPLAY=x,y (a point on another monitor, in desktop coordinates): the test window is created there
     * and made exclusive fullscreen (as a player would run it), so test runs use the whole screen without covering the
     * main monitor.
     */
    private void toTestDisplay() {
        String where = System.getenv("CLIENTM_WINDOW_DISPLAY");
        if (where == null || mc.isFullScreen() || System.getenv("CLIENTM_BENCH_WINDOWED") != null) return; // CLIENTM_BENCH_WINDOWED:
                                                                                                           // stay a
                                                                                                           // small
                                                                                                           // window
        try {
            // Exclusive fullscreen, not a borderless window: that is how players run it, so benchmarks measure that.
            module("borderless").setEnabled(false);
            com.clientm.module.impl.BorderlessFullscreenModule.sync();
            // The window was already created on that monitor (com.clientm.vulkan.TestWindow); fullscreen stays there.
            mc.toggleFullscreen();
            ClientM.LOG.info("Test window moved to {} and made exclusive fullscreen", where);
        } catch (Throwable t) {
            ClientM.LOG.error("Could not move the test window", t);
        }
    }

    public static boolean requested() {
        return System.getenv("CLIENTM_TOUR") != null;
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        // Kangetsu Lyrics costs FPS: off in every test run (not saved)
        com.kangetsulyrics.LyricsSettings lyrics = com.kangetsulyrics.KangetsuLyrics.SETTINGS;
        if (lyrics != null && lyrics.isEnabled()) lyrics.setEnabled(false);
        if ("clientmenu".equals(System.getenv("CLIENTM_TOUR"))) {
            clientMenuTour();
            return;
        }
        if ("fullbright".equals(System.getenv("CLIENTM_TOUR")) || "hitfix".equals(System.getenv("CLIENTM_TOUR"))
            || "fireheight".equals(System.getenv("CLIENTM_TOUR"))) {
            clientMenuTour();
            return;
        }
        if ("menus".equals(System.getenv("CLIENTM_TOUR"))) {
            menusTour();
            return;
        }
        if (!launched && packsStarted && !packsDone) {
            packsMenu();
            return;
        }
        if (!launched) {
            if (mc.currentScreen instanceof GuiMainMenu || mc.currentScreen instanceof com.clientm.gui.ClientMainMenu) {
                if ("packs".equals(System.getenv("CLIENTM_TOUR")) && !packsDone) {
                    packsMenu();
                    return;
                }
                if ("accounts".equals(System.getenv("CLIENTM_TOUR"))) {
                    accountsTour();
                    return;
                }
                if (menuTicks == 0) {
                    toTestDisplay();
                    // Benchmark with VSync on: switched on at the menu, so the swapchain change is not measured.
                    if ("1".equals(System.getenv("CLIENTM_TEST_VSYNC"))) mc.gameSettings.enableVsync = true;
                }
                // Give the title screen a moment to draw, photograph it, then load the world.
                if (++menuTicks == 30) shot("00-main-menu");
                if (menuTicks > 34) launchFirstWorld();
            }
            return;
        }
        if (forceHurt && mc.thePlayer != null) mc.thePlayer.hurtTime = 8;
        if (tagged != null) { // the player may be up in the air: keep the test villager from falling away
            tagged.setPosition(tagX, tagY, tagZ);
            tagged.motionX = tagged.motionY = tagged.motionZ = 0;
        }
        if (mc.thePlayer == null || benching || wait-- > 0) return;
        try {
            advance();
        } catch (Throwable t) {
            ClientM.LOG.error("Screenshot tour failed at step {}", step, t);
            mc.shutdown();
        }
    }

    private void launchFirstWorld() {
        launched = true;
        mc.gameSettings.pauseOnLostFocus = false;
        try {
            List<?> saves = mc.getSaveLoader()
                .getSaveList();
            if (saves.isEmpty()) {
                ClientM.LOG.error("Screenshot tour: no saved world to load");
                mc.shutdown();
                return;
            }
            SaveFormatComparator save = (SaveFormatComparator) saves.get(0);
            mc.launchIntegratedServer(save.getFileName(), save.getDisplayName(), null);
        } catch (Throwable t) {
            ClientM.LOG.error("Screenshot tour: could not load a world", t);
            mc.shutdown();
        }
    }

    /** CLIENTM_TOUR=accounts: the account list on the main menu, then a switch to the second account. */
    private void accountsTour() {
        com.clientm.gui.ClientMainMenu menu = mc.currentScreen instanceof com.clientm.gui.ClientMainMenu
            ? (com.clientm.gui.ClientMainMenu) mc.currentScreen
            : null;
        menuTicks++;
        if (menuTicks == 20) shot("accounts-0-closed");
        if (menuTicks == 24 && menu != null) menu.setAccountsOpen(true);
        if (menuTicks == 32) shot("accounts-1-open");
        if (menuTicks == 36) {
            java.util.List<com.clientm.gui.Accounts.Account> list = com.clientm.gui.Accounts.all();
            if (list.size() > 1) com.clientm.gui.Accounts.switchTo(list.get(1));
            if (menu != null) menu.setAccountsOpen(false);
        }
        if (menuTicks == 44) {
            shot("accounts-2-switched");
            com.clientm.ClientM.LOG.info(
                "Accounts tour: session is now {}",
                mc.getSession()
                    .getUsername());
        }
        if (menuTicks == 50) mc.shutdown();
    }

    private net.minecraft.client.gui.GuiScreen menusHome;

    /** CLIENTM_TOUR=menus: photographs the world list, server list, options and video settings, then quits. */
    private void menusTour() {
        if (menusHome == null) {
            if (!(mc.currentScreen instanceof com.clientm.gui.ClientMainMenu)) return;
            menusHome = mc.currentScreen;
        }
        menuTicks++;
        if (menuTicks == 20) mc.displayGuiScreen(new net.minecraft.client.gui.GuiSelectWorld(menusHome));
        if (menuTicks == 30) shot("menus-0-worlds");
        if (menuTicks == 34) mc.displayGuiScreen(new net.minecraft.client.gui.GuiMultiplayer(menusHome));
        if (menuTicks == 44) shot("menus-1-servers");
        if (menuTicks == 48) mc.displayGuiScreen(new net.minecraft.client.gui.GuiOptions(menusHome, mc.gameSettings));
        if (menuTicks == 58) shot("menus-2-options");
        if (menuTicks == 62)
            mc.displayGuiScreen(new net.minecraft.client.gui.GuiVideoSettings(menusHome, mc.gameSettings));
        if (menuTicks == 72) shot("menus-3-video");
        if (menuTicks == 76) mc.displayGuiScreen(new net.minecraft.client.gui.GuiControls(menusHome, mc.gameSettings));
        if (menuTicks == 86) shot("menus-4-controls");
        if (menuTicks == 92) mc.shutdown();
    }

    private int inWorldTicks;

    /**
     * CLIENTM_TOUR=clientmenu: makes a flat creative world, opens the ClientM menu in it, photographs it, quits.
     * CLIENTM_TOUR=fullbright, fireheight or hitfix: hands the same kind of world to that test.
     */
    private void clientMenuTour() {
        if (mc.thePlayer == null) {
            if (!launched && mc.currentScreen instanceof com.clientm.gui.ClientMainMenu && ++menuTicks > 20) {
                launched = true;
                mc.gameSettings.pauseOnLostFocus = false;
                mc.launchIntegratedServer(
                    "ThemeTest",
                    "ThemeTest",
                    new net.minecraft.world.WorldSettings(
                        1L,
                        net.minecraft.world.WorldSettings.GameType.CREATIVE,
                        false,
                        false,
                        net.minecraft.world.WorldType.FLAT));
            }
            return;
        }
        inWorldTicks++;
        if ("fullbright".equals(System.getenv("CLIENTM_TOUR"))) {
            if (inWorldTicks == 120) FullbrightTest.start();
            return;
        }
        if ("fireheight".equals(System.getenv("CLIENTM_TOUR"))) {
            if (inWorldTicks == 120) FireHeightTest.start();
            return;
        }
        if ("hitfix".equals(System.getenv("CLIENTM_TOUR"))) {
            if (inWorldTicks == 120) HitFixTest.start();
            return;
        }
        if (inWorldTicks == 120) mc.displayGuiScreen(new com.clientm.gui.ClientScreen());
        if (inWorldTicks == 135) shot("clientmenu-0-grid");
        if (inWorldTicks == 140) mc.shutdown();
    }

    private void shot(String name) {
        ScreenShotHelper.saveScreenshot(
            mc.mcDataDir,
            "clientm-" + name + ".png",
            mc.displayWidth,
            mc.displayHeight,
            mc.getFramebuffer());
    }

    private Module module(String id) {
        for (Module m : ClientM.modules.all()) if (m.id.equals(id)) return m;
        throw new IllegalStateException("No module " + id);
    }

    /** CLIENTM_TOUR=diag: photograph the HUD with HUD caching and textured backgrounds each on and off. */
    private void diagnose() {
        wait = 50;
        int n = step++;
        if (n == 0) {
            noonAndClear();
            for (HudModule h : ClientM.modules.hud()) h.setEnabled(true);
        }
        if (n >= 1 && n <= 4)
            shot("diag-cache" + ((n - 1) / 2 == 0 ? "On" : "Off") + "-textured" + ((n - 1) % 2 == 0 ? "On" : "Off"));
        if (n >= 4) {
            mc.shutdown();
            return;
        }
        module("hudcaching").setEnabled(n / 2 == 0);
        module("texturedbg").setEnabled(n % 2 == 0);
    }

    // ---- CLIENTM_TOUR=bench: spin the camera once over 20 seconds and record every frame time.
    private boolean benching;
    /** CLIENTM_BENCH_SECONDS: how long the standing benchmarks last after the warm-up. */
    private static final float LENGTH = System.getenv("CLIENTM_BENCH_SECONDS") == null ? 20f
        : Float.parseFloat(System.getenv("CLIENTM_BENCH_SECONDS"));
    /** CLIENTM_REPLAY_AT=seconds: the benchmark saves a replay then, in place of recording all of it. */
    private static final float SAVE_AT = System.getenv("CLIENTM_REPLAY_AT") == null ? 0f
        : Float.parseFloat(System.getenv("CLIENTM_REPLAY_AT"));
    /** CLIENTM_REPLAY_AGAIN=seconds: saves a second replay that long after the first. */
    private static final float SAVE_AGAIN = System.getenv("CLIENTM_REPLAY_AGAIN") == null ? 0f
        : Float.parseFloat(System.getenv("CLIENTM_REPLAY_AGAIN"));
    private boolean replaySaved, replaySavedAgain, aimed;
    private float mouseYaw, mousePitch, aimYaw, aimPitch;
    private float spanStart;
    private int spanFrames;
    /** CLIENTM_TOUR=benchfly: like bench, but flying through new terrain. */
    private static final boolean FLY = "benchfly".equals(System.getenv("CLIENTM_TOUR"));
    private double flyX, flyY, flyZ;
    private long benchStart, lastFrame;
    private boolean benchShot;
    private float baseYaw;
    private final int[] frameNanos = new int[LENGTH > 20f ? 4000000 : 400000];
    private int frames;
    /**
     * Seconds of the scene played before frame times are recorded, so shader, pipeline and texture creation and JIT
     * warm-up stay out of the numbers. CLIENTM_BENCH_WARMUP=seconds overrides it (0: the old behaviour). The fly
     * benchmark always starts at once: its path is timed from the start.
     */
    private static final float WARMUP = FLY ? 0f
        : System.getenv("CLIENTM_BENCH_WARMUP") != null ? Float.parseFloat(System.getenv("CLIENTM_BENCH_WARMUP")) : 5f;

    // ---- CLIENTM_TOUR=dimswap: the "dimension swap" PotPvP servers use between duels (Nether and back several times,
    // then every chunk sent again), then a count of terrain sections that are visible but never got built (holes).
    private long swapStart;
    private int swapStep;
    private final StringBuilder swapReport = new StringBuilder();

    @SubscribeEvent
    public void onSwapTest(TickEvent.RenderTickEvent event) {
        if (swapStart == 0 || event.phase != TickEvent.Phase.END || mc.thePlayer == null) return;
        mc.inGameHasFocus = true;
        if (mc.currentScreen != null && !(mc.currentScreen instanceof net.minecraft.client.gui.GuiDownloadTerrain))
            mc.displayGuiScreen(null);
        double secs = (System.nanoTime() - swapStart) / 1e9;
        if (swapStep == 0 && secs > 4) {
            swapStep = 1;
            swapReport.append("before swap: ")
                .append(holes())
                .append('\n');
            serverSwap();
        } else if (swapStep == 1 && secs > 10) {
            swapStep = 2;
            swapReport.append("6 s after swap 1: ")
                .append(holes())
                .append('\n');
            shot("dimswap-1");
            serverSwap();
        } else if (swapStep == 2 && secs > 16) {
            swapStep = 3;
            swapReport.append("6 s after swap 2: ")
                .append(holes())
                .append('\n');
            shot("dimswap-2");
            try {
                java.nio.file.Files.write(
                    new java.io.File(mc.mcDataDir, "clientm-dimswap.txt").toPath(),
                    swapReport.toString()
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8));
            } catch (java.io.IOException e) {
                ClientM.LOG.error("Could not write the dimension swap result", e);
            }
            ClientM.LOG.info("Dimension swap test:\n{}", swapReport);
            swapStart = 0;
            mc.shutdown();
        }
    }

    /** Sections within 3 chunks that have blocks and are visible to the terrain renderer but are not built. */
    private String holes() {
        Object m;
        java.lang.reflect.Method built, visibleM;
        try {
            Object r = Class.forName("com.gtnewhorizons.angelica.rendering.celeritas.CeleritasWorldRenderer")
                .getMethod("getInstanceOrNull")
                .invoke(null);
            if (r == null) return "no terrain renderer";
            m = r.getClass()
                .getMethod("getRenderSectionManager")
                .invoke(r);
            built = m.getClass()
                .getMethod("isSectionBuilt", int.class, int.class, int.class);
            visibleM = m.getClass()
                .getMethod("isSectionVisible", int.class, int.class, int.class);
        } catch (ReflectiveOperationException e) {
            return "renderer not reachable: " + e;
        }
        int px = (int) Math.floor(mc.thePlayer.posX) >> 4, pz = (int) Math.floor(mc.thePlayer.posZ) >> 4;
        int withBlocks = 0, visible = 0, missing = 0, unbuiltAny = 0, chunks = 0;
        for (int cx = px - 3; cx <= px + 3; cx++) for (int cz = pz - 3; cz <= pz + 3; cz++) {
            net.minecraft.world.chunk.Chunk c = mc.theWorld.getChunkFromChunkCoords(cx, cz);
            if (c == null || c.isEmpty()) continue;
            chunks++;
            net.minecraft.world.chunk.storage.ExtendedBlockStorage[] st = c.getBlockStorageArray();
            for (int sy = 0; sy < st.length; sy++) {
                if (st[sy] == null || st[sy].isEmpty()) continue;
                withBlocks++;
                boolean isBuilt, isVisible;
                try {
                    isBuilt = (Boolean) built.invoke(m, cx, sy, cz);
                    isVisible = (Boolean) visibleM.invoke(m, cx, sy, cz);
                } catch (ReflectiveOperationException e) {
                    return "renderer call failed: " + e;
                }
                if (!isBuilt) unbuiltAny++;
                if (isVisible) {
                    visible++;
                    if (!isBuilt) missing++;
                }
            }
        }
        return String.format(
            "%d chunks loaded, %d sections with blocks, %d visible, %d VISIBLE BUT NOT BUILT, %d not built in all",
            chunks,
            withBlocks,
            visible,
            missing,
            unbuiltAny);
    }

    /** On the server thread: Nether, Overworld, Nether, Overworld... then position and every chunk sent again. */
    private void serverSwap() {
        net.minecraft.server.MinecraftServer server = mc.getIntegratedServer();
        if (server == null) return;
        final net.minecraft.entity.player.EntityPlayerMP p = (net.minecraft.entity.player.EntityPlayerMP) server
            .getConfigurationManager().playerEntityList.get(0);
        cpw.mods.fml.common.FMLCommonHandler.instance()
            .bus()
            .register(new SwapOnServer(p));
    }

    public static final class SwapOnServer {

        private final net.minecraft.entity.player.EntityPlayerMP p;
        private boolean done;

        SwapOnServer(net.minecraft.entity.player.EntityPlayerMP p) {
            this.p = p;
        }

        @SubscribeEvent
        public void onServerTick(TickEvent.ServerTickEvent event) {
            if (done || event.phase != TickEvent.Phase.END) return;
            done = true;
            net.minecraft.world.WorldServer w = p.getServerForPlayer();
            for (int i = 0; i < 3; i++) {
                for (int dim : new int[] { -1, 0 }) p.playerNetServerHandler.sendPacket(
                    new net.minecraft.network.play.server.S07PacketRespawn(
                        dim,
                        w.difficultySetting,
                        w.getWorldInfo()
                            .getTerrainType(),
                        p.theItemInWorldManager.getGameType()));
            }
            p.playerNetServerHandler.setPlayerLocation(p.posX, p.posY, p.posZ, p.rotationYaw, p.rotationPitch);
            // The client has an empty world now: send every chunk around the player again.
            w.getPlayerManager()
                .removePlayer(p);
            w.getPlayerManager()
                .addPlayer(p);
        }
    }

    // ---- CLIENTM_TOUR=blur: motion blur at strength 10, standing still, spinning, then spinning with it off.
    private long blurStart, blurLast;
    private int blurShots;

    @SubscribeEvent
    public void onBlurTest(TickEvent.RenderTickEvent event) {
        if (blurStart == 0 || event.phase != TickEvent.Phase.START || mc.thePlayer == null) return;
        mc.inGameHasFocus = true;
        if (mc.currentScreen != null) mc.displayGuiScreen(null);
        long now = System.nanoTime();
        double secs = (now - blurStart) / 1e9;
        double dt = blurLast == 0 ? 0 : (now - blurLast) / 1e9;
        blurLast = now;
        if (secs > 3 && secs < 7.5) {
            // Spin the camera at 300 degrees a second.
            mc.thePlayer.rotationYaw += (float) (300 * dt);
            mc.thePlayer.prevRotationYaw = mc.thePlayer.rotationYaw;
        }
        if (blurShots == 0 && secs > 2.5) {
            blurShots++;
            shot("blur-1-still");
        } else if (blurShots == 1 && secs > 4.5) {
            blurShots++;
            shot("blur-2-moving");
        } else if (blurShots == 2 && secs > 5) {
            blurShots++;
            module("motionblur").setEnabled(false);
        } else if (blurShots == 3 && secs > 6.5) {
            blurShots++;
            shot("blur-3-moving-off");
        } else if (blurShots == 4 && secs > 8) {
            blurStart = 0;
            mc.shutdown();
        }
    }

    // ---- CLIENTM_TOUR=features: hit marker (attacking real mobs), zoom, Ping & TPS and the custom crosshair.
    private long featureStart, lastAttack, featureQuitAt;
    private double homeX, homeY, homeZ;
    private float homeYaw, homePitch;
    private int attacks, featureStep;
    private boolean markerShot;
    private float zoomRatio;

    @SubscribeEvent
    public void onFeatureTest(TickEvent.RenderTickEvent event) {
        if ((featureStart == 0 && featureQuitAt == 0) || event.phase != TickEvent.Phase.END || mc.thePlayer == null)
            return;
        mc.inGameHasFocus = true;
        if (mc.currentScreen != null) mc.displayGuiScreen(null);
        double secs = (System.nanoTime() - featureStart) / 1e9;
        if (secs > 3 && secs < 9 && System.nanoTime() - lastAttack > 600_000_000L) {
            net.minecraft.entity.Entity target = null;
            double best = 32 * 32;
            for (Object o : mc.theWorld.loadedEntityList) {
                if (!(o instanceof net.minecraft.entity.EntityLiving)) continue;
                net.minecraft.entity.Entity e = (net.minecraft.entity.Entity) o;
                double d = e.getDistanceSqToEntity(mc.thePlayer);
                if (d < best) {
                    best = d;
                    target = e;
                }
            }
            if (target != null) {
                // Step up to it (they wander) and face it, as a player would.
                double dx = mc.thePlayer.posX - target.posX, dz = mc.thePlayer.posZ - target.posZ;
                double len = Math.max(0.01, Math.sqrt(dx * dx + dz * dz));
                mc.thePlayer.setPosition(
                    target.posX + dx / len * 2,
                    target.posY + mc.thePlayer.yOffset,
                    target.posZ + dz / len * 2);
                mc.thePlayer.rotationYaw = (float) Math.toDegrees(Math.atan2(-dx, dz)) + 180f;
                mc.thePlayer.rotationPitch = 10f;
                mc.thePlayer.swingItem();
                mc.playerController.attackEntity(mc.thePlayer, target);
                attacks++;
            }
            lastAttack = System.nanoTime();
        }
        if (!markerShot && com.clientm.module.impl.HitMarkerModule.shown > 0) {
            markerShot = true;
            shot("features-hitmarker");
        }
        int zoomKey = com.clientm.module.impl.ZoomModule.keyCode();
        if (secs > 9.5 && featureStep == 0) {
            featureStep = 1;
            net.minecraft.client.settings.KeyBinding.setKeyBindState(zoomKey, true);
        }
        if (secs > 10.5 && featureStep == 1) {
            featureStep = 2;
            zoomRatio = com.clientm.module.impl.ZoomModule.fov(70f) / 70f;
            shot("features-zoom");
        }
        if (secs > 11 && featureStep == 2) {
            featureStep = 3;
            net.minecraft.client.settings.KeyBinding.setKeyBindState(zoomKey, false);
        }
        if (secs > 12 && featureStep == 3) {
            featureStep = 4;
            float after = com.clientm.module.impl.ZoomModule.fov(70f) / 70f;
            String report = String.format(
                "attacks %d, hit markers shown %d%nzoom: fov x%.3f while held, x%.3f after release%nping & tps shows: %s%n",
                attacks,
                com.clientm.module.impl.HitMarkerModule.shown,
                zoomRatio,
                after,
                com.clientm.module.impl.ServerInfoModule.shownText());
            ClientM.LOG.info("Feature test:\n{}", report);
            try {
                java.nio.file.Files.write(
                    new java.io.File(mc.mcDataDir, "clientm-features.txt").toPath(),
                    report.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            } catch (java.io.IOException e) {
                ClientM.LOG.error("Could not write the feature test result", e);
            }
            featureStart = 0;
            if (mc.getIntegratedServer() != null) {
                MobSpawner cleaner = new MobSpawner(0, 0, 0, 0);
                cleaner.clearFirst = true;
                cpw.mods.fml.common.FMLCommonHandler.instance()
                    .bus()
                    .register(cleaner);
            }
            mc.thePlayer.setPositionAndRotation(homeX, homeY, homeZ, homeYaw, homePitch);
            featureQuitAt = System.nanoTime() + 1_000_000_000L;
        }
        if (featureQuitAt != 0 && System.nanoTime() > featureQuitAt) {
            featureQuitAt = 0;
            mc.shutdown();
        }
    }

    @SubscribeEvent
    public void onRender(TickEvent.RenderTickEvent event) {
        if (!benching || event.phase != TickEvent.Phase.START || mc.thePlayer == null) return;
        if (mc.currentScreen != null) {
            // A key meant for another program opened a menu: the numbers are off, so say so.
            ClientM.LOG.warn("Benchmark disturbed: closed {}", mc.currentScreen);
            mc.displayGuiScreen(null);
        }
        long now = System.nanoTime();
        if (benchStart == 0) {
            benchStart = now;
            lastFrame = now;
            baseYaw = mc.thePlayer.rotationYaw;
            return;
        }
        float secs = (now - benchStart) / 1e9f;
        if (PROFILE && secs >= WARMUP) profileWanted = true;
        if (secs >= WARMUP && frames < frameNanos.length)
            frameNanos[frames++] = (int) Math.min(Integer.MAX_VALUE, now - lastFrame);
        lastFrame = now;
        watched = now;
        // CLIENTM_BENCH_SHOT=seconds: one screenshot that far into the benchmark (to compare renderers).
        String shotAt = System.getenv("CLIENTM_BENCH_SHOT");
        if (shotAt != null && !benchShot && secs >= Float.parseFloat(shotAt)) {
            benchShot = true;
            shot("bench-" + shotAt + "s");
        }
        if (FLY) {
            // Fly out in a straight line for 10 seconds and back for 10, so new chunks load the whole time.
            if (flyY == 0) {
                flyX = mc.thePlayer.posX;
                flyZ = mc.thePlayer.posZ;
                flyY = 110;
            }
            double along = (secs < 10f ? secs : 20f - secs) * 28.0;
            mc.thePlayer.capabilities.isFlying = true;
            mc.thePlayer.motionX = mc.thePlayer.motionY = mc.thePlayer.motionZ = 0;
            mc.thePlayer.setPosition(flyX + along, flyY, flyZ);
            mc.thePlayer.rotationYaw = mc.thePlayer.prevRotationYaw = secs < 10f ? -90f : 90f;
            mc.thePlayer.rotationPitch = mc.thePlayer.prevRotationPitch = 15f;
            if (secs >= 20f + WARMUP) finishBench(secs - WARMUP);
            return;
        }
        // Four exchanges a second: the camera player swings and is hit, the fighters swing, half of them are hit.
        if (!fighters.isEmpty() && (int) (secs * 4f) != fightBeat) {
            fightBeat = (int) (secs * 4f);
            mc.thePlayer.inventory.mainInventory[mc.thePlayer.inventory.currentItem] = new net.minecraft.item.ItemStack(
                net.minecraft.init.Items.diamond_sword);
            // CLIENTM_FIGHT_OFF switches parts of the fight off to see what each one costs:
            // w swings, h hits on the camera player, e hits on fighters, p particles, s sounds.
            String off = System.getenv("CLIENTM_FIGHT_OFF");
            if (off == null) off = "";
            boolean swings = off.indexOf('w') < 0, sounds = off.indexOf('s') < 0;
            if (swings) mc.thePlayer.swingItem();
            if ((fightBeat & 1) == 0 && off.indexOf('h') < 0) {
                mc.thePlayer.hurtTime = mc.thePlayer.maxHurtTime = 10;
                mc.thePlayer.attackedAtYaw = 0f;
                if (sounds) mc.theWorld.playSound(
                    mc.thePlayer.posX,
                    mc.thePlayer.posY,
                    mc.thePlayer.posZ,
                    "game.player.hurt",
                    1f,
                    1f,
                    false);
            }
            for (int i = 0; i < fighters.size(); i++) {
                net.minecraft.client.entity.EntityOtherPlayerMP f = fighters.get(i);
                if (swings) f.swingItem();
                if ((i + fightBeat) % 2 != 0) continue;
                if (off.indexOf('e') < 0) f.hurtTime = f.maxHurtTime = 10;
                if (off.indexOf('p') < 0) {
                    // What a critical hit with a Sharpness sword throws off.
                    mc.effectRenderer.addEffect(new net.minecraft.client.particle.EntityCrit2FX(mc.theWorld, f));
                    mc.effectRenderer
                        .addEffect(new net.minecraft.client.particle.EntityCrit2FX(mc.theWorld, f, "magicCrit"));
                }
                if (sounds) mc.theWorld.playSound(f.posX, f.posY, f.posZ, "game.player.hurt", 1f, 1f, false);
            }
        }
        // Only on request: saving a screenshot takes a fraction of a second, which would show up in the numbers.
        if (!fighters.isEmpty() && fightShot == 0 && secs > 3f && System.getenv("CLIENTM_FIGHT_SHOT") != null) {
            fightShot = 1;
            shot("fight-" + System.getenv("CLIENTM_BENCH_LABEL"));
        }
        // The camera turns by itself; what the mouse adds to that stays, as while playing.
        if (aimed) {
            mouseYaw += mc.thePlayer.rotationYaw - aimYaw;
            mousePitch = Math.max(-8f, Math.min(8f, mousePitch + mc.thePlayer.rotationPitch - aimPitch));
        }
        aimed = true;
        aimYaw = baseYaw + secs * 18f + mouseYaw;
        aimPitch = 10f + mousePitch;
        mc.thePlayer.rotationYaw = mc.thePlayer.prevRotationYaw = aimYaw;
        mc.thePlayer.rotationPitch = mc.thePlayer.prevRotationPitch = aimPitch;
        if (SAVE_AGAIN > 0f && replaySaved && !replaySavedAgain && secs >= SAVE_AT + SAVE_AGAIN) {
            replaySavedAgain = true;
            com.clientm.module.impl.MeClipseModule.saveReplay();
        }
        if (SAVE_AT > 0f && !replaySaved && secs >= SAVE_AT) {
            replaySaved = true;
            ClientM.LOG.info("MeClipse: {}", com.clientm.module.impl.MeClipseModule.status());
            for (com.clientm.setting.Setting e : com.clientm.module.impl.MeClipseModule.get()
                .tab(5))
                if (e instanceof com.clientm.setting.InfoSetting)
                    ClientM.LOG.info("MeClipse estimate: {}", ((com.clientm.setting.InfoSetting) e).text.get());
            com.clientm.module.impl.MeClipseModule.saveReplay();
        }
        // Longer runs also log the FPS of every 5 seconds, to see what starting another program changes.
        if (LENGTH > 20f) {
            spanFrames++;
            if (secs - spanStart >= 5f) {
                ClientM.LOG
                    .info("Benchmark at {} s: {} fps", Math.round(secs), Math.round(spanFrames / (secs - spanStart)));
                spanStart = secs;
                spanFrames = 0;
            }
        }
        if (secs >= LENGTH + WARMUP) finishBench(secs - WARMUP);
    }

    private final java.util.List<net.minecraft.client.entity.EntityOtherPlayerMP> fighters = new java.util.ArrayList<>();
    private int fightShot;
    private int fightBeat = -1;

    /**
     * CLIENTM_TOUR=benchfight: the bench spin with eight players in enchanted diamond armour standing around the
     * camera, half of them flashing as if hit. They exist on the client only.
     */
    private void spawnFighters() {
        net.minecraft.item.Item[] kit = { net.minecraft.init.Items.diamond_sword,
            net.minecraft.init.Items.diamond_boots, net.minecraft.init.Items.diamond_leggings,
            net.minecraft.init.Items.diamond_chestplate, net.minecraft.init.Items.diamond_helmet };
        // CLIENTM_FIGHT_COUNT sets how many fighters; CLIENTM_FIGHT_KIT strips parts of them to see what each costs:
        // a no armour, i no held sword, g no enchant glint.
        String kitOff = System.getenv("CLIENTM_FIGHT_KIT");
        if (kitOff == null) kitOff = "";
        int count = 8;
        try {
            count = Integer.parseInt(System.getenv("CLIENTM_FIGHT_COUNT"));
        } catch (Exception ignored) {}
        for (int i = 0; i < count; i++) {
            double angle = i * Math.PI / 4 + (i / 8) * 0.39;
            double radius = 4 + (i / 8) * 2;
            net.minecraft.client.entity.EntityOtherPlayerMP p = new net.minecraft.client.entity.EntityOtherPlayerMP(
                mc.theWorld,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "Fighter" + i));
            p.setPositionAndRotation(
                mc.thePlayer.posX + Math.cos(angle) * radius,
                mc.thePlayer.boundingBox.minY,
                mc.thePlayer.posZ + Math.sin(angle) * radius,
                (float) Math.toDegrees(angle) + 90f,
                0f);
            for (int slot = 0; slot < kit.length; slot++) {
                if (kitOff.indexOf(slot == 0 ? 'i' : 'a') >= 0) continue;
                net.minecraft.item.ItemStack stack = new net.minecraft.item.ItemStack(kit[slot]);
                if (kitOff.indexOf('g') < 0) stack.addEnchantment(net.minecraft.enchantment.Enchantment.unbreaking, 1);
                p.setCurrentItemOrArmor(slot, stack);
            }
            mc.theWorld.addEntityToWorld(-1000 - i, p);
            fighters.add(p);
        }
    }

    /**
     * CLIENTM_FIGHT_MOBS=n: n real zombie pigmen on the built-in server around the camera, so the client also has
     * entity packets, sounds and per-entity mod hooks to deal with, as on a busy server.
     */
    private void spawnMobs() {
        int count;
        try {
            count = Integer.parseInt(System.getenv("CLIENTM_FIGHT_MOBS"));
        } catch (Exception e) {
            return;
        }
        if (mc.getIntegratedServer() == null || count <= 0) return;
        MobSpawner spawner = new MobSpawner(count, mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ);
        spawner.clearFirst = true; // the world is saved: earlier runs' mobs must not pile up
        cpw.mods.fml.common.FMLCommonHandler.instance()
            .bus()
            .register(spawner);
    }

    /** Runs once on the server thread, where spawning is safe. */
    public static final class MobSpawner {

        private final int count;
        private final double x, y, z;
        private boolean done;

        MobSpawner(int count, double x, double y, double z) {
            this.count = count;
            this.x = x;
            this.y = y;
            this.z = z;
        }

        /** Removes earlier test mobs first, so repeated tests do not pile them up in the saved world. */
        boolean clearFirst;

        @cpw.mods.fml.common.eventhandler.SubscribeEvent
        public void onServerTick(cpw.mods.fml.common.gameevent.TickEvent.ServerTickEvent event) {
            if (done) return;
            done = true;
            net.minecraft.world.World world = net.minecraft.server.MinecraftServer.getServer().worldServers[0];
            if (clearFirst) clearTestMobs(world);
            for (int i = 0; i < count; i++) {
                double angle = i * 2.399963; // golden angle: an even spiral
                double radius = 3 + Math.sqrt(i) * 1.5;
                net.minecraft.entity.monster.EntityPigZombie mob = new net.minecraft.entity.monster.EntityPigZombie(
                    world);
                mob.setLocationAndAngles(x + Math.cos(angle) * radius, y, z + Math.sin(angle) * radius, 0f, 0f);
                mob.setCurrentItemOrArmor(0, new net.minecraft.item.ItemStack(net.minecraft.init.Items.golden_sword));
                world.spawnEntityInWorld(mob);
            }
        }
    }

    /** CLIENTM_TOUR=chat: stacked repeats, timestamps, longer history and hiding the chat. */
    private void chatTest() {
        wait = 20;
        net.minecraft.client.gui.GuiNewChat chat = mc.ingameGUI.getChatGUI();
        Module m = module("chat");
        switch (step++) {
            case 0: {
                noonAndClear();
                m.setEnabled(true);
                if ("1".equals(System.getenv("CLIENTM_NO_HUD_CACHE"))) module("hudcaching").setEnabled(false);
                setBool(m, "show", true);
                setBool(m, "timestamps", false);
                setBool(m, "stack", true);
                chat.clearChatMessages();
                for (int i = 0; i < 3; i++) chat.printChatMessage(new net.minecraft.util.ChatComponentText("hello"));
                chat.printChatMessage(new net.minecraft.util.ChatComponentText("world"));
                return;
            }
            case 1: {
                java.util.List<?> lines = chatLines(chat);
                String first = lines.size() > 1 ? lineText(lines.get(1)) : "?";
                chatReport.append("stack: ")
                    .append(lines.size())
                    .append(" lines, first = '")
                    .append(first)
                    .append("'\n");
                shot("chat-1-stacked");
                setBool(m, "timestamps", true);
                chat.printChatMessage(new net.minecraft.util.ChatComponentText("timed"));
                return;
            }
            case 2: {
                chatReport.append("timestamp: '")
                    .append(lineText(chatLines(chat).get(0)))
                    .append("'\n");
                setBool(m, "timestamps", false);
                for (int i = 0; i < 250; i++)
                    chat.printChatMessage(new net.minecraft.util.ChatComponentText("line " + i));
                chatReport.append("history: ")
                    .append(chatLines(chat).size())
                    .append(" lines kept\n");
                setBool(m, "show", false);
                return;
            }
            case 3:
                shot("chat-2-hidden");
                setBool(m, "background", true);
                setBool(m, "shadow", false);
                chat.printChatMessage(new net.minecraft.util.ChatComponentText("background on, no shadow"));
                chatReport.append("hidden: visible() = ")
                    .append(com.clientm.module.impl.ChatModule.visible())
                    .append('\n');
                setBool(m, "show", true);
                return;
            case 4: {
                shot("chat-3-plain");
                setBool(m, "background", false);
                setBool(m, "shadow", true);
                try {
                    java.nio.file.Files.write(
                        new java.io.File(mc.mcDataDir, "clientm-chat.txt").toPath(),
                        chatReport.toString()
                            .getBytes(java.nio.charset.StandardCharsets.UTF_8));
                } catch (java.io.IOException e) {
                    ClientM.LOG.error("Could not write the chat test result", e);
                }
                ClientM.LOG.info("Chat test:\n{}", chatReport);
                mc.shutdown();
            }
        }
    }

    private final StringBuilder chatReport = new StringBuilder();

    private static void setBool(Module m, String id, boolean v) {
        for (com.clientm.setting.Setting s : m.settings)
            if (s.id.equals(id)) ((com.clientm.setting.BoolSetting) s).value = v;
        m.onSettingsChanged();
    }

    private static java.util.List<?> chatLines(net.minecraft.client.gui.GuiNewChat chat) {
        try {
            java.lang.reflect.Field f = net.minecraft.client.gui.GuiNewChat.class.getDeclaredField("chatLines");
            f.setAccessible(true);
            return (java.util.List<?>) f.get(chat);
        } catch (ReflectiveOperationException e) {
            return java.util.Collections.emptyList();
        }
    }

    private static String lineText(Object line) {
        return ((net.minecraft.client.gui.ChatLine) line).func_151461_a()
            .getUnformattedText();
    }

    /** Logs how Angelica's GL state manager sees the game thread (which context lookup path it takes). */
    static void glsmDiag() {
        if ("1".equals(System.getenv("CLIENTM_NO_HUD_CACHE")))
            for (Module m : ClientM.modules.all()) if (m.id.equals("hudcaching")) m.setEnabled(false);
        try {
            Class<?> c = Class.forName("com.gtnewhorizons.angelica.glsm.GLStateManager");
            StringBuilder b = new StringBuilder(
                "GLSM diag: current=" + Thread.currentThread()
                    .getName());
            for (String f : new String[] { "MainThread", "workerContextsActive", "workerContextCount", "splashComplete",
                "drawableGLHolder", "mainCtx", "primaryContext" }) {
                java.lang.reflect.Field fl = c.getDeclaredField(f);
                fl.setAccessible(true);
                Object v = fl.get(null);
                b.append(", ")
                    .append(f)
                    .append('=')
                    .append(
                        v instanceof Thread ? ((Thread) v).getName() + (v == Thread.currentThread() ? "(this)" : "")
                            : String.valueOf(v));
            }
            java.lang.reflect.Field tl = c.getDeclaredField("tlWorkerContext");
            tl.setAccessible(true);
            Object mine = ((ThreadLocal<?>) tl.get(null)).get();
            java.lang.reflect.Field pf = c.getDeclaredField("primaryContext");
            pf.setAccessible(true);
            b.append(", thisThreadWorkerCtx=")
                .append(mine)
                .append(mine == pf.get(null) ? "(primary)" : "");
            ClientM.LOG.info(b.toString());
        } catch (Throwable t) {
            ClientM.LOG.warn("GLSM diag failed", t);
        }
    }

    /** Removes every zombie pigman (the test mob) from the loaded world. */
    static int clearTestMobs(net.minecraft.world.World world) {
        int removed = 0;
        for (Object o : new java.util.ArrayList<Object>(world.loadedEntityList)) {
            if (o instanceof net.minecraft.entity.monster.EntityPigZombie) {
                ((net.minecraft.entity.Entity) o).setDead();
                removed++;
            }
        }
        ClientM.LOG.info("Removed {} test mobs", removed);
        return removed;
    }

    /** Benchmarks must not depend on the weather the world happens to have: rain alone costs hundreds of FPS. */
    private void noonAndClear() {
        if (mc.getIntegratedServer() == null) return;
        net.minecraft.world.WorldServer world = mc.getIntegratedServer().worldServers[0];
        // CLIENTM_BENCH_TIME: another time of day (18000 = midnight), to check lighting.
        long time = 6000L;
        try {
            time = Long.parseLong(System.getenv("CLIENTM_BENCH_TIME"));
        } catch (Exception ignored) {}
        world.setWorldTime(time);
        world.getWorldInfo()
            .setRaining(false);
        world.getWorldInfo()
            .setThundering(false);
        world.getWorldInfo()
            .setRainTime(1000000);
        world.getWorldInfo()
            .setThunderTime(1000000);
    }

    /**
     * CLIENTM_BENCH_PROFILE: after the warm-up, Minecraft's own profiler times every named section of the frame, and
     * the tree is logged and written to clientm-profile.txt when the benchmark ends. The profiler costs frames itself,
     * so compare shares within one run, not its FPS with other runs.
     */
    private static final boolean PROFILE = System.getenv("CLIENTM_BENCH_PROFILE") != null;
    private static boolean profileWanted, profileStarted;
    private static long profileFrames;

    /**
     * Called at the end of every game loop, where no profiler section is open: switching the profiler on anywhere else
     * leaves a section unclosed. Vanilla switches it off again in the middle of each loop (F3's chart is off), so it
     * covers each loop's main part (ticks and the frame) and leaves out the display update that ends it.
     */
    public static void endOfGameLoop(net.minecraft.client.Minecraft mc) {
        if (!profileWanted) return;
        if (!profileStarted) {
            profileStarted = true;
            mc.mcProfiler.clearProfiling();
        } else profileFrames++;
        mc.mcProfiler.profilingEnabled = true;
    }

    private void dumpProfile() {
        net.minecraft.profiler.Profiler prof = mc.mcProfiler;
        profileWanted = false;
        long rootNs = 0;
        try {
            java.lang.reflect.Field f = net.minecraft.profiler.Profiler.class.getDeclaredField("profilingMap");
            f.setAccessible(true);
            Object v = ((java.util.Map<?, ?>) f.get(prof)).get("root");
            if (v instanceof Long) rootNs = (Long) v;
        } catch (Throwable ignored) {}
        double usPerFrame = profileFrames == 0 ? 0 : rootNs / 1e3 / profileFrames;
        StringBuilder sb = new StringBuilder();
        sb.append(
            String.format(
                java.util.Locale.ROOT,
                "Profile of %s: %d frames, root %.1f us per frame%n",
                System.getenv("CLIENTM_BENCH_LABEL"),
                profileFrames,
                usPerFrame));
        dumpSection(prof, "root", 0, usPerFrame, sb);
        ClientM.LOG.info(sb.toString());
        try {
            java.nio.file.Files.write(
                new java.io.File(mc.mcDataDir, "clientm-profile.txt").toPath(),
                sb.toString()
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8),
                java.nio.file.StandardOpenOption.CREATE,
                java.nio.file.StandardOpenOption.APPEND);
        } catch (java.io.IOException e) {
            ClientM.LOG.error("Could not write the profile", e);
        }
    }

    private static void dumpSection(net.minecraft.profiler.Profiler prof, String path, int depth, double rootUs,
        StringBuilder sb) {
        if (depth > 8) return;
        java.util.List<net.minecraft.profiler.Profiler.Result> list = prof.getProfilingData(path);
        // The first entry is the section itself; the others are its parts, largest first.
        for (int i = 1; i < list.size(); i++) {
            net.minecraft.profiler.Profiler.Result r = list.get(i);
            if (r.field_76330_b < 0.3) continue;
            for (int d = 0; d <= depth; d++) sb.append("  ");
            sb.append(
                String.format(
                    java.util.Locale.ROOT,
                    "%-28s %6.2f%%  %7.1f us%n",
                    r.field_76331_c,
                    r.field_76330_b,
                    r.field_76330_b / 100.0 * rootUs));
            if (!"unspecified".equals(r.field_76331_c))
                dumpSection(prof, path + "." + r.field_76331_c, depth + 1, rootUs, sb);
        }
    }

    private void finishBench(float secs) {
        if (PROFILE) dumpProfile();
        benching = false;
        System.clearProperty("clientm.benching");
        int[] sorted = java.util.Arrays.copyOf(frameNanos, frames);
        java.util.Arrays.sort(sorted);
        String line = String.format(
            java.util.Locale.ROOT,
            "%-28s java %-10s avg %7.1f fps   1%% low %7.1f   0.1%% low %7.1f   worst frame %5.1f ms   frames %d",
            String.valueOf(System.getenv("CLIENTM_BENCH_LABEL")),
            System.getProperty("java.version"),
            frames / secs,
            lowFps(sorted, 0.01),
            lowFps(sorted, 0.001),
            sorted[frames - 1] / 1e6,
            frames);
        ClientM.LOG.info("Benchmark: {}", line);
        try {
            java.nio.file.Files.write(
                new java.io.File(mc.mcDataDir, "clientm-bench.txt").toPath(),
                (line + System.lineSeparator()).getBytes(java.nio.charset.StandardCharsets.UTF_8),
                java.nio.file.StandardOpenOption.CREATE,
                java.nio.file.StandardOpenOption.APPEND);
        } catch (java.io.IOException e) {
            ClientM.LOG.error("Could not write benchmark result", e);
        }
        mc.shutdown();
    }

    /** FPS of the slowest share of frames (0.01 = the "1% low"). */
    private static double lowFps(int[] sorted, double share) {
        int n = Math.max(1, (int) (sorted.length * share));
        long sum = 0;
        for (int i = sorted.length - n; i < sorted.length; i++) sum += sorted[i];
        return 1e9 / (sum / (double) n);
    }

    /** CLIENTM_TOUR=hit: third-person view of the player mid-hit, with a green hit colour, then one picture. */
    private void hitTest() {
        wait = 40;
        if (step++ == 0) {
            noonAndClear();
            Module m = module("hitcolour");
            for (com.clientm.setting.Setting s : m.settings) {
                if (s instanceof com.clientm.setting.IntSetting) ((com.clientm.setting.IntSetting) s)
                    .set(s.id.equals("green") ? 255 : s.id.equals("strength") ? 60 : 0);
            }
            m.setEnabled(true);
            mc.gameSettings.thirdPersonView = 2;
            forceHurt = true;
            return;
        }
        shot("hit-colour");
        mc.gameSettings.thirdPersonView = 0;
        mc.shutdown();
    }

    private boolean forceHurt;

    /** CLIENTM_TOUR=world: the Low preset as it comes, then without foliage, then with fog back on. */
    private void worldTest() {
        wait = 120;
        switch (step++) {
            case 0:
                noonAndClear();
                PerformancePreset.LOW.apply();
                break;
            case 1:
                shot("world-1-low-preset");
                com.clientm.module.impl.HideFoliageModule.set(true);
                break;
            case 2:
                shot("world-2-foliage-hidden");
                com.clientm.module.impl.NoFogModule.set(false);
                break;
            case 3:
                shot("world-3-fog-on");
                PerformancePreset.POTATO.apply(); // render distance 2, so fog would sit right in front
                break;
            case 4:
                shot("world-4-potato-no-fog");
                com.clientm.module.impl.NoFogModule.set(false);
                break;
            default:
                shot("world-5-potato-fog-on");
                mc.shutdown();
        }
    }

    private net.minecraft.entity.Entity tagged;
    private double tagX, tagY, tagZ;

    /** CLIENTM_TOUR=nametag: a named villager seen as vanilla, with Textured Backgrounds, then with the box hidden. */
    private void nametagTest() {
        wait = 40;
        Module m = module("texturedbg");
        Module cache = module("nametagcache");
        switch (step++) {
            case 0:
                net.minecraft.world.WorldServer world = mc.getIntegratedServer().worldServers[0];
                world.setWorldTime(6000L);
                m.setEnabled(false);
                cache.setEnabled(false);
                mc.thePlayer.rotationPitch = mc.thePlayer.prevRotationPitch = 0f;
                net.minecraft.util.Vec3 look = mc.thePlayer.getLookVec();
                net.minecraft.entity.passive.EntityVillager v = new net.minecraft.entity.passive.EntityVillager(world);
                v.setCustomNameTag("§cRed §fNametag §aTest");
                v.setAlwaysRenderNameTag(true);
                tagX = mc.thePlayer.posX + look.xCoord * 3;
                tagY = mc.thePlayer.boundingBox.minY - 1;
                tagZ = mc.thePlayer.posZ + look.zCoord * 3;
                v.setPosition(tagX, tagY, tagZ);
                world.spawnEntityInWorld(v);
                tagged = v;
                break;
            case 1:
                shot("nametag-1-vanilla");
                cache.setEnabled(true);
                break;
            case 2:
                shot("nametag-2-cached");
                m.setEnabled(true);
                for (com.clientm.setting.Setting s : m.settings)
                    if (s.id.equals("hideNametagBox")) ((com.clientm.setting.BoolSetting) s).value = true;
                break;
            default:
                shot("nametag-3-cached-box-hidden");
                for (com.clientm.setting.Setting s : m.settings)
                    if (s.id.equals("hideNametagBox")) ((com.clientm.setting.BoolSetting) s).value = false;
                m.setEnabled(false);
                tagged.setDead();
                mc.shutdown();
        }
    }

    /** CLIENTM_TOUR=glass: a small glass wall in front of the player, vanilla and then with Clear Glass. */
    private void glassTest() {
        wait = 60;
        Module m = module("clearglass");
        net.minecraft.world.WorldServer world = mc.getIntegratedServer().worldServers[0];
        int n = step++;
        if (n == 0) {
            world.setWorldTime(6000L);
            m.setEnabled(false);
            mc.thePlayer.rotationPitch = mc.thePlayer.prevRotationPitch = 0f;
            net.minecraft.util.Vec3 look = mc.thePlayer.getLookVec();
            glassX = (int) Math.floor(mc.thePlayer.posX + look.xCoord * 3);
            glassY = (int) Math.floor(mc.thePlayer.posY) - 1;
            glassZ = (int) Math.floor(mc.thePlayer.posZ + look.zCoord * 3);
        }
        if (n == 0 || n == 3) {
            // A 3x3x3 block of glass with one stained corner column, removed again at the end.
            for (int x = -1; x <= 1; x++) for (int y = -1; y <= 1; y++) for (int z = -1; z <= 1; z++) {
                net.minecraft.block.Block b = n == 3 ? net.minecraft.init.Blocks.air
                    : x == 1 && z == 1 ? net.minecraft.init.Blocks.stained_glass : net.minecraft.init.Blocks.glass;
                world.setBlock(glassX + x, glassY + y, glassZ + z, b, b == net.minecraft.init.Blocks.air ? 0 : 14, 3);
            }
        }
        if (n == 1) {
            shot("glass-1-vanilla");
            m.setEnabled(true);
            mc.refreshResources();
        }
        if (n == 2) shot("glass-2-clear");
        if (n == 3) m.setEnabled(false);
        if (n == 4) mc.shutdown();
    }

    private boolean packsStarted, packsDone;
    private int packTicks;
    private net.minecraft.client.gui.GuiScreen packsMenu;

    /** CLIENTM_TOUR=packs: the resource pack screen at the top, inside a folder and inside a folder in it. */
    private void packsMenu() {
        java.io.File root = mc.getResourcePackRepository()
            .getDirResourcepacks();
        int t = ++packTicks;
        if (t == 20) {
            packsStarted = true;
            packsMenu = mc.currentScreen;
            mc.displayGuiScreen(new net.minecraft.client.gui.GuiScreenResourcePacks(packsMenu));
        }
        if (t == 40) shot("packs-1-top");
        if (t == 44) ((com.clientm.gui.PackFolderEntry.Opener) mc.currentScreen)
            .clientm$openFolder(new java.io.File(root, "PvP Packs"));
        if (t == 60) shot("packs-2-folder");
        if (t == 64) ((com.clientm.gui.PackFolderEntry.Opener) mc.currentScreen)
            .clientm$openFolder(new java.io.File(root, "PvP Packs/Old"));
        if (t == 80) shot("packs-3-subfolder");
        if (t == 84) {
            packsDone = true;
            mc.displayGuiScreen(packsMenu);
            launchFirstWorld();
        }
    }

    /** Second half of CLIENTM_TOUR=packs: the sky with Custom Skies on, then off. */
    private void skyTest() {
        wait = 60;
        Module m = module("customskies");
        int n = step++;
        if (n == 0) {
            noonAndClear();
            m.setEnabled(true);
            mc.thePlayer.rotationPitch = mc.thePlayer.prevRotationPitch = -35f;
        }
        if (n == 1) {
            shot("sky-1-pack");
            m.setEnabled(false);
        }
        if (n == 2) shot("sky-2-normal");
        if (n == 3) mc.shutdown();
    }

    private int glassX, glassY, glassZ;

    /** CLIENTM_TOUR=hud2: potion effects and a sidebar scoreboard on the HUD, then the inventory. */
    private void hudTest() {
        wait = 40;
        net.minecraft.server.MinecraftServer server = mc.getIntegratedServer();
        net.minecraft.entity.player.EntityPlayerMP p = (net.minecraft.entity.player.EntityPlayerMP) server
            .getConfigurationManager().playerEntityList.get(0);
        net.minecraft.scoreboard.Scoreboard board = server.worldServers[0].getScoreboard();
        switch (step++) {
            case 0:
                server.worldServers[0].setWorldTime(6000L);
                p.addPotionEffect(new net.minecraft.potion.PotionEffect(1, 1800, 1));
                p.addPotionEffect(new net.minecraft.potion.PotionEffect(5, 600, 0));
                p.addPotionEffect(new net.minecraft.potion.PotionEffect(12, 4800, 0));
                if (board.getObjective("clientmtest") != null) board.func_96519_k(board.getObjective("clientmtest"));
                net.minecraft.scoreboard.ScoreObjective o = board
                    .addScoreObjective("clientmtest", net.minecraft.scoreboard.IScoreObjectiveCriteria.field_96641_b);
                o.setDisplayName("\u00a7b\u00a7lPractice");
                String[] rows = { "\u00a7fOnline: \u00a7b148", "\u00a7fFighting: \u00a7b62",
                    "\u00a77play.example.net" };
                for (int i = 0; i < rows.length; i++) board.func_96529_a(rows[i], o)
                    .setScorePoints(rows.length - i);
                board.func_96530_a(1, o);
                for (HudModule h : ClientM.modules.hud()) h.setEnabled(false);
                module("fps").setEnabled(true);
                module("potions").setEnabled(true);
                module("scoreboard").setEnabled(false);
                break;
            case 1:
                shot("hud2-1-vanilla-scoreboard");
                module("scoreboard").setEnabled(true);
                break;
            case 2:
                shot("hud2-2-scoreboard-mod");
                mc.displayGuiScreen(new net.minecraft.client.gui.inventory.GuiInventory(mc.thePlayer));
                break;
            default:
                shot("hud2-3-inventory");
                board.func_96519_k(board.getObjective("clientmtest"));
                p.clearActivePotions();
                mc.shutdown();
        }
    }

    /**
     * CLIENTM_MECLIPSE="fps=600,cq=20,replay=1": switches MeClipse on with these settings (by id) and records the
     * benchmark; CLIENTM_TOUR=meclipse uses it too.
     */
    private static final String RECORD = System.getenv("CLIENTM_MECLIPSE");

    /** When the benchmark's last frame started, for {@link #watchStalls}. */
    private volatile long watched;

    /** CLIENTM_STALLS=ms: logs what every busy thread is doing when a benchmark frame takes longer than that. */
    private void watchStalls() {
        String ms = System.getenv("CLIENTM_STALLS");
        if (ms == null) return;
        long limit = Long.parseLong(ms) * 1_000_000L;
        Thread t = new Thread(() -> {
            long told = 0, checked = System.nanoTime();
            while (true) {
                try {
                    Thread.sleep(5);
                } catch (InterruptedException e) {
                    return;
                }
                long now = System.nanoTime(), frame = watched;
                if (now - checked > limit)
                    ClientM.LOG.info("Stall: the whole game stood still for {} ms", (now - checked) / 1000000);
                checked = now;
                if (frame == 0 || frame == told || now - frame < limit || !benching) continue;
                told = frame;
                StringBuilder sb = new StringBuilder("Stall, one frame takes over " + ms + " ms:");
                for (java.util.Map.Entry<Thread, StackTraceElement[]> e : Thread.getAllStackTraces()
                    .entrySet()) {
                    String name = e.getKey()
                        .getName();
                    if (!name.startsWith("Client") && !name.contains("MeClipse") && !name.contains("Server")) continue;
                    sb.append("\n  ")
                        .append(name);
                    int n = 0;
                    for (StackTraceElement s : e.getValue()) if (n++ < 14) sb.append("\n      ")
                        .append(s);
                }
                ClientM.LOG.info(sb.toString());
            }
        }, "Stall watch");
        t.setDaemon(true);
        t.setPriority(Thread.MAX_PRIORITY);
        t.start();
    }

    private void setUpRecorder() {
        Module m = module("meclipse");
        // Nothing left over from an earlier test run
        for (com.clientm.setting.Setting s : m.settings)
            if (s.id.equals("replay")) ((com.clientm.setting.BoolSetting) s).value = false;
        for (String pair : (RECORD == null ? "" : RECORD).split(",")) {
            for (com.clientm.setting.Setting s : m.settings) {
                if (!pair.startsWith(s.id + "=")) continue;
                int v = Integer.parseInt(pair.substring(s.id.length() + 1));
                if (s instanceof com.clientm.setting.BoolSetting) ((com.clientm.setting.BoolSetting) s).value = v != 0;
                else((com.clientm.setting.IntSetting) s).set(v);
            }
        }
        m.setEnabled(true);
        m.onSettingsChanged();
    }

    /** CLIENTM_TOUR=meclipse: MeClipse's tabs in both menus, then a short recording and a replay. */
    private void recorderTour() {
        String[] tabs = com.clientm.module.impl.MeClipseModule.TABS;
        int n = step++;
        wait = 10;
        if (n == 0) {
            noonAndClear();
            setUpRecorder();
            screen = new ClientScreen();
            mc.displayGuiScreen(screen);
        } else if (n <= 2 * tabs.length) {
            int tab = (n - 1) / 2;
            if (n % 2 == 1) screen.showRecorder(tab);
            else shot("meclipse-menu-" + tab);
        } else if (n <= 4 * tabs.length) {
            int tab = (n - 1) / 2 - tabs.length;
            if (n % 2 == 0) shot("meclipse-video-" + tab);
            else try {
                Class<?> c = Class
                    .forName("me.flashyreese.mods.reeses_sodium_options.client.gui.ReeseSodiumVideoOptionsScreen");
                Object s = c.getConstructor(net.minecraft.client.gui.GuiScreen.class)
                    .newInstance((Object) null);
                mc.displayGuiScreen((net.minecraft.client.gui.GuiScreen) s);
                c.getMethod("showPage", String.class)
                    .invoke(s, (tab == 0 ? "" : "- ") + tabs[tab]);
            } catch (Throwable t) {
                ClientM.LOG.error("No video settings screen", t);
            }
        } else if (n == 4 * tabs.length + 1) {
            mc.displayGuiScreen(null);
            com.clientm.module.impl.MeClipseModule.toggleRecording();
            wait = 200;
        } else if (n == 4 * tabs.length + 2) {
            ClientM.LOG.info("MeClipse: {}", com.clientm.module.impl.MeClipseModule.status());
            shot("meclipse-recording");
            com.clientm.module.impl.MeClipseModule.saveReplay();
            com.clientm.module.impl.MeClipseModule.toggleRecording();
            wait = 60;
        } else {
            shot("meclipse-saved");
            mc.shutdown();
        }
    }

    private void advance() {
        if ("meclipse".equals(System.getenv("CLIENTM_TOUR"))) {
            recorderTour();
            return;
        }
        if ("hud2".equals(System.getenv("CLIENTM_TOUR"))) {
            hudTest();
            return;
        }
        if ("packs".equals(System.getenv("CLIENTM_TOUR"))) {
            skyTest();
            return;
        }
        if ("glass".equals(System.getenv("CLIENTM_TOUR"))) {
            glassTest();
            return;
        }
        if ("nametag".equals(System.getenv("CLIENTM_TOUR"))) {
            nametagTest();
            return;
        }
        if ("world".equals(System.getenv("CLIENTM_TOUR"))) {
            worldTest();
            return;
        }
        if ("dimswap".equals(System.getenv("CLIENTM_TOUR"))) {
            if (step++ > 0) return;
            noonAndClear();
            mc.gameSettings.pauseOnLostFocus = false;
            if ("1".equals(System.getenv("CLIENTM_SWAP_HITFIX_OFF"))) module("hitfix").setEnabled(false);
            if ("1".equals(System.getenv("CLIENTM_SWAP_LAZY_OFF"))) module("lazychunks").setEnabled(false);
            swapStart = System.nanoTime();
            return;
        }
        if ("effects".equals(System.getenv("CLIENTM_TOUR"))) {
            if (step++ > 0) return;
            noonAndClear();
            EffectsTest.start();
            return;
        }
        if ("blur".equals(System.getenv("CLIENTM_TOUR"))) {
            if (step++ > 0) return;
            noonAndClear();
            mc.gameSettings.pauseOnLostFocus = false;
            Module m = module("motionblur");
            m.setEnabled(true);
            for (com.clientm.setting.Setting st : m.settings)
                if (st.id.equals("strength")) ((com.clientm.setting.IntSetting) st).set(10);
            blurStart = System.nanoTime();
            return;
        }
        if ("chat".equals(System.getenv("CLIENTM_TOUR"))) {
            chatTest();
            return;
        }
        if ("features".equals(System.getenv("CLIENTM_TOUR"))) {
            if (step++ > 0) return; // set up once; onFeatureTest drives the rest
            noonAndClear();
            mc.gameSettings.pauseOnLostFocus = false;
            for (String id : new String[] { "crosshair", "serverinfo", "hitmarker", "zoom" })
                module(id).setEnabled(true);
            MobSpawner spawner = new MobSpawner(4, mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ);
            spawner.clearFirst = true;
            cpw.mods.fml.common.FMLCommonHandler.instance()
                .bus()
                .register(spawner);
            featureStart = System.nanoTime();
            // The test walks up to the mobs; the saved world keeps where the player stands, and the fight
            // benchmark depends on it - so it goes back here at the end.
            homeX = mc.thePlayer.posX;
            homeY = mc.thePlayer.posY;
            homeZ = mc.thePlayer.posZ;
            homeYaw = mc.thePlayer.rotationYaw;
            homePitch = mc.thePlayer.rotationPitch;
            return;
        }
        if ("hit".equals(System.getenv("CLIENTM_TOUR"))) {
            hitTest();
            return;
        }
        if ("benchfight".equals(System.getenv("CLIENTM_TOUR"))) {
            noonAndClear();
            // CLIENTM_BENCH_PRESET=LOW (or another preset) measures a video preset instead of the saved settings.
            String preset = System.getenv("CLIENTM_BENCH_PRESET");
            if (preset != null) com.clientm.compat.PerformancePreset.valueOf(
                preset.trim()
                    .toUpperCase(java.util.Locale.ROOT))
                .apply();
            mc.gameSettings.particleSetting = 0; // All
            spawnFighters();
            spawnMobs();
            watchStalls();
            if (RECORD != null) {
                setUpRecorder();
                com.clientm.module.impl.MeClipseModule.tick();
                if (SAVE_AT == 0f) com.clientm.module.impl.MeClipseModule.toggleRecording();
            }
            glsmDiag();
            benching = true;
            System.setProperty("clientm.benching", "1");
            return;
        }
        if ("bench".equals(System.getenv("CLIENTM_TOUR")) || FLY) {
            noonAndClear();
            if (FLY && mc.getIntegratedServer() != null) {
                // Let the server-side player fly, or the server would pull the client back down.
                for (Object o : mc.getIntegratedServer()
                    .getConfigurationManager().playerEntityList) {
                    net.minecraft.entity.player.EntityPlayerMP p = (net.minecraft.entity.player.EntityPlayerMP) o;
                    p.capabilities.allowFlying = true;
                    p.capabilities.isFlying = true;
                    p.sendPlayerAbilities();
                }
                String speed = System.getenv("CLIENTM_BENCH_SPEED");
                if ("off".equals(speed)) module("lazychunks").setEnabled(false);
                else if (speed != null) {
                    Module lazy = module("lazychunks");
                    lazy.setEnabled(true);
                    for (com.clientm.setting.Setting s : lazy.settings)
                        if (s.id.equals("speed")) ((com.clientm.setting.IntSetting) s).set(Integer.parseInt(speed));
                    lazy.onSettingsChanged();
                }
            }
            glsmDiag();
            benching = true;
            System.setProperty("clientm.benching", "1");
            return;
        }
        if ("diag".equals(System.getenv("CLIENTM_TOUR"))) {
            diagnose();
            return;
        }
        wait = 12;
        switch (step++) {
            case 0:
                // Daylight, a mid preset and every HUD module on, so the pictures show something.
                noonAndClear();
                PerformancePreset.BALANCED.apply();
                for (HudModule h : ClientM.modules.hud()) h.setEnabled(true);
                wait = 160;
                break;
            case 1:
                shot("01-hud");
                screen = new ClientScreen();
                mc.displayGuiScreen(screen);
                break;
            case 2:
                shot("02-hud-editor");
                screen.showMods(Category.HUD);
                break;
            case 3:
                shot("03-mods-hud");
                screen.showMods(Category.VISUAL);
                break;
            case 4:
                shot("04-mods-visual");
                screen.showMods(Category.MOVEMENT);
                break;
            case 5:
                shot("05-mods-movement");
                screen.showMods(Category.PERFORMANCE);
                break;
            case 6:
                shot("06-mods-performance");
                screen.showSettings(module("glint"));
                break;
            case 7:
                shot("07-settings-glint");
                screen.showSettings(module("performance"));
                break;
            case 8:
                shot("08-settings-presets");
                screen.showSettings(module("chunks"));
                break;
            case 9:
                shot("09-settings-chunks");
                screen.showSettings(module("hudcaching"));
                break;
            case 10:
                shot("10-settings-hudcaching");
                screen.showSettings(module("particles"));
                break;
            case 11:
                shot("11-settings-particles");
                break;
            default:
                ClientM.LOG.info("Screenshot tour finished");
                mc.shutdown();
        }
    }
}
