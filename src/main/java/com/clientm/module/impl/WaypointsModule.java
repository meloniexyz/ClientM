package com.clientm.module.impl;

import java.io.File;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.util.MathHelper;

import org.lwjgl.input.Keyboard;

import com.clientm.ClientM;
import com.clientm.gui.WaypointEditScreen;
import com.clientm.gui.WaypointListScreen;
import com.clientm.module.Category;
import com.clientm.module.Module;
import com.clientm.render.WorldLabels;
import com.clientm.setting.ActionSetting;
import com.clientm.setting.BoolSetting;
import com.clientm.setting.IntSetting;
import com.clientm.setting.KeySetting;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

/**
 * Waypoints: named places with a beam of light and their distance, kept per server (or singleplayer world) and shown in
 * the dimension they were made in. Dying leaves one by itself. Kept in config/clientm-waypoints.json.
 */
public class WaypointsModule extends Module {

    public static final String[] COLOUR_NAMES = { "Red", "Orange", "Yellow", "Green", "Aqua", "Blue", "Purple",
        "White" };
    private static final int[] COLOURS = { 0xFF4D5E, 0xFF9F40, 0xFFE15A, 0x55FF55, 0x5AE6FF, 0x5C7CFF, 0xC77DFF,
        0xFFFFFF };

    public static final class Waypoint {

        public String name = "";
        public int x, y, z, dimension, colour;
        public boolean visible = true;
        /** Made automatically; the next death replaces it. */
        public boolean death;
        private transient String label;
        private transient boolean inRange;

        public int rgb() {
            return COLOURS[Math.max(0, Math.min(COLOURS.length - 1, colour))];
        }
    }

    private static WaypointsModule instance;

    private final KeySetting addKey = add(new KeySetting("addKey", "New waypoint key", "New waypoint", Keyboard.KEY_B));
    private final KeySetting listKey = add(new KeySetting("listKey", "Waypoint list key", "Waypoint list", 0));
    private final BoolSetting beams = add(new BoolSetting("beams", "Beams", true));
    private final BoolSetting distance = add(new BoolSetting("distance", "Show distance", true));
    private final BoolSetting deaths = add(new BoolSetting("deaths", "Waypoint where you die", true));
    private final IntSetting range = add(new IntSetting("range", "Hide beyond (blocks, 0: never)", 0, 0, 5000));
    private final IntSetting size = add(new IntSetting("size", "Size %", 100, 50, 200));

    private final File file = new File(mc.mcDataDir, "config/clientm-waypoints.json");
    /** By server address or world folder. */
    private Map<String, List<Waypoint>> worlds;
    private List<Waypoint> here = new ArrayList<>();
    private boolean dead;

    public WaypointsModule() {
        super("waypoints", "Waypoints", Category.HCF, true);
        instance = this;
        add(
            new ActionSetting(
                "list",
                "Waypoints on this server",
                "Open list",
                () -> mc.displayGuiScreen(new WaypointListScreen(mc.currentScreen))));
    }

    @Override
    public String description() {
        return "Places with a beam and distance, and where you died";
    }

    private static String worldKey() {
        if (mc.isIntegratedServerRunning()) return "local:" + mc.getIntegratedServer()
            .getFolderName();
        // #if MC189
        // $$ ServerData server = mc.getCurrentServerData();
        // #else
        ServerData server = mc.func_147104_D();
        // #endif
        return server == null ? "unknown" : server.serverIP.toLowerCase(Locale.ROOT);
    }

    /** The waypoints of the server being played on. */
    public static List<Waypoint> here() {
        instance.load();
        instance.here = instance.worlds.computeIfAbsent(worldKey(), k -> new ArrayList<>());
        return instance.here;
    }

    /** A new waypoint where the player stands; not in the list yet. */
    public static Waypoint atPlayer() {
        Waypoint w = new Waypoint();
        w.x = MathHelper.floor_double(mc.thePlayer.posX);
        w.y = MathHelper.floor_double(mc.thePlayer.boundingBox.minY);
        w.z = MathHelper.floor_double(mc.thePlayer.posZ);
        w.dimension = mc.thePlayer.dimension;
        return w;
    }

    @Override
    public void onTick() {
        boolean addPressed = false, listPressed = false;
        while (addKey.key.isPressed()) addPressed = true;
        while (listKey.key.isPressed()) listPressed = true;
        here();
        boolean nowDead = mc.thePlayer.getHealth() <= 0;
        if (nowDead && !dead && deaths.value) {
            Waypoint w = atPlayer();
            w.name = "Death";
            w.death = true;
            w.colour = COLOURS.length - 1;
            here.removeIf(old -> old.death && old.dimension == w.dimension);
            here.add(w);
            save();
        }
        dead = nowDead;
        for (Waypoint w : here) {
            double dx = w.x + 0.5 - mc.thePlayer.posX, dy = w.y - mc.thePlayer.posY, dz = w.z + 0.5 - mc.thePlayer.posZ;
            int d = (int) Math.sqrt(dx * dx + dy * dy + dz * dz);
            w.inRange = range.value == 0 || d <= range.value;
            w.label = distance.value ? w.name + " \u00a77" + d + "m" : w.name;
        }
        if (mc.currentScreen != null) return;
        if (addPressed) mc.displayGuiScreen(new WaypointEditScreen(null, atPlayer(), true));
        else if (listPressed) mc.displayGuiScreen(new WaypointListScreen(null));
    }

    /** At the end of the world's drawing, every frame. */
    public static void drawWorld() {
        WaypointsModule m = instance;
        if (m == null || !m.enabled || m.here.isEmpty()) return;
        WorldLabels.begin();
        for (Waypoint w : m.here) {
            if (w.label == null || !w.visible || !w.inRange || w.dimension != mc.thePlayer.dimension) continue;
            if (m.beams.value) WorldLabels.beam(w.x + 0.5, w.z + 0.5, w.rgb());
            WorldLabels.label(w.label, w.x + 0.5, w.y + 2, w.z + 0.5, w.rgb(), m.size.value / 100F);
        }
        WorldLabels.end();
    }

    private void load() {
        if (worlds != null) return;
        worlds = new LinkedHashMap<>();
        if (!file.isFile()) return;
        try (Reader r = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
            Map<String, List<Waypoint>> read = new GsonBuilder().create()
                .fromJson(r, new TypeToken<LinkedHashMap<String, ArrayList<Waypoint>>>() {}.getType());
            if (read != null) worlds.putAll(read);
            return;
        } catch (Exception e) {
            ClientM.LOG.warn("Could not read {}; a copy is kept as clientm-waypoints.broken.json", file, e);
        }
        try {
            Files.copy(
                file.toPath(),
                new File(file.getParentFile(), "clientm-waypoints.broken.json").toPath(),
                StandardCopyOption.REPLACE_EXISTING);
        } catch (java.io.IOException e) {
            ClientM.LOG.warn("Could not keep a copy of {}", file, e);
        }
    }

    public static void save() {
        File file = instance.file, next = new File(file.getParentFile(), file.getName() + ".new");
        try {
            try (Writer w = Files.newBufferedWriter(next.toPath(), StandardCharsets.UTF_8)) {
                new GsonBuilder().setPrettyPrinting()
                    .create()
                    .toJson(instance.worlds, w);
            }
            Files.move(next.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            ClientM.LOG.warn("Could not save {}", file, e);
        }
    }
}
