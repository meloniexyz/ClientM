package com.clientm.debug;

import java.io.IOException;
import java.lang.reflect.Field;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.play.server.S02PacketChat;
import net.minecraft.network.play.server.S07PacketRespawn;
import net.minecraft.network.play.server.S19PacketEntityStatus;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.WorldServer;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.AttackEntityEvent;

import com.clientm.ClientM;
import com.clientm.gui.ClientScreen;
import com.clientm.module.impl.HitFixModule;
import com.clientm.setting.BoolSetting;
import com.clientm.setting.IntSetting;
import com.clientm.setting.Setting;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/**
 * Developer tool, CLIENTM_TOUR=hitfix (on 1.8.9 together with -Pclientm.smoke): for each of G, K1, K2 and K3 in
 * singleplayer, how long packets wait for the game's thread, ten clicks on a zombie, whether Render Mask keeps the hurt
 * timer still between ticks, and clicks after flicks, misses and blocks. Then the menu, clicked and photographed,
 * saving, and dimension changes under K3.
 */
public final class HitFixTest {

    private static final int ROUND = 80;
    private static final String MARK = "hitfixtest:";
    private static final String[] NAMES = { "G", "K1", "K2", "K3", "K3 without Render Mask" };

    private final Minecraft mc = Minecraft.getMinecraft();
    private final HitFixModule module = module();
    private int t;
    private boolean failed;

    private volatile boolean sending = true;
    private long waited;
    private int packets, wrongThread, frames;
    private volatile int hits;
    private int lastShownHurt, changesBetweenTicks;
    private boolean ticked;
    private final AtomicBoolean swap = new AtomicBoolean();
    private EntityZombie zombie;
    private double x, y, z;
    private Menu menu;

    public static void start() {
        HitFixTest test = new HitFixTest();
        MinecraftForge.EVENT_BUS.register(test);
        FMLCommonHandler.instance()
            .bus()
            .register(test);
        test.startSending();
    }

    private void startSending() {
        Thread sender = new Thread(this::send, "Hit Fix test");
        sender.setDaemon(true);
        sender.start();
    }

    /** What a server sends in a fight, at any moment of a tick: chat lines with the time, and hits on you. */
    private void send() {
        java.util.Random random = new java.util.Random(1);
        try {
            for (int i = 0; sending; i++) {
                Thread.sleep(3 + random.nextInt(9));
                EntityPlayerMP p = serverPlayer();
                if (p == null) return;
                p.playerNetServerHandler.sendPacket(new S02PacketChat(new ChatComponentText(MARK + System.nanoTime())));
                if (i % 40 == 0) p.playerNetServerHandler.sendPacket(new S19PacketEntityStatus(p, (byte) 2));
            }
        } catch (InterruptedException e) {
            Thread.currentThread()
                .interrupt();
        }
    }

    private EntityPlayerMP serverPlayer() {
        if (mc.getIntegratedServer() == null) return null;
        List<?> players = mc.getIntegratedServer()
            .getConfigurationManager().playerEntityList;
        return players.isEmpty() ? null : (EntityPlayerMP) players.get(0);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onChat(ClientChatReceivedEvent event) {
        String text = event.message.getUnformattedText();
        if (!text.startsWith(MARK)) return;
        event.setCanceled(true);
        waited += System.nanoTime() - Long.parseLong(text.substring(MARK.length()));
        packets++;
        if (!Thread.currentThread()
            .getName()
            .equals("Client thread")) wrongThread++;
    }

    /** Counted on the server and cancelled, so the zombie neither dies nor moves. */
    @SubscribeEvent
    public void onAttack(AttackEntityEvent event) {
        if (event.entityPlayer.worldObj.isRemote) return;
        hits++;
        event.setCanceled(true);
    }

    @SubscribeEvent
    public void onWorld(RenderWorldLastEvent event) {
        frames++;
        int hurt = mc.thePlayer.hurtTime;
        if (hurt != lastShownHurt && !ticked) changesBetweenTicks++;
        lastShownHurt = hurt;
        ticked = false;
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        EntityPlayerMP p = serverPlayer();
        if (p == null) return;
        WorldServer world = p.getServerForPlayer();
        if (zombie == null) {
            x = p.posX;
            y = p.posY;
            z = p.posZ + 2.2;
            zombie = new EntityZombie(world);
            zombie.setLocationAndAngles(x, y, z, 180f, 0f);
            world.spawnEntityInWorld(zombie);
        }
        zombie.setPosition(x, y, z);
        zombie.motionX = zombie.motionY = zombie.motionZ = 0;
        zombie.extinguish();
        if (!swap.getAndSet(false)) return;
        for (int i = 0; i < 3; i++) for (int dim : new int[] { -1, 0 }) p.playerNetServerHandler.sendPacket(
            new S07PacketRespawn(
                dim,
                EnumDifficulty.NORMAL,
                world.getWorldInfo()
                    .getTerrainType(),
                p.theItemInWorldManager.getGameType()));
        p.playerNetServerHandler.setPlayerLocation(p.posX, p.posY, p.posZ, p.rotationYaw, p.rotationPitch);
        world.getPlayerManager()
            .removePlayer(p);
        world.getPlayerManager()
            .addPlayer(p);
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || mc.thePlayer == null) return;
        ticked = true;
        int round = t / ROUND, step = t % ROUND;
        t++;
        if (round < NAMES.length) {
            if (mc.currentScreen != null) mc.displayGuiScreen(null);
            fight(round, step);
            return;
        }
        int m = t - 1 - NAMES.length * ROUND;
        if (m < CLICK_ROUNDS.length * CLICK_ROUND) {
            clicks(m / CLICK_ROUND, m % CLICK_ROUND);
            return;
        }
        m -= CLICK_ROUNDS.length * CLICK_ROUND;
        // #if MC189
        // #else
        // Only the steps of the pretend player for a while, with frames and ticks going on.
        if (m == 0) startSteps();
        if (m == 40) endSteps();
        m -= 41;
        if (m < 0) return;
        // #endif
        try {
            menu(m);
        } catch (IOException | ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private void fight(int round, int step) {
        mc.thePlayer.rotationYaw = mc.thePlayer.prevRotationYaw = 0f;
        mc.thePlayer.rotationPitch = mc.thePlayer.prevRotationPitch = 10f;
        if (step == 0) {
            ((IntSetting) setting("version")).set(Math.min(round, 3));
            bool("k3mask").value = round != 4;
            bool("k1hitreg").value = bool("k1sprint").value = bool("k3hitreg").value = bool("k3thread").value = true;
        } else if (step == 15) {
            waited = 0;
            packets = wrongThread = hits = frames = changesBetweenTicks = 0;
        } else if (step > 15 && step <= 65 && step % 5 == 0) {
            KeyBinding.onTick(mc.gameSettings.keyBindAttack.getKeyCode());
        } else if (step == ROUND - 1) {
            ClientM.LOG.info(
                "Hit Fix test: {}: {} packets waited {} ms on average, {} frames, {} hits, {} hurt changes between ticks",
                NAMES[round],
                packets,
                String.format("%.1f", waited / 1e6 / Math.max(1, packets)),
                frames,
                hits,
                changesBetweenTicks);
            check("ten clicks are ten hits", hits == 10);
            check("packets arrive, on the game's thread", packets > 100 && wrongThread == 0);
            if (round == 2 || round == 3) check("Render Mask: no change between ticks", changesBetweenTicks == 0);
        }
    }

    private static final int CLICKS = 6, CLICK_TICKS = 8, CLICK_ROUND = 3 * CLICKS * CLICK_TICKS + 5;
    private static final String[] CLICK_ROUNDS = { "G", "K1", "K2", "K3", "K1 without click fixes" };
    private final int[] landed = new int[3];

    /** The clicks the click fixes are for: after a quick flick, after a missed swing, and right after blocking. */
    private void clicks(int round, int step) {
        boolean fixes = round != 4;
        if (step == 0) {
            if (mc.currentScreen != null) mc.displayGuiScreen(null);
            ((IntSetting) setting("version")).set(fixes ? round : HitFixModule.K1);
            for (String id : new String[] { "hitdelay", "aimdelay", "freshaim", "afterblock" }) bool(id).value = fixes;
            // Only creative mode has no wait after a missed swing.
            mc.playerController.setGameType(net.minecraft.world.WorldSettings.GameType.SURVIVAL);
            serverPlayer().inventory.mainInventory[mc.thePlayer.inventory.currentItem] = new net.minecraft.item.ItemStack(
                net.minecraft.init.Items.iron_sword);
        }
        int kind = step / (CLICKS * CLICK_TICKS), phase = step % CLICK_TICKS;
        if (step % (CLICKS * CLICK_TICKS) == 0) {
            if (kind > 0) landed[kind - 1] = hits;
            hits = 0;
        }
        int attack = mc.gameSettings.keyBindAttack.getKeyCode(), use = mc.gameSettings.keyBindUseItem.getKeyCode();
        if (kind == 0) {
            if (phase == 0) turnTo(60f);
            if (phase == 4) {
                turnTo(0f);
                KeyBinding.onTick(attack);
            }
        } else if (kind == 1) {
            mc.inGameHasFocus = true; // without it the game treats the button as up
            if (phase == 0) turnTo(60f);
            // The wait after a miss ends at the first tick with the button up, so fast clicking is what loses hits.
            if (phase == 2 || phase == 5) {
                KeyBinding.setKeyBindState(attack, true);
                KeyBinding.onTick(attack);
            }
            if (phase == 3) turnTo(0f);
            if (phase == 6) KeyBinding.setKeyBindState(attack, false);
        } else if (kind == 2) {
            if (phase == 0) {
                KeyBinding.setKeyBindState(use, true);
                KeyBinding.onTick(use);
            }
            if (phase == 4) {
                KeyBinding.setKeyBindState(use, false);
                KeyBinding.onTick(attack);
            }
        } else if (step == CLICK_ROUND - 1) {
            ClientM.LOG.info(
                "Hit Fix test: {}: of {} each, {} landed after a flick, {} after a miss, {} after blocking",
                CLICK_ROUNDS[round],
                CLICKS,
                landed[0],
                landed[1],
                landed[2]);
            if (fixes) check(
                "clicks after flicks, misses and blocks land",
                landed[0] == CLICKS && landed[1] == CLICKS && landed[2] == CLICKS);
            else {
                check("without the fix, clicks after blocking are lost", landed[2] < CLICKS);
                // #if MC189
                // $$ check("without the fix, clicks after a miss are lost", landed[1] < CLICKS);
                // #endif
            }
            for (String id : new String[] { "hitdelay", "aimdelay", "freshaim", "afterblock" }) bool(id).value = true;
            mc.playerController.setGameType(net.minecraft.world.WorldSettings.GameType.CREATIVE);
        }
    }

    /** The way the mouse turns the player. */
    private void turnTo(float yaw) {
        mc.thePlayer.setAngles((yaw - mc.thePlayer.rotationYaw) / 0.15f, 0f);
    }

    private void menu(int m) throws IOException, ReflectiveOperationException {
        if (m == 0) {
            bool("k3mask").value = true;
            bool("k1hitreg").value = bool("k1sprint").value = bool("k3hitreg").value = bool("k3thread").value = false;
            ((IntSetting) setting("version")).set(0);
            menu = new Menu();
            mc.displayGuiScreen(menu);
            menu.showSettings(module);
        } else if (m == 10) {
            shot("g");
            for (int i = 1; i <= 3; i++) {
                menu.click("Hit Fix K" + i, 20);
                check("a click picks K" + i, HitFixModule.version() == i);
            }
            menu.click("Render Mask", 20);
            check("a click turns an option off", !HitFixModule.renderMask());
            menu.click("Render Mask", 20);
            menu.point("Multi Drain");
        } else if (m == 20) {
            shot("k3-help");
            menu.point("Render Mask");
        } else if (m == 30) {
            shot("k3-help-mask");
            menu.click("Hit Fix K1", 20);
            menu.point("Better Hitreg");
        } else if (m == 40) {
            shot("k1-help");
            menu.click("Hit Fix K2", 20);
            menu.mouseX = menu.mouseY = 0;
            menu.click("K2 summary", -1);
        } else if (m == 50) {
            shot("k2-details");
            menu.click("Hit Fix K3", 20);
            ClientM.modules.save();
            ((IntSetting) setting("version")).set(0);
            ClientM.modules.load();
            check("the pick is saved", HitFixModule.version() == HitFixModule.K3);
            mc.displayGuiScreen(null);
        } else if (m == 60 || m == 90 || m == 120) {
            swap.set(true);
        } else if (m == 160) {
            packets = 0;
        } else if (m == 180) {
            check("packets still arrive after dimension changes", packets > 20 && mc.theWorld != null);
            sending = false;
            module.setEnabled(false);
            check("off", HitFixModule.version() == -1);
            module.setEnabled(true);
            ((IntSetting) setting("version")).set(0); // the other test tours expect G
            ClientM.modules.save();
            ClientM.LOG.info("Hit Fix test: {}", failed ? "FAIL" : "PASS");
            mc.shutdown();
        }
    }

    // #if MC189
    // #else
    private static final int STEPS = 200, STEPPER = 987654;
    private final java.util.concurrent.atomic.AtomicInteger stepsAtOnce = new java.util.concurrent.atomic.AtomicInteger();
    private net.minecraft.client.entity.EntityOtherPlayerMP stepper;
    private int stepsFrom;

    /** Network Thread with a pretend player: every step of theirs arrives once, some on the network thread. */
    private void startSteps() {
        sending = false;
        ((IntSetting) setting("version")).set(HitFixModule.K3);
        stepper = new net.minecraft.client.entity.EntityOtherPlayerMP(
            mc.theWorld,
            new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "Steps")) {

            @Override
            public void setPositionAndRotation2(double x, double y, double z, float yaw, float pitch, int steps) {
                if (!mc.func_152345_ab()) stepsAtOnce.incrementAndGet();
                super.setPositionAndRotation2(x, y, z, yaw, pitch, steps);
            }
        };
        stepper.setPosition(x + 3, y, z);
        mc.theWorld.addEntityToWorld(STEPPER, stepper);
        stepsFrom = stepper.serverPosX;
        new Thread(() -> {
            try {
                Thread.sleep(300);
                for (int i = 0; i < STEPS; i++) {
                    serverPlayer().playerNetServerHandler.sendPacket(
                        new net.minecraft.network.play.server.S14PacketEntity.S15PacketEntityRelMove(
                            STEPPER,
                            (byte) 1,
                            (byte) 0,
                            (byte) 0));
                    Thread.sleep(4);
                }
            } catch (InterruptedException e) {
                Thread.currentThread()
                    .interrupt();
            }
        }).start();
    }

    private void endSteps() {
        int arrived = stepper.serverPosX - stepsFrom;
        ClientM.LOG.info("Hit Fix test: Network Thread: {} of {} steps, {} at once", arrived, STEPS, stepsAtOnce);
        check("Network Thread is used", stepsAtOnce.get() > 0);
        check("no step lost or doubled", arrived == STEPS);
        mc.theWorld.removeEntityFromWorld(STEPPER);
        sending = true;
        startSending();
    }
    // #endif

    /** The menu with a mouse of its own. */
    private static final class Menu extends ClientScreen {

        int mouseX, mouseY;

        @Override
        public void drawScreen(int realX, int realY, float partialTicks) {
            super.drawScreen(mouseX, mouseY, partialTicks);
        }

        /** To the (i) of an option. */
        void point(String name) throws ReflectiveOperationException {
            mouseX = number("mx") + 17 + font().width(name) + 4;
            mouseY = rowY(name);
        }

        /** On a row, this far from its left edge or (negative) on its button. */
        void click(String name, int fromLeft) throws ReflectiveOperationException, IOException {
            boolean summary = name.endsWith(" summary");
            int y = rowY(summary ? "Hit Fix " + name.substring(0, 2) : name) + (summary ? 17 : 0);
            mouseClicked(fromLeft < 0 ? number("mx") + number("mw") - 14 : number("mx") + fromLeft, y, 0);
        }

        private int rowY(String name) throws ReflectiveOperationException {
            List<Setting> rows = module().rows(font()::width, number("mw") - 18);
            int most = Math.max(0, rows.size() * 17 - number("bodyH"));
            for (int i = 0; i < rows.size(); i++) if (rows.get(i).name.equals(name)) {
                field("listScroll").setInt(this, Math.min(most, Math.max(0, i - 3) * 17));
                return number("bodyY") + i * 17 - number("listScroll") + 8;
            }
            throw new IllegalStateException("No row " + name);
        }

        private int number(String field) throws ReflectiveOperationException {
            return field(field).getInt(this);
        }

        private com.clientm.gui.SmoothFont font() throws ReflectiveOperationException {
            return (com.clientm.gui.SmoothFont) field("f").get(this);
        }

        private static Field field(String name) throws ReflectiveOperationException {
            Field f = ClientScreen.class.getDeclaredField(name);
            f.setAccessible(true);
            return f;
        }
    }

    private void shot(String name) {
        ScreenShotHelper.saveScreenshot(
            mc.mcDataDir,
            "clientm-hitfix-" + name + ".png",
            mc.displayWidth,
            mc.displayHeight,
            mc.getFramebuffer());
    }

    private void check(String what, boolean ok) {
        if (!ok) failed = true;
        ClientM.LOG.info("Hit Fix test: {} {}", ok ? "ok " : "BAD", what);
    }

    private BoolSetting bool(String id) {
        return (BoolSetting) setting(id);
    }

    private Setting setting(String id) {
        for (Setting s : module.settings) if (s.id.equals(id)) return s;
        throw new IllegalStateException("No setting " + id);
    }

    private static HitFixModule module() {
        for (com.clientm.module.Module m : ClientM.modules.all())
            if (m instanceof HitFixModule) return (HitFixModule) m;
        throw new IllegalStateException("No Hit Fix");
    }
}
