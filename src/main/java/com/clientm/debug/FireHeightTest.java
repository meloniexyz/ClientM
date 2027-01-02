package com.clientm.debug;

import java.awt.image.BufferedImage;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;

import com.clientm.ClientM;
import com.clientm.module.Module;
import com.clientm.setting.IntSetting;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/**
 * Developer tool, CLIENTM_TOUR=fireheight (on 1.8.9 together with -Pclientm.smoke): sets the player on fire at night,
 * photographs the fire with Fire Height off and at 100%, 60%, 0% and 160%, checks how high it reaches, and quits.
 */
public final class FireHeightTest {

    private static final int OFF = -1;
    private static final int[] HEIGHTS = { OFF, 100, 60, 0, 160 };

    private final Minecraft mc = Minecraft.getMinecraft();
    private int t;
    private boolean failed;
    private final double[] reached = new double[HEIGHTS.length];

    public static void start() {
        FMLCommonHandler.instance()
            .bus()
            .register(new FireHeightTest());
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || mc.thePlayer == null) return;
        Module m = module();
        t++;
        if (t < 200) {
            if (mc.currentScreen != null) mc.displayGuiScreen(null);
            mc.thePlayer.rotationPitch = mc.thePlayer.prevRotationPitch = -60f; // night sky: nothing else is orange
        }
        if (t == 1) {
            m.setEnabled(false);
            mc.gameSettings.hideGUI = true;
            WorldServer world = mc.getIntegratedServer()
                .worldServerForDimension(mc.thePlayer.dimension);
            world.setWorldTime(18000);
            EntityPlayerMP player = (EntityPlayerMP) world.playerEntities.get(0);
            player.setGameType(WorldSettings.GameType.SURVIVAL); // creative players do not burn
            player.setFire(60);
        } else if (t >= 60 && t < 60 + 24 * HEIGHTS.length) {
            int stage = (t - 60) / 24, tick = (t - 60) % 24;
            int height = HEIGHTS[stage];
            if (tick == 0) {
                m.setEnabled(height != OFF);
                if (height != OFF) slider().set(height);
            } else if (tick >= 6 && tick % 3 == 0) { // the flames flicker: keep the highest of six pictures
                reached[stage] = Math.max(reached[stage], reach(height == OFF ? "off" : "" + height));
            }
        } else if (t == 190) {
            double normal = reached[0];
            check("off: fire is there", normal > 0.3 && normal < 0.8);
            check("100%: as without the module", Math.abs(reached[1] - normal) < 0.1);
            check("60%: lower", reached[2] > 0.05 && reached[2] < normal - 0.2);
            check("0%: gone", reached[3] == 0);
            check("160%: higher", reached[4] > normal + 0.2);
            mc.gameSettings.hideGUI = false;
            slider().set(60);
        } else if (t == 200) {
            com.clientm.gui.ClientScreen screen = new com.clientm.gui.ClientScreen();
            mc.displayGuiScreen(screen);
            screen.showSettings(m);
        } else if (t == 220) {
            reach("menu");
            ClientM.LOG.info("Fire Height test {}", failed ? "FAILED" : "passed");
            mc.shutdown();
        }
    }

    private static IntSetting slider() {
        return (IntSetting) module().settings.stream()
            .filter(s -> s.id.equals("height"))
            .findFirst()
            .get();
    }

    /** Saves a picture and returns how far up the screen the fire reaches: 0 is no fire, 1 the whole screen. */
    private double reach(String name) {
        String file = "clientm-fireheight-" + name + ".png";
        ScreenShotHelper.saveScreenshot(mc.mcDataDir, file, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
        try {
            BufferedImage image = javax.imageio.ImageIO.read(new java.io.File(mc.mcDataDir, "screenshots/" + file));
            int top = image.getHeight();
            for (int y = 0; y < image.getHeight() && top == image.getHeight(); y++) {
                int fire = 0;
                for (int x = 0; x < image.getWidth(); x++) {
                    int rgb = image.getRGB(x, y);
                    if ((rgb >> 16 & 255) - (rgb & 255) > 110) fire++;
                }
                if (fire > image.getWidth() / 50) top = y;
            }
            double reach = 1 - (double) top / image.getHeight();
            ClientM.LOG.info("Fire Height test: {} reaches {}", name, reach);
            return reach;
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private void check(String what, boolean ok) {
        if (!ok) failed = true;
        ClientM.LOG.info("Fire Height test: {} {}", ok ? "ok " : "BAD", what);
    }

    private static Module module() {
        for (Module m : ClientM.modules.all()) if (m.id.equals("fireheight")) return m;
        throw new IllegalStateException("No Fire Height");
    }
}
