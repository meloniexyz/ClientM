package com.clientm.mixins;

import java.io.File;
import java.util.List;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiScreenResourcePacks;
import net.minecraft.client.resources.ResourcePackListEntry;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.compat.PackFolders;
import com.clientm.gui.PackFolderEntry;

/**
 * Resource packs shown folder by folder (see com.clientm.compat.PackFolders, which does the work). This mixin only
 * hands over the screen's lists: Mixin 0.7 failed to apply it with the folder code inside, crashing the game whenever
 * Options was opened.
 */
@Mixin(GuiScreenResourcePacks.class)
public abstract class MixinGuiScreenResourcePacks_Folders extends GuiScreen implements PackFolderEntry.Opener {

    @Shadow
    private List<ResourcePackListEntry> availableResourcePacks;

    @Shadow
    private List<ResourcePackListEntry> selectedResourcePacks;

    @Unique
    private Object clientm$state;

    @Inject(method = "initGui", at = @At("RETURN"))
    private void clientm$showFolders(CallbackInfo ci) {
        clientm$state = PackFolders.init(this, clientm$state, availableResourcePacks, selectedResourcePacks);
    }

    @Override
    public void clientm$openFolder(File folder) {
        PackFolders.open(this, clientm$state, folder, availableResourcePacks, selectedResourcePacks);
    }
}
