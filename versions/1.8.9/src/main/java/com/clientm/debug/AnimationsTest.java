package com.clientm.debug;

import java.nio.FloatBuffer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.DamageSource;
import net.minecraft.util.ScreenShotHelper;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import com.clientm.ClientM;
import com.clientm.module.Module;
import com.clientm.module.impl.OldAnimationsModule;

/**
 * Developer tool, CLIENTM_TOUR=animations with -Pclientm.smoke: photographs held items in several poses, each with 1.7
 * Animations off and on (screenshots/anim-NAME-off.png and -on.png), logs the camera height while sneaking and
 * whether punching the ground while blocking swings without mining, then the camera's tilt in every frame after a few
 * hits (module off, then on), and quits.
 */
public final class AnimationsTest {

    /** Name, item, use key held, frozen swing (-1: none), third person view, ticks before the picture. */
    private static final Object[][] POSES = { { "sword", Items.diamond_sword, false, -1f, 0, 20 },
        { "blockhit", Items.diamond_sword, true, 0.35f, 0, 20 }, { "bow", Items.bow, true, -1f, 0, 30 },
        { "blockhit-start", Items.diamond_sword, true, 0.08f, 0, 20 },
        { "eat", Items.golden_apple, true, 0.35f, 0, 22 }, { "rod", Items.fishing_rod, false, -1f, 0, 20 },
        { "rod-cast", Items.fishing_rod, true, -1f, 0, 12 }, { "player-rod-cast", Items.fishing_rod, true, -1f, 2, 12 },
        { "player-hurt", Items.diamond_sword, false, -1f, 2, 20 },
        { "player-sword", Items.diamond_sword, false, -1f, 2, 20 },
        { "player-block", Items.diamond_sword, true, -1f, 2, 20 }, { "player-bow", Items.bow, true, -1f, 2, 30 },
        { "player-apple", Items.golden_apple, false, -1f, 2, 20 },
        { "player-rod", Items.fishing_rod, false, -1f, 2, 20 } };

    private final Minecraft mc = Minecraft.getMinecraft();
    private final Module module;
    private final FloatBuffer matrix = BufferUtils.createFloatBuffer(16);
    private int step = -1;
    private int ticks;

    private AnimationsTest(Module module) {
        this.module = module;
    }

    public static void start() {
        for (Module m : ClientM.modules.all()) {
            if (m instanceof OldAnimationsModule) {
                AnimationsTest test = new AnimationsTest(m);
                FMLCommonHandler.instance().bus().register(test);
                MinecraftForge.EVENT_BUS.register(test);
            }
        }
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || mc.thePlayer == null) return;
        if (mc.currentScreen != null) mc.displayGuiScreen(null);
        ticks++;
        if (step < 0) {
            mc.thePlayer.sendChatMessage("/gamemode 0"); // creative players cannot eat
            mc.thePlayer.sendChatMessage("/gamerule doMobSpawning false");
            mc.thePlayer.sendChatMessage("/kill @e[type=!Player]");
            next();
        } else if (step < POSES.length * 2) {
            Object[] pose = POSES[step / 2];
            int use = mc.gameSettings.keyBindUseItem.getKeyCode();
            boolean rod = pose[1] == Items.fishing_rod;
            KeyBinding.setKeyBindState(use, (Boolean) pose[2] && ticks > 8 && !rod);
            if (rod && (Boolean) pose[2] && ticks == 9) KeyBinding.onTick(use); // one click casts
            if (ticks < 8 + (Integer) pose[5]) return;
            String name = "anim-" + pose[0] + (module.enabled ? "-on.png" : "-off.png");
            ScreenShotHelper.saveScreenshot(mc.mcDataDir, name, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            ClientM.LOG.info("Animations test: {} using={} cast={}", name, mc.thePlayer.isUsingItem(), mc.thePlayer.fishEntity != null);
            next();
        } else {
            mc.gameSettings.thirdPersonView = 0;
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindSneak.getKeyCode(), ticks > 5 && ticks < 12);
            float eyes = mc.thePlayer.getEyeHeight();
            ClientM.LOG.info(
                "Animations test: sneak tick {} vanilla={} start={} middle={} end={}",
                ticks,
                eyes,
                OldAnimationsModule.eyeHeight(mc.thePlayer, eyes, 0),
                OldAnimationsModule.eyeHeight(mc.thePlayer, eyes, 0.5f),
                OldAnimationsModule.eyeHeight(mc.thePlayer, eyes, 1));
            if (ticks > 20 && ticks < 60) {
                // Blocking while punching the ground: only the picture may swing, the block has to stay
                mc.thePlayer.rotationPitch = 80;
                mc.inGameHasFocus = true;
                KeyBinding.setKeyBindState(mc.gameSettings.keyBindUseItem.getKeyCode(), true);
                KeyBinding.setKeyBindState(mc.gameSettings.keyBindAttack.getKeyCode(), ticks > 30);
                if (ticks > 28) ClientM.LOG.info(
                    "Animations test: punch tick {} using={} swinging={} mining={}",
                    ticks,
                    mc.thePlayer.isUsingItem(),
                    mc.thePlayer.isSwingInProgress,
                    mc.playerController.getIsHittingBlock());
            } else if (ticks == 60) {
                KeyBinding.setKeyBindState(mc.gameSettings.keyBindUseItem.getKeyCode(), false);
                KeyBinding.setKeyBindState(mc.gameSettings.keyBindAttack.getKeyCode(), false);
                mc.thePlayer.rotationPitch = 0;
            } else if (ticks > 60 && ticks < 60 + 8 * 25) {
                int hit = (ticks - 60) / 25;
                module.setEnabled(hit >= 4);
                if ((ticks - 60) % 25 == 5) hurt();
            } else if (ticks >= 60 + 8 * 25) {
                ClientM.LOG.info("Animations test: done");
                mc.shutdown();
            }
        }
    }

    private void next() {
        step++;
        ticks = 0;
        KeyBinding.setKeyBindState(mc.gameSettings.keyBindUseItem.getKeyCode(), false);
        module.setEnabled(step % 2 == 1 || step >= POSES.length * 2);
        if (step >= POSES.length * 2) {
            give(Items.diamond_sword);
            return;
        }
        Object[] pose = POSES[step / 2];
        give((Item) pose[1]);
        mc.gameSettings.thirdPersonView = (Integer) pose[4];
    }

    /** Puts the item into the first slot, on the server's side of the test world; an arrow for the bow into the last. */
    private void give(final Item item) {
        mc.thePlayer.inventory.currentItem = 0;
        final MinecraftServer server = mc.getIntegratedServer();
        server.addScheduledTask(new Runnable() {

            @Override
            public void run() {
                EntityPlayerMP player = server.getConfigurationManager().getPlayerList().get(0);
                if (player.fishEntity != null) player.fishEntity.setDead(); // or the next click reels it in
                player.fishEntity = null;
                player.inventory.mainInventory[0] = new ItemStack(item);
                player.inventory.mainInventory[35] = new ItemStack(Items.arrow, 64);
            }
        });
    }

    private void hurt() {
        final MinecraftServer server = mc.getIntegratedServer();
        server.addScheduledTask(new Runnable() {

            @Override
            public void run() {
                EntityPlayerMP player = server.getConfigurationManager().getPlayerList().get(0);
                player.setHealth(20);
                player.attackEntityFrom(DamageSource.generic, 1);
            }
        });
    }

    /** The world is about to be finished: the camera's sideways tilt is still in the model view matrix. */
    @SubscribeEvent
    public void onWorld(RenderWorldLastEvent event) {
        if (mc.thePlayer == null || step < POSES.length * 2 || ticks <= 60 || mc.thePlayer.hurtTime == 0) return;
        matrix.clear();
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, matrix);
        ClientM.LOG.info(
            "Animations test: tilt module={} timer={} partial={} degrees={}",
            module.enabled,
            mc.thePlayer.hurtTime,
            event.partialTicks,
            Math.toDegrees(Math.atan2(matrix.get(4), matrix.get(5))));
    }

    /** Holds the swing still, so that both pictures show the same moment. */
    @SubscribeEvent
    public void onFrame(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START || mc.thePlayer == null || step < 0 || step >= POSES.length * 2) return;
        float swing = (Float) POSES[step / 2][3];
        if ("player-hurt".equals(POSES[step / 2][0])) mc.thePlayer.hurtTime = 5;
        if (swing >= 0) mc.thePlayer.swingProgress = mc.thePlayer.prevSwingProgress = swing;
    }
}
