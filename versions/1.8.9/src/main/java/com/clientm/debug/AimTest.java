package com.clientm.debug;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import com.clientm.ClientM;
import com.clientm.module.Module;
import com.clientm.setting.BoolSetting;
import com.clientm.setting.Setting;

/**
 * Debug only: CLIENTM_TOUR=aim with the smoke test. Turns between two ticks, clicks, and counts the attacks the
 * server receives: ten times onto the zombie (each should hit) and ten times off it (none should), with Hit Fix v3
 * off and on. Logs PASS or FAIL, then quits.
 */
public class AimTest {

    private static final int FLICKS = 10;
    private static final int TICKS_PER_FLICK = 6;
    private static final float ON_TARGET = 0f;
    private static final float OFF_TARGET = 60f;

    private int t;
    private volatile int received;
    private final int[] hits = new int[4];

    static void start() {
        AimTest test = new AimTest();
        MinecraftForge.EVENT_BUS.register(test);
        net.minecraftforge.fml.common.FMLCommonHandler.instance()
            .bus()
            .register(test);
    }

    /** Counted on the server and cancelled, so the zombie neither dies nor moves. */
    @SubscribeEvent
    public void onAttack(AttackEntityEvent event) {
        if (event.entityPlayer.worldObj.isRemote) return;
        received++;
        event.setCanceled(true);
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (event.phase != TickEvent.Phase.END || mc.thePlayer == null) return;
        // Rounds: 0 off/onto, 1 off/away, 2 on/onto, 3 on/away.
        int round = t / (FLICKS * TICKS_PER_FLICK);
        int step = t % (FLICKS * TICKS_PER_FLICK);
        if (step == 0) {
            if (round > 0) hits[round - 1] = received;
            received = 0;
            if (round == 4) {
                report();
                mc.shutdown();
                t++;
                return;
            }
            for (Module m : ClientM.modules.all()) {
                for (Setting s : m.settings) if (s.id.equals("aimdelay")) ((BoolSetting) s).value = round >= 2;
            }
        }
        if (round > 3) return;
        boolean onto = round % 2 == 0;
        int phase = step % TICKS_PER_FLICK;
        if (phase == 0) turnTo(mc, onto ? OFF_TARGET : ON_TARGET);
        if (phase == 3) {
            turnTo(mc, onto ? ON_TARGET : OFF_TARGET);
            KeyBinding.onTick(mc.gameSettings.keyBindAttack.getKeyCode());
        }
        t++;
    }

    /** The way the mouse turns the player. */
    private static void turnTo(Minecraft mc, float yaw) {
        mc.thePlayer.setAngles((yaw - mc.thePlayer.rotationYaw) / 0.15f, 0f);
    }

    private void report() {
        ClientM.LOG.info("Aim test: module off: {} of {} hit turning on, {} hit turning away", hits[0], FLICKS, hits[1]);
        ClientM.LOG.info("Aim test: module on: {} of {} hit turning on, {} hit turning away", hits[2], FLICKS, hits[3]);
        ClientM.LOG.info("Aim test: {}", hits[2] == FLICKS && hits[3] == 0 ? "PASS" : "FAIL");
    }
}
