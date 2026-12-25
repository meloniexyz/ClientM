package com.clientm.render;

import java.util.IdentityHashMap;
import java.util.List;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.IBakedModel;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.client.model.IPerspectiveAwareModel;
import net.minecraftforge.client.model.ISmartItemModel;

import org.lwjgl.opengl.GL11;

import com.clientm.module.impl.FastDrawingModule;

/**
 * Items as display lists. Vanilla copies every face of an item into a buffer each time it draws one, and an enchanted
 * item three times; a flat item such as a sword has well over a hundred faces. Each model is recorded once per colour
 * (plain, and that of the glint), by vanilla's own code, and called after that.
 *
 * Only the ordinary models of the game and Forge: those of other mods may look different every time. Items whose faces
 * are coloured by the stack (potions, dyed leather) stay with vanilla. CLIENTM_FAST_ITEMS=0 turns it off.
 */
public final class ItemLists {

    private static final boolean OFF = "0".equals(System.getenv("CLIENTM_FAST_ITEMS"));
    /** A colour that keeps changing is never worth recording. */
    private static final int RECORD_AT = 10;
    private static final int COLOURS = 4, MOST = 1024;

    /** The item renderer, as {@code MixinRenderItem_Lists} makes it. */
    public interface Vanilla {

        void clientm$drawModel(IBakedModel model, int colour, ItemStack stack);
    }

    private static final class Entry {

        boolean usable, tinted;
        final int[] colours = new int[COLOURS], asked = new int[COLOURS], lists = new int[COLOURS];
        /** The place a new colour takes next. The first place is for uncoloured drawing alone. */
        int turn = 1;
    }

    private static final IdentityHashMap<IBakedModel, Entry> entries = new IdentityHashMap<>();
    private static boolean recording;
    /** How many lists were made, for the benchmark. */
    public static int made;

    private ItemLists() {}

    /**
     * @param stack   may be null; else it may colour some faces
     * @param vanilla draws it the ordinary way, to be recorded
     * @return true when it was drawn; else vanilla has to
     */
    public static boolean draw(IBakedModel model, int colour, ItemStack stack, Vanilla vanilla) {
        if (OFF || recording || !FastDrawingModule.on() || !OptiFine.plainItems()) return false;
        Entry e = entries.get(model);
        if (e == null) {
            if (entries.size() >= MOST) clear();
            entries.put(model, e = look(model));
        }
        if (!e.usable || e.tinted && colour == -1 && stack != null) return false;
        int at = colour == -1 ? 0 : 1;
        if (at == 1) {
            while (at < COLOURS && (e.asked[at] == 0 || e.colours[at] != colour)) at++;
            if (at == COLOURS) {
                at = e.turn;
                e.turn = at % (COLOURS - 1) + 1;
                if (e.lists[at] != 0) GL11.glDeleteLists(e.lists[at], 1);
                e.lists[at] = e.asked[at] = 0;
                e.colours[at] = colour;
            }
        }
        if (e.lists[at] == 0) {
            if (++e.asked[at] < RECORD_AT || GL11.glGetInteger(GL11.GL_LIST_INDEX) != 0) return false;
            int list = GL11.glGenLists(1);
            if (list == 0) return false;
            e.lists[at] = list;
            made++;
            recording = true;
            GL11.glNewList(list, GL11.GL_COMPILE);
            try {
                vanilla.clientm$drawModel(model, colour, stack);
            } finally {
                GL11.glEndList();
                recording = false;
            }
        }
        GL11.glCallList(e.lists[at]);
        // As after vanilla's own drawing, which leaves the last vertex's colour behind.
        GlStateManager.resetColor();
        return true;
    }

    private static Entry look(IBakedModel model) {
        Entry e = new Entry();
        String name = model.getClass()
            .getName();
        e.usable = !(model instanceof ISmartItemModel) && (model.getClass() == SimpleBakedModel.class
            || model.getClass() == IPerspectiveAwareModel.MapWrapper.class
            || name.startsWith("net.minecraftforge.client.model.ItemLayerModel$")
            || name.startsWith("net.minecraftforge.client.model.ModelLoader$")
            || name.startsWith("net.minecraftforge.client.model.IFlexibleBakedModel$"));
        if (!e.usable) return e;
        for (EnumFacing side : EnumFacing.values()) e.tinted |= tinted(model.getFaceQuads(side));
        e.tinted |= tinted(model.getGeneralQuads());
        return e;
    }

    private static boolean tinted(List<BakedQuad> quads) {
        for (BakedQuad q : quads) if (q.hasTintIndex()) return true;
        return false;
    }

    public static void clear() {
        for (Entry e : entries.values()) for (int list : e.lists) if (list != 0) GL11.glDeleteLists(list, 1);
        entries.clear();
    }
}
