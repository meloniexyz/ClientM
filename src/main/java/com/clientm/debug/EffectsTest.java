package com.clientm.debug;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MovementInputFromOptions;
import net.minecraft.util.ScreenShotHelper;

import com.clientm.ClientM;
import com.clientm.module.Module;
import com.clientm.module.impl.FreelookModule;
import com.clientm.module.impl.ZoomModule;
import com.clientm.setting.BoolSetting;
import com.clientm.setting.IntSetting;
import com.clientm.setting.Setting;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/**
 * Developer tool, CLIENTM_TOUR=effects (on 1.8.9 together with -Pclientm.smoke): photographs Motion Blur, Color
 * Saturation and Hunger Saturation while the camera spins, checks Freelook and Null Move with key presses, logs the
 * results and quits.
 */
public final class EffectsTest {

    private final Minecraft mc = Minecraft.getMinecraft();

    /**
     * Name, blur type (-1: off), phosphor mode, strength, blur the hand, still blur, saturation, render scale. A name
     * with "hand-only" blurs just the held item, and one with "hand-only" or "swing" keeps swinging it.
     */
    private static final Object[][] STAGES = { { "0-off", -1, 2, 3, 1, 0, 100, 100 },
        { "1-hybrid", 2, 2, 3, 1, 0, 100, 100 }, { "2-hybrid-10", 2, 2, 10, 1, 0, 100, 100 },
        { "3-unity-still", 1, 2, 5, 1, 1, 100, 100 }, { "4-unity-sharp-hand", 1, 2, 8, 0, 0, 100, 100 },
        { "5-phosphor-max", 0, 0, 5, 1, 0, 100, 100 }, { "6-phosphor-linear", 0, 1, 5, 1, 0, 100, 100 },
        { "7-phosphor-decay", 0, 2, 5, 1, 0, 100, 100 }, { "8-phosphor-sharp-hand-saturation", 0, 1, 7, 0, 0, 200, 50 },
        { "8b-hand-only-decay", 0, 2, 8, 1, 0, 100, 100 }, { "8c-hand-only-max", 1, 0, 8, 1, 0, 100, 50 },
        { "8d-swing-off", -1, 2, 8, 1, 0, 100, 100 }, { "9-hunger", -1, 2, 3, 1, 0, 100, 100 },
        { "10-still-linear", 0, 1, 8, 1, 0, 100, 100 } };

    private int stage = -1, frames, steady;
    private long stageStart, last;
    private final StringBuilder report = new StringBuilder();
    private boolean failed;

    public static void start() {
        FMLCommonHandler.instance()
            .bus()
            .register(new EffectsTest());
    }

    @SubscribeEvent
    public void onFrame(TickEvent.RenderTickEvent event) {
        if (mc.thePlayer == null || stage > STAGES.length) return;
        long now = System.nanoTime();
        if (event.phase == TickEvent.Phase.START) {
            mc.gameSettings.pauseOnLostFocus = false;
            mc.gameSettings.hideGUI = false;
            if (mc.currentScreen != null && finishing < 5) mc.displayGuiScreen(null);
            if (stage < 0) setUp(now);
            if (stage < STAGES.length - 1) {
                float turn = (float) (300 * (now - last) / 1e9);
                mc.thePlayer.rotationYaw += turn;
                mc.thePlayer.prevRotationYaw = mc.thePlayer.rotationYaw;
            }
            if (stage < STAGES.length && swings()) mc.thePlayer.swingItem();
            // Right after a hitch the blur starts again: wait for even frames before taking a picture
            steady = now - last < 50_000_000L ? steady + 1 : 0;
            last = now;
            return;
        }
        frames++;
        if (stage >= STAGES.length) {
            if (now - stageStart > 500_000_000L) finish();
            return;
        }
        if (now - stageStart < 1_500_000_000L || steady < 20) return;
        note("%s: %d FPS", STAGES[stage][0], (int) (frames / ((now - stageStart) / 1e9)));
        shot((String) STAGES[stage][0]);
        next(now);
    }

    private boolean swings() {
        String name = (String) STAGES[stage][0];
        return name.contains("hand-only") || name.contains("swing");
    }

    private void setUp(long now) {
        mc.thePlayer.inventory.currentItem = 0;
        mc.thePlayer.inventory.mainInventory[0] = new ItemStack(Items.diamond_sword);
        mc.gameSettings.thirdPersonView = 0;
        mc.thePlayer.rotationPitch = mc.thePlayer.prevRotationPitch = 10f;
        last = now;
        next(now);
    }

    private void next(long now) {
        stage++;
        frames = 0;
        stageStart = now;
        if (stage < STAGES.length) {
            Object[] s = STAGES[stage];
            set("motionblur", "type", Math.max(0, (Integer) s[1]));
            set("motionblur", "phosphorMode", (Integer) s[2]);
            set("motionblur", "strength", (Integer) s[3]);
            set("motionblur", "handStrength", (Integer) s[3]);
            set("motionblur", "blurHand", (Integer) s[4]);
            set("motionblur", "handOnly", ((String) s[0]).contains("hand-only") ? 1 : 0);
            set("motionblur", "stillBlur", (Integer) s[5]);
            module("motionblur").setEnabled((Integer) s[1] >= 0);
            set("saturation", "saturation", (Integer) s[6]);
            module("saturation").setEnabled((Integer) s[6] != 100);
            // Half the hunger bar, some saturation, and a steak in the hand
            boolean hunger = "9-hunger".equals(s[0]);
            module("hunger").setEnabled(hunger);
            mc.playerController.setGameType(
                hunger ? net.minecraft.world.WorldSettings.GameType.SURVIVAL
                    : net.minecraft.world.WorldSettings.GameType.CREATIVE);
            mc.thePlayer.inventory.mainInventory[0] = new ItemStack(hunger ? Items.cooked_beef : Items.diamond_sword);
            if (hunger) feed(11, 5f);
            // #if MC189
            // #else
            set("renderscale", "scale", (Integer) s[7]);
            module("renderscale").setEnabled((Integer) s[7] != 100);
            // #endif
            return;
        }
        nullMove();
        // Freelook: the key goes down; a quarter turn of the mouse half a second later, in finish()
        module("motionblur").setEnabled(false);
        module("freelook").setEnabled(true);
        KeyBinding.setKeyBindState(FreelookModule.keyCode(), true);
    }

    /** Sets the hunger on both sides: the server's is the one that counts. */
    private void feed(int food, float saturation) {
        mc.thePlayer.getFoodStats()
            .setFoodLevel(food);
        net.minecraft.entity.Entity e = mc.getIntegratedServer()
            .worldServerForDimension(mc.thePlayer.dimension)
            .getEntityByID(mc.thePlayer.getEntityId());
        net.minecraft.util.FoodStats stats = ((net.minecraft.entity.player.EntityPlayer) e).getFoodStats();
        stats.setFoodLevel(food);
        stats.setFoodSaturationLevel(saturation);
        java.util.List<String> lines = new java.util.ArrayList<>();
        com.clientm.module.impl.HungerModule.addTooltip(new ItemStack(Items.cooked_beef), lines);
        check(
            "hunger: tooltip " + lines,
            lines.size() == 1 && lines.get(0)
                .contains("+8 hunger, +12.8 saturation"));
    }

    private int finishing, zoomKey;
    private float yawBefore;

    private void finish() {
        if (finishing == 0) {
            finishing = 1;
            check("freelook: third person while held", mc.gameSettings.thirdPersonView == 1);
            yawBefore = mc.thePlayer.rotationYaw;
            shot("12-freelook-start");
            mc.thePlayer.setAngles(600f, -100f); // 90 degrees to the right, 15 down
            stageStart = System.nanoTime();
        } else if (finishing == 1) {
            finishing = 2;
            check("freelook: the player does not turn", mc.thePlayer.rotationYaw == yawBefore);
            shot("13-freelook-turned");
            KeyBinding.setKeyBindState(FreelookModule.keyCode(), false);
            // Zoom, held with a key picked in its settings instead of C
            module("zoom").setEnabled(true);
            zoomKey = key("zoom", "hold").key.getKeyCode();
            key("zoom", "hold").bind(org.lwjgl.input.Keyboard.KEY_F14);
            KeyBinding.setKeyBindState(org.lwjgl.input.Keyboard.KEY_F14, true);
            stageStart = System.nanoTime();
        } else if (finishing == 2) {
            finishing = 3;
            check("freelook: first person after release", mc.gameSettings.thirdPersonView == 0);
            float before = mc.thePlayer.rotationYaw; // the real mouse may have moved since
            mc.thePlayer.setAngles(600f, 0f);
            check(
                "freelook: the mouse turns the player again",
                Math.abs(mc.thePlayer.rotationYaw - before - 90f) < 0.01f);
            check("zoom: zoomed while the picked key is held", ZoomModule.fov(70f) < 70f);
            KeyBinding.setKeyBindState(org.lwjgl.input.Keyboard.KEY_F14, false);
            key("zoom", "hold").bind(zoomKey);
            press("freelook", "toggle");
            press("motionblur", "toggleKey"); // it is off
        } else if (finishing == 3) {
            finishing = 4;
            check("freelook: toggle key turns it on", mc.gameSettings.thirdPersonView == 1);
            check("motion blur: toggle key turns it on", module("motionblur").enabled);
            module("motionblur").setEnabled(false);
            press("freelook", "toggle");
            check("zoom: normal view after release", ZoomModule.fov(70f) == 70f);
            press("zoom", "toggle");
        } else if (finishing == 4) {
            finishing = 5;
            check("freelook: toggle key turns it off", mc.gameSettings.thirdPersonView == 0);
            check("zoom: toggle key zooms in", ZoomModule.fov(70f) < 70f);
            press("zoom", "toggle");
        } else if (finishing < 5 + PAGES.length) {
            if (finishing == 5) check("zoom: toggle key zooms out", ZoomModule.fov(70f) == 70f);
            else shot((12 + finishing) + "-menu-" + PAGES[finishing - 6]);
            com.clientm.gui.ClientScreen screen = new com.clientm.gui.ClientScreen();
            mc.displayGuiScreen(screen);
            screen.showSettings(module(PAGES[finishing - 5]));
            finishing++;
        } else {
            stage++;
            shot((12 + finishing) + "-menu-" + PAGES[finishing - 6]);
            ClientM.LOG.info("Effects test {}:\n{}", failed ? "FAILED" : "passed", report);
            mc.shutdown();
        }
        if (finishing > 2) stageStart = System.nanoTime();
    }

    /** The settings pages that are photographed at the end. */
    private static final String[] PAGES = { "motionblur", "freelook", "hunger", "zoom" };

    /** One press of a mod's key, bound to F13 for the moment (nothing is saved to the options file for long). */
    private void press(String module, String setting) {
        com.clientm.setting.KeySetting k = key(module, setting);
        int before = k.key.getKeyCode();
        k.bind(org.lwjgl.input.Keyboard.KEY_F13);
        KeyBinding.onTick(org.lwjgl.input.Keyboard.KEY_F13);
        k.bind(before);
    }

    private static com.clientm.setting.KeySetting key(String module, String setting) {
        for (Setting s : module(module).settings) if (s.id.equals(setting)) return (com.clientm.setting.KeySetting) s;
        throw new IllegalStateException("No key " + setting);
    }

    private void nullMove() {
        GameSettings gs = mc.gameSettings;
        MovementInputFromOptions in = new MovementInputFromOptions(gs);
        int left = gs.keyBindLeft.getKeyCode(), right = gs.keyBindRight.getKeyCode();
        int ahead = gs.keyBindForward.getKeyCode(), back = gs.keyBindBack.getKeyCode();
        int sneak = gs.keyBindSneak.getKeyCode();
        Module m = module("nullmove");
        KeyBinding.unPressAllKeys();
        m.setEnabled(false);
        press(left, right);
        expect(in, "off: A then D", 0, 0);
        KeyBinding.unPressAllKeys();
        m.setEnabled(true);
        set("nullmove", "mode", 0);
        press(left);
        expect(in, "last input: A", 1, 0);
        press(right);
        expect(in, "last input: A then D", -1, 0);
        press(left); // a repeat of a held key
        expect(in, "last input: A repeats", -1, 0);
        KeyBinding.setKeyBindState(right, false);
        expect(in, "last input: D let go", 1, 0);
        press(right, back, ahead);
        expect(in, "last input: D, S then W", -1, 1);
        press(sneak);
        expect(in, "last input: sneaking", -0.3f, 0.3f);
        set("nullmove", "pauseSneak", 1);
        expect(in, "paused while sneaking", 0, 0);
        set("nullmove", "pauseSneak", 0);
        KeyBinding.setKeyBindState(sneak, false);
        set("nullmove", "strafe", 0);
        expect(in, "strafe axis off", 0, 1);
        set("nullmove", "strafe", 1);
        set("nullmove", "onlyCombat", 1);
        expect(in, "only in combat, no fight", 0, 0);
        com.clientm.module.impl.NullMoveModule.attacked();
        expect(in, "only in combat, after a hit", -1, 1);
        set("nullmove", "onlyCombat", 0);
        set("nullmove", "mode", 1);
        expect(in, "neutral: all four keys", 0, 0);
        KeyBinding.unPressAllKeys();
        set("nullmove", "mode", 0);
        m.setEnabled(false);
    }

    private static void press(int... codes) {
        for (int code : codes) KeyBinding.setKeyBindState(code, true);
    }

    private void expect(MovementInputFromOptions in, String what, float strafe, float forward) {
        in.updatePlayerMoveState();
        check(
            "null move, " + what + ": strafe " + in.moveStrafe + " forward " + in.moveForward,
            Math.abs(in.moveStrafe - strafe) < 0.001f && Math.abs(in.moveForward - forward) < 0.001f);
    }

    private void check(String what, boolean ok) {
        if (!ok) failed = true;
        note("%s %s", ok ? "ok  " : "BAD ", what);
    }

    private void note(String format, Object... values) {
        report.append(String.format(format, values))
            .append('\n');
    }

    private static Module module(String id) {
        for (Module m : ClientM.modules.all()) if (m.id.equals(id)) return m;
        throw new IllegalStateException("No module " + id);
    }

    private static void set(String module, String setting, int value) {
        for (Setting s : module(module).settings) {
            if (!s.id.equals(setting)) continue;
            if (s instanceof BoolSetting) ((BoolSetting) s).value = value != 0;
            else((IntSetting) s).set(value);
            return;
        }
        throw new IllegalStateException("No setting " + setting);
    }

    private void shot(String name) {
        ScreenShotHelper.saveScreenshot(
            mc.mcDataDir,
            "clientm-effects-" + name + ".png",
            mc.displayWidth,
            mc.displayHeight,
            mc.getFramebuffer());
    }
}
