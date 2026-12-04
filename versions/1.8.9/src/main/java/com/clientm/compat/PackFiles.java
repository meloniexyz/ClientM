package com.clientm.compat;

import java.io.File;

import net.minecraft.client.resources.ResourcePackListEntry;
import net.minecraft.client.resources.ResourcePackListEntryFound;

import com.clientm.mixins.AccessorRepositoryEntry;

/**
 * The file or folder a listed resource pack comes from. Kept out of the pack screen mixin: Mixin 0.7 (1.8.9) fails to
 * apply a mixin that casts to another mixin's interface, and that failure crashed the game when Options was opened.
 */
public final class PackFiles {

    private PackFiles() {}

    public static File fileOf(ResourcePackListEntry e) {
        if (!(e instanceof ResourcePackListEntryFound)) return null;
        return ((AccessorRepositoryEntry) ((ResourcePackListEntryFound) e).func_148318_i()).clientm$file();
    }
}
