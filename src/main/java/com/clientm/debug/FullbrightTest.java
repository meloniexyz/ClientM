package com.clientm.debug;

import java.awt.image.BufferedImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.util.ScreenShotHelper;

import org.lwjgl.input.Keyboard;

import com.clientm.ClientM;
import com.clientm.module.Module;
import com.clientm.setting.IntSetting;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/**
 * Developer tool, CLIENTM_TOUR=fullbright (on 1.8.9 together with -Pclientm.smoke): photographs a closed stone room at
 * night with Fullbright off, on at 100% and 50%, and off again (switched with its key), checks how bright each picture
 * is, and quits.
 */
public final class FullbrightTest {

    private final Minecraft mc = Minecraft.getMinecraft();
    private int t;
    private boolean failed;
    private float gamma;
    private double full;

    public static void start() {
        FMLCommonHandler.instance()
            .bus()
            .register(new FullbrightTest());
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || mc.thePlayer == null) return;
        Module m = module();
        t++;
        if (t < 160) {
            if (mc.currentScreen != null) mc.displayGuiScreen(null);
            mc.thePlayer.rotationPitch = mc.thePlayer.prevRotationPitch = 10f;
            mc.thePlayer.rotationYaw = mc.thePlayer.prevRotationYaw = 0f;
        }
        if (t == 1) {
            gamma = mc.gameSettings.gammaSetting;
            m.setEnabled(false);
            mc.gameSettings.hideGUI = true;
            mc.thePlayer.sendChatMessage("/time set 18000");
            // #if MC189
            // $$ mc.thePlayer.sendChatMessage("/fill ~-6 ~-1 ~-6 ~6 ~6 ~6 stone 0 hollow");
            // $$ mc.thePlayer.sendChatMessage("/summon Zombie ~1 ~ ~4 {NoAI:1,Silent:1}");
            // #else
            room();
            // #endif
        } else if (t == 60) {
            check("off: dark", brightness("off") < 30);
            press();
            slider().set(100);
        } else if (t == 75) {
            check("key turns it on", m.enabled);
            full = brightness("100");
            check("100%: bright", full > 70);
            slider().set(50);
        } else if (t == 90) {
            double half = brightness("50");
            check("50%: in between", half > full * 0.35 && half < full * 0.75);
            slider().set(100);
            press();
        } else if (t == 120) {
            check("key turns it off", !m.enabled);
            check("off again: dark", brightness("off-again") < 30);
            check("the brightness option is untouched", mc.gameSettings.gammaSetting == gamma);
            mc.gameSettings.hideGUI = false;
        } else if (t == 160) {
            com.clientm.gui.ClientScreen screen = new com.clientm.gui.ClientScreen();
            mc.displayGuiScreen(screen);
            screen.showSettings(m);
        } else if (t == 180) {
            brightness("menu");
            ClientM.LOG.info("Fullbright test {}", failed ? "FAILED" : "passed");
            mc.shutdown();
        }
    }

    // #if MC189
    // #else
    /** 1.7.10 has no /fill: the same closed stone room, placed in the server's world. */
    private void room() {
        net.minecraft.world.World world = mc.getIntegratedServer()
            .worldServerForDimension(mc.thePlayer.dimension);
        int x0 = (int) Math.floor(mc.thePlayer.posX), z0 = (int) Math.floor(mc.thePlayer.posZ);
        int y0 = (int) Math.floor(mc.thePlayer.boundingBox.minY);
        for (int x = -6; x <= 6; x++) for (int y = -1; y <= 6; y++) for (int z = -6; z <= 6; z++) {
            boolean wall = Math.abs(x) == 6 || Math.abs(z) == 6 || y == -1 || y == 6;
            world.setBlock(
                x0 + x,
                y0 + y,
                z0 + z,
                wall ? net.minecraft.init.Blocks.stone : net.minecraft.init.Blocks.air);
        }
    }
    // #endif

    private static IntSetting slider() {
        return (IntSetting) module().settings.stream()
            .filter(s -> s.id.equals("brightness"))
            .findFirst()
            .get();
    }

    /** One press of the toggle key, bound to F13 for the moment. */
    private void press() {
        com.clientm.setting.KeySetting k = module().toggleKey;
        int before = k.key.getKeyCode();
        k.bind(Keyboard.KEY_F13);
        KeyBinding.onTick(Keyboard.KEY_F13);
        k.bind(before);
    }

    /** Saves a picture and returns its average brightness, 0 to 255. */
    private double brightness(String name) {
        String file = "clientm-fullbright-" + name + ".png";
        ScreenShotHelper.saveScreenshot(mc.mcDataDir, file, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
        try {
            BufferedImage image = javax.imageio.ImageIO.read(new java.io.File(mc.mcDataDir, "screenshots/" + file));
            long sum = 0;
            for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++) {
                int rgb = image.getRGB(x, y);
                sum += (rgb >> 16 & 255) + (rgb >> 8 & 255) + (rgb & 255);
            }
            double average = sum / 3.0 / image.getWidth() / image.getHeight();
            ClientM.LOG.info("Fullbright test: {} brightness {}", name, average);
            return average;
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private void check(String what, boolean ok) {
        if (!ok) failed = true;
        ClientM.LOG.info("Fullbright test: {} {}", ok ? "ok " : "BAD", what);
    }

    private static Module module() {
        for (Module m : ClientM.modules.all()) if (m.id.equals("fullbright")) return m;
        throw new IllegalStateException("No Fullbright");
    }
}
