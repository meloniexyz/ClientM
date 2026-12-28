package com.clientm.debug;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import com.clientm.ClientM;
import com.mojang.authlib.GameProfile;

/**
 * Debug only: -Dclientm.smoke=true -Dclientm.bench=true with CLIENTM_TOUR=benchfirst. How long the game stops when
 * something is seen for the first time: one new thing a second, and the longest frame of that second. The result goes
 * to the log and to clientm-first.txt. What {@link com.clientm.render.ClassWarmup} loads ahead was noted down by the
 * run before, so its gain shows from the second run on.
 */
public final class FirstUseBench {

    private static final String[] STEPS = { "nothing", "player in armour", "zombie", "skeleton", "creeper", "spider",
        "cow", "horse", "dropped item", "xp orb", "ender pearl", "splash potion", "arrow", "fishing rod", "explosion",
        "lightning", "chest", "inventory", "chat screen", "nothing again" };
    private static final int START = 200, EACH = 20;
    private static final double[] longest = new double[STEPS.length];
    private static final long[] gcMs = new long[STEPS.length];
    private static int t, step = -1;
    private static long last;

    private FirstUseBench() {}

    static void tick(Minecraft mc) {
        mc.gameSettings.pauseOnLostFocus = false;
        if (mc.currentScreen instanceof net.minecraft.client.gui.GuiIngameMenu) mc.displayGuiScreen(null);
        t++;
        mc.thePlayer.rotationYaw = mc.thePlayer.prevRotationYaw = 0f;
        mc.thePlayer.rotationPitch = mc.thePlayer.prevRotationPitch = 10f;
        if (t == 20) {
            mc.gameSettings.renderDistanceChunks = 8;
            mc.gameSettings.limitFramerate = 260; // unlimited
            mc.gameSettings.enableVsync = false;
            org.lwjgl.opengl.Display.setVSyncEnabled(false);
            say(mc, "/time set 6000");
            say(mc, "/gamerule doDaylightCycle false");
            say(mc, "/gamerule doMobSpawning false");
            say(mc, "/weather clear 100000");
            say(mc, "/kill @e[type=!Player]");
            say(mc, "/fill ~-8 ~ ~-8 ~8 ~8 ~12 air");
            say(mc, "/fill ~-8 ~-1 ~-8 ~8 ~-1 ~12 stone");
        }
        if (t < START) return;
        if (t == START) MinecraftForge.EVENT_BUS.register(new FirstUseBench());
        if ((t - START) % EACH != 0) return;
        int next = (t - START) / EACH;
        if (next == STEPS.length) {
            finish(mc);
            return;
        }
        if (next > STEPS.length) return;
        gcMs[next] = gc();
        if (step >= 0) gcMs[step] = gcMs[next] - gcMs[step];
        step = next;
        if (next > 17) mc.displayGuiScreen((GuiScreen) null);
        show(mc, STEPS[next]);
    }

    private static void show(Minecraft mc, String what) {
        switch (what) {
            case "player in armour":
                EntityOtherPlayerMP p = new EntityOtherPlayerMP(mc.theWorld, new GameProfile(new UUID(0, 1), "Fighter"));
                p.setPositionAndRotation(mc.thePlayer.posX + 2, mc.thePlayer.posY, mc.thePlayer.posZ + 4, 180f, 0f);
                Item[] kit = { Items.diamond_sword, Items.diamond_boots, Items.diamond_leggings,
                    Items.diamond_chestplate, Items.diamond_helmet };
                for (int slot = 0; slot < kit.length; slot++) p.setCurrentItemOrArmor(slot, new ItemStack(kit[slot]));
                mc.theWorld.addEntityToWorld(-1000, p);
                break;
            case "zombie":
                mob(mc, "Zombie");
                break;
            case "skeleton":
                mob(mc, "Skeleton");
                break;
            case "creeper":
                mob(mc, "Creeper");
                break;
            case "spider":
                mob(mc, "Spider");
                break;
            case "cow":
                mob(mc, "Cow");
                break;
            case "horse":
                mob(mc, "EntityHorse");
                break;
            case "dropped item":
                say(mc, "/summon Item ~ ~1 ~3 {Item:{id:golden_apple,Count:1}}");
                break;
            case "xp orb":
                say(mc, "/summon XPOrb ~1 ~1 ~3 {Value:5}");
                break;
            case "ender pearl":
                say(mc, "/summon ThrownEnderpearl ~ ~3 ~5");
                break;
            case "splash potion":
                say(mc, "/summon ThrownPotion ~ ~3 ~5 {Potion:{id:potion,Damage:16421,Count:1}}");
                break;
            case "arrow":
                say(mc, "/summon Arrow ~ ~3 ~4");
                break;
            case "fishing rod":
                mc.thePlayer.inventory.mainInventory[mc.thePlayer.inventory.currentItem] = new ItemStack(Items.fishing_rod);
                break;
            case "explosion":
                mc.theWorld.spawnParticle(
                    net.minecraft.util.EnumParticleTypes.EXPLOSION_HUGE,
                    mc.thePlayer.posX,
                    mc.thePlayer.posY + 1,
                    mc.thePlayer.posZ + 8,
                    1,
                    0,
                    0);
                break;
            case "lightning":
                say(mc, "/summon LightningBolt ~ ~ ~10");
                break;
            case "chest":
                say(mc, "/setblock ~-1 ~ ~3 chest");
                break;
            case "inventory":
                mc.displayGuiScreen(new GuiInventory(mc.thePlayer));
                break;
            case "chat screen":
                mc.displayGuiScreen(new net.minecraft.client.gui.GuiChat());
                break;
            default:
                break;
        }
    }

    private static void mob(Minecraft mc, String id) {
        say(mc, "/summon " + id + " ~" + (step % 5 - 2) + " ~ ~5 {NoAI:1,Silent:1}");
    }

    @SubscribeEvent
    public void onFrame(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START || step < 0 || step >= STEPS.length) return;
        long now = System.nanoTime();
        if (last != 0) longest[step] = Math.max(longest[step], (now - last) / 1e6);
        last = now;
    }

    private static void finish(Minecraft mc) {
        gcMs[step] = gc() - gcMs[step];
        step = STEPS.length;
        List<String> out = new ArrayList<>();
        double sum = 0, worst = 0;
        for (double ms : longest) {
            sum += ms;
            worst = Math.max(worst, ms);
        }
        out.add(
            String.format(
                Locale.ROOT,
                "%-28s longest frames added up %7.1f ms   worst %6.1f ms",
                System.getenv("CLIENTM_BENCH_LABEL"),
                sum,
                worst));
        for (int i = 0; i < STEPS.length; i++)
            out.add(String.format(Locale.ROOT, "    %-18s %6.1f ms   (garbage collection %d ms)", STEPS[i], longest[i], gcMs[i]));
        for (String line : out) ClientM.LOG.info("First use: {}", line);
        try {
            Files.write(
                new java.io.File(mc.mcDataDir, "clientm-first.txt").toPath(),
                out,
                StandardCharsets.UTF_8,
                StandardOpenOption.CREATE,
                StandardOpenOption.APPEND);
        } catch (java.io.IOException e) {
            ClientM.LOG.error("Could not write the result", e);
        }
        mc.shutdown();
    }

    private static long gc() {
        long ms = 0;
        for (java.lang.management.GarbageCollectorMXBean c : java.lang.management.ManagementFactory
            .getGarbageCollectorMXBeans()) ms += c.getCollectionTime();
        return ms;
    }

    private static void say(Minecraft mc, String command) {
        mc.thePlayer.sendChatMessage(command);
    }
}
