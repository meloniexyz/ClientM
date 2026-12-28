package com.clientm.debug;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ScreenShotHelper;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import com.clientm.ClientM;
import com.clientm.render.ItemLists;
import com.clientm.render.TextLists;
import com.mojang.authlib.GameProfile;

/**
 * Debug only: -Dclientm.smoke=true -Dclientm.bench=true with CLIENTM_TOUR=benchfight, as on 1.7.10. Eight players in
 * enchanted diamond armour around the camera, which turns once in CLIENTM_BENCH_SECONDS (20), with a scoreboard, chat
 * and a full hotbar. The result goes to the log and to clientm-bench.txt. CLIENTM_FIGHT_SHOT=1 saves pictures of a
 * fixed view instead of measuring. The slowest frames go to clientm-slow.txt, with what happened in each.
 */
public final class FightBench {

    private static final int SECONDS = System.getenv("CLIENTM_BENCH_SECONDS") == null ? 20
        : Integer.parseInt(System.getenv("CLIENTM_BENCH_SECONDS"));
    private static final int START = 200;
    /** CLIENTM_FIGHT_PLAYERS: how many players stand around the camera, in rings of 16 beyond the first eight. */
    private static final int PLAYERS = System.getenv("CLIENTM_FIGHT_PLAYERS") == null ? 8
        : Integer.parseInt(System.getenv("CLIENTM_FIGHT_PLAYERS"));
    private static final boolean SHOT = System.getenv("CLIENTM_FIGHT_SHOT") != null;

    private static final List<EntityOtherPlayerMP> fighters = new ArrayList<>();
    private static int t;
    private static long last, began;
    private static int[] nanos = new int[1 << 20];
    private static int frames;
    private static final java.lang.management.GarbageCollectorMXBean[] collectors = java.lang.management.ManagementFactory
        .getGarbageCollectorMXBeans()
        .toArray(new java.lang.management.GarbageCollectorMXBean[0]);
    /** At the end of each frame: ticks, milliseconds of garbage collection and lists made, all counted from the start. */
    private static final int[] ticks = new int[1 << 20], gc = new int[1 << 20], lists = new int[1 << 20];

    private FightBench() {}

    static void tick(Minecraft mc) {
        mc.gameSettings.pauseOnLostFocus = false;
        if (mc.currentScreen instanceof net.minecraft.client.gui.GuiIngameMenu) mc.displayGuiScreen(null);
        t++;
        if (t == 20) {
            mc.gameSettings.renderDistanceChunks = 8;
            mc.gameSettings.limitFramerate = 260; // unlimited
            mc.gameSettings.enableVsync = false;
            org.lwjgl.opengl.Display.setVSyncEnabled(false);
            say(mc, "/time set 6000");
            say(mc, "/gamerule doDaylightCycle false");
            say(mc, "/weather clear 100000");
            say(mc, "/scoreboard objectives add fight dummy Fight");
            say(mc, "/scoreboard objectives setdisplay sidebar fight");
            for (int i = 0; i < 10; i++) say(mc, "/scoreboard players set Line" + i + " fight " + i);
            Item[] bar = { Items.diamond_sword, Items.golden_apple, Items.ender_pearl, Items.cooked_beef, Items.bow,
                Items.fishing_rod, Items.potionitem, Items.potionitem, Items.potionitem };
            for (int i = 0; i < bar.length; i++) {
                ItemStack stack = new ItemStack(bar[i]);
                if (i == 0 || i == 4) stack.addEnchantment(Enchantment.unbreaking, 1);
                mc.thePlayer.inventory.mainInventory[i] = stack;
            }
            mc.thePlayer.inventory.currentItem = 0;
            spawn(mc);
        }
        if (t < 60) return;
        if (t % 5 == 0) {
            if (t % 40 == 0) mc.ingameGUI.getChatGUI()
                .printChatMessage(new net.minecraft.util.ChatComponentText("\u00a7aFighter\u00a7f: a line of chat, " + t));
            if (!SHOT) mc.thePlayer.swingItem();
            for (int i = 0; i < fighters.size() && !SHOT; i++) {
                EntityOtherPlayerMP f = fighters.get(i);
                f.swingItem();
                if ((i + t / 5) % 2 != 0) continue;
                f.hurtTime = f.maxHurtTime = 10;
                mc.effectRenderer.emitParticleAtEntity(f, net.minecraft.util.EnumParticleTypes.CRIT);
            }
        }
        if (SHOT) {
            mc.thePlayer.rotationYaw = mc.thePlayer.prevRotationYaw = 20f;
            mc.thePlayer.rotationPitch = mc.thePlayer.prevRotationPitch = 10f;
            if (t >= START && t % 7 == 0) ScreenShotHelper.saveScreenshot(
                mc.mcDataDir,
                "clientm-fight-" + System.getenv("CLIENTM_BENCH_LABEL") + "-" + (t - START) / 7 + ".png",
                mc.displayWidth,
                mc.displayHeight,
                mc.getFramebuffer());
            if (t >= START + 85) mc.shutdown();
            return;
        }
        if (t == START) MinecraftForge.EVENT_BUS.register(new FightBench());
    }

    @SubscribeEvent
    public void onFrame(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        Minecraft mc = Minecraft.getMinecraft();
        long now = System.nanoTime();
        if (last == 0) began = now;
        else if (frames < nanos.length) {
            ticks[frames] = t;
            long ms = 0;
            for (java.lang.management.GarbageCollectorMXBean c : collectors) ms += c.getCollectionTime();
            gc[frames] = (int) ms;
            lists[frames] = TextLists.made + ItemLists.made;
            nanos[frames++] = (int) (now - last);
        }
        last = now;
        double secs = (now - began) / 1e9;
        if (mc.thePlayer == null) return;
        mc.thePlayer.rotationYaw = mc.thePlayer.prevRotationYaw = (float) (secs / SECONDS * 360);
        mc.thePlayer.rotationPitch = mc.thePlayer.prevRotationPitch = 5f;
        if (secs < SECONDS) return;
        MinecraftForge.EVENT_BUS.unregister(this);
        int[] sorted = Arrays.copyOf(nanos, frames);
        Arrays.sort(sorted);
        String line = String.format(
            Locale.ROOT,
            "%-28s java %-10s avg %7.1f fps   1%% low %7.1f   0.1%% low %7.1f   worst frame %5.1f ms   frames %d",
            System.getenv("CLIENTM_BENCH_LABEL"),
            System.getProperty("java.version"),
            frames / secs,
            low(sorted, 0.01),
            low(sorted, 0.001),
            sorted[frames - 1] / 1e6,
            frames);
        ClientM.LOG.info("Benchmark: {}", line);
        try {
            Files.write(
                new java.io.File(mc.mcDataDir, "clientm-bench.txt").toPath(),
                (line + System.lineSeparator()).getBytes(StandardCharsets.UTF_8),
                StandardOpenOption.CREATE,
                StandardOpenOption.APPEND);
            writeSlow(new java.io.File(mc.mcDataDir, "clientm-slow.txt"), sorted, line);
        } catch (java.io.IOException e) {
            ClientM.LOG.error("Could not write the benchmark result", e);
        }
        mc.shutdown();
    }

    /** The slowest 1% of the frames, in the order they came. */
    private static void writeSlow(java.io.File file, int[] sorted, String title) throws java.io.IOException {
        int limit = sorted[sorted.length - Math.max(1, sorted.length / 100)];
        List<String> out = new ArrayList<>();
        out.add(title);
        out.add("second   ms     ticks in it  tick%40  gc ms  lists made");
        double at = 0;
        for (int i = 0; i < frames; i++) {
            at += nanos[i] / 1e9;
            if (i == 0 || nanos[i] < limit) continue;
            out.add(
                String.format(
                    Locale.ROOT,
                    "%6.2f %6.2f %8d %10d %8d %8d",
                    at,
                    nanos[i] / 1e6,
                    ticks[i] - ticks[i - 1],
                    ticks[i] % 40,
                    gc[i] - gc[i - 1],
                    lists[i] - lists[i - 1]));
        }
        Files.write(file.toPath(), out, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    /** FPS of the slowest share of frames. */
    private static double low(int[] sorted, double share) {
        int n = Math.max(1, (int) (sorted.length * share));
        long sum = 0;
        for (int i = sorted.length - n; i < sorted.length; i++) sum += sorted[i];
        return 1e9 * n / sum;
    }

    /** They exist on the client only. */
    private static void spawn(Minecraft mc) {
        Item[] kit = { Items.diamond_sword, Items.diamond_boots, Items.diamond_leggings, Items.diamond_chestplate,
            Items.diamond_helmet };
        for (int i = 0; i < PLAYERS; i++) {
            double angle = i < 8 ? i * Math.PI / 4 : i * Math.PI / 8;
            double away = i < 8 ? 4 : 5 + (i - 8) / 16 * 2;
            EntityOtherPlayerMP p = new EntityOtherPlayerMP(
                mc.theWorld,
                new GameProfile(new UUID(0, i + 1), "Fighter" + i));
            p.setPositionAndRotation(
                mc.thePlayer.posX + Math.cos(angle) * away,
                mc.thePlayer.posY,
                mc.thePlayer.posZ + Math.sin(angle) * away,
                (float) Math.toDegrees(angle) + 90f,
                0f);
            for (int slot = 0; slot < kit.length; slot++) {
                ItemStack stack = new ItemStack(kit[slot]);
                stack.addEnchantment(Enchantment.unbreaking, 1);
                p.setCurrentItemOrArmor(slot, stack);
            }
            mc.theWorld.addEntityToWorld(-1000 - i, p);
            fighters.add(p);
        }
    }

    private static void say(Minecraft mc, String command) {
        mc.thePlayer.sendChatMessage(command);
    }
}
