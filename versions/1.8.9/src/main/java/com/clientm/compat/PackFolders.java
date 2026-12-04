package com.clientm.compat;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiScreenResourcePacks;
import net.minecraft.client.resources.ResourcePackListEntry;
import net.minecraft.client.resources.ResourcePackListEntryFound;

import com.clientm.gui.PackFolderEntry;

/**
 * 1.8.9: shows the available resource packs folder by folder, the way they are kept on disk: the top of the
 * resourcepacks folder first, each folder of packs as an entry that opens it, and a back entry inside folders.
 * Selecting packs works as before; the selected side always shows every selected pack, wherever it lives.
 *
 * The work is done here rather than in the pack screen mixin, which only calls in: Mixin 0.7 (1.8.9) crashed while
 * applying a mixin with this code in it, and the crash came up whenever Options was opened.
 */
public final class PackFolders {

    private PackFolders() {}

    /** Per screen: every available (not selected) pack wherever it lives, and the folders. */
    private static final class State {

        final List<ResourcePackListEntry> all = new ArrayList<>();
        File root;
        File folder;
    }

    /** Called when the pack screen has built its lists. Returns the screen's state, to be passed back next time. */
    public static Object init(GuiScreen screen, Object state, List<ResourcePackListEntry> available,
        List<ResourcePackListEntry> selected) {
        State s = state instanceof State ? (State) state : new State();
        s.root = Minecraft.getMinecraft()
            .getResourcePackRepository()
            .getDirResourcepacks()
            .getAbsoluteFile();
        s.all.clear();
        s.all.addAll(available);
        // Reopening the screen (for example after the window is resized) keeps the folder that was open.
        if (s.folder == null || !s.folder.isDirectory()) s.folder = s.root;
        rebuild(screen, s, available, selected);
        return s;
    }

    public static void open(GuiScreen screen, Object state, File folder, List<ResourcePackListEntry> available,
        List<ResourcePackListEntry> selected) {
        if (!(state instanceof State)) return;
        State s = (State) state;
        s.folder = folder;
        rebuild(screen, s, available, selected);
    }

    private static void rebuild(GuiScreen screen, State s, List<ResourcePackListEntry> available,
        List<ResourcePackListEntry> selected) {
        // Packs moved between the two sides since the last rebuild.
        s.all.removeAll(selected);
        for (ResourcePackListEntry e : available) {
            if (e instanceof ResourcePackListEntryFound && !s.all.contains(e)) s.all.add(0, e);
        }

        GuiScreenResourcePacks self = (GuiScreenResourcePacks) screen;
        String here = s.folder.getAbsolutePath();
        List<ResourcePackListEntry> packs = new ArrayList<>();
        // Sub-folder of the open folder -> number of packs somewhere inside it.
        Map<String, int[]> folders = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        Map<String, File> folderFiles = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (ResourcePackListEntry e : s.all) {
            File file = PackFiles.fileOf(e);
            if (file == null) continue;
            File parent = file.getAbsoluteFile().getParentFile();
            if (parent == null) continue;
            String parentPath = parent.getAbsolutePath();
            if (parentPath.equalsIgnoreCase(here)) {
                packs.add(e);
            } else if (parentPath.toLowerCase(Locale.ROOT).startsWith(here.toLowerCase(Locale.ROOT) + File.separator)) {
                // The first folder below the open one on the way to this pack.
                String rest = parentPath.substring(here.length() + 1);
                int cut = rest.indexOf(File.separatorChar);
                String name = cut < 0 ? rest : rest.substring(0, cut);
                folders.computeIfAbsent(name, k -> new int[1])[0]++;
                folderFiles.put(name, new File(s.folder, name));
            }
        }

        available.clear();
        if (!here.equalsIgnoreCase(s.root.getAbsolutePath())) {
            File up = s.folder.getParentFile();
            String upName = up == null || up.getAbsolutePath().equalsIgnoreCase(s.root.getAbsolutePath())
                ? "resource packs" : up.getName();
            available.add(new PackFolderEntry(self, up == null ? s.root : up, true, "Up to " + upName));
        }
        for (Map.Entry<String, int[]> f : folders.entrySet()) {
            int n = f.getValue()[0];
            available.add(new PackFolderEntry(self, folderFiles.get(f.getKey()), false, n + (n == 1 ? " pack" : " packs")));
        }
        available.addAll(packs);
    }
}
