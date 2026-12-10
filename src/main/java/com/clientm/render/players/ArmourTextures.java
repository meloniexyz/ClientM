package com.clientm.render.players;

import java.util.IdentityHashMap;
import java.util.Map;

import net.minecraft.client.renderer.entity.RenderBiped;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

/**
 * Armour textures without vanilla's per-frame String.format. Only for armour whose item keeps Forge's default
 * getArmorTexture (all of vanilla's); anything that picks its texture itself goes through vanilla every time.
 */
final class ArmourTextures {

    private ArmourTextures() {}

    /** Per item: [layer 1, layer 2, layer 1 overlay, layer 2 overlay]. */
    private static final Map<Item, ResourceLocation[]> cache = new IdentityHashMap<>();
    private static final Map<Class<?>, Boolean> plain = new IdentityHashMap<>();

    static ResourceLocation get(Entity entity, ItemStack stack, ItemArmor item, int slot, String type) {
        if (!plain(item.getClass())) return RenderBiped.getArmorResource(entity, stack, slot, type);
        ResourceLocation[] set = cache.get(item);
        if (set == null) {
            set = new ResourceLocation[4];
            cache.put(item, set);
        }
        int i = (slot == 2 ? 1 : 0) + (type == null ? 0 : 2);
        ResourceLocation r = set[i];
        if (r == null) {
            r = RenderBiped.getArmorResource(entity, stack, slot, type);
            if (type == null || "overlay".equals(type)) set[i] = r;
        }
        return r;
    }

    private static boolean plain(Class<?> c) {
        Boolean b = plain.get(c);
        if (b == null) {
            try {
                b = c.getMethod("getArmorTexture", ItemStack.class, Entity.class, int.class, String.class)
                    .getDeclaringClass() == Item.class;
            } catch (NoSuchMethodException e) {
                b = false;
            }
            plain.put(c, b);
        }
        return b;
    }
}
