package com.clientm.mixins;

import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.InventoryEffectRenderer;
import net.minecraft.inventory.Container;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.module.impl.CentredInventoryModule;

/**
 * Centred Inventory: undoes the shift to the right for potion effects as soon as the game made it, before the creative
 * inventory places its search field and page buttons from the same position.
 */
@Mixin(InventoryEffectRenderer.class)
public abstract class MixinInventoryEffectRenderer_Centred extends GuiContainer {

    private MixinInventoryEffectRenderer_Centred(Container container) {
        super(container);
    }

    @Inject(method = "initGui", at = @At("RETURN"))
    private void clientm$centre(CallbackInfo ci) {
        if (CentredInventoryModule.active()) this.guiLeft = (this.width - this.xSize) / 2;
    }
}
