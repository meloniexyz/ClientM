package com.clientm.render.players;

import java.lang.reflect.Field;

import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.common.MinecraftForge;

import com.clientm.ClientM;

import cpw.mods.fml.common.eventhandler.Event;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.IEventListener;

/**
 * Which of the player render events some mod listens to. Vanilla posts about ten of them per player per frame; the
 * native path posts only those that have a listener, so anything that does listen still sees them. Checked again every
 * few hundred frames, since mods may register late.
 */
public final class EventGate {

    private EventGate() {}

    public static boolean livingPre, livingPost, specialsPre, specialsPost, setArmorModel;
    private static int busId = -1;
    private static int countdown;

    /** Refreshes the flags now and then; true if the native path may run at all. */
    public static boolean refresh() {
        if (--countdown > 0) return !setArmorModel;
        countdown = 600;
        if (busId < 0) {
            try {
                Field f = MinecraftForge.EVENT_BUS.getClass()
                    .getDeclaredField("busID");
                f.setAccessible(true);
                busId = f.getInt(MinecraftForge.EVENT_BUS);
            } catch (Throwable t) {
                ClientM.LOG
                    .warn("Native players: cannot read Forge's event bus id, posting every event ({})", t.toString());
                livingPre = livingPost = specialsPre = specialsPost = true;
                setArmorModel = false;
                countdown = Integer.MAX_VALUE;
                return true;
            }
        }
        livingPre = listened(new RenderLivingEvent.Pre(null, null, 0, 0, 0));
        livingPost = listened(new RenderLivingEvent.Post(null, null, 0, 0, 0));
        specialsPre = listened(new RenderPlayerEvent.Specials.Pre(null, null, 0));
        specialsPost = listened(new RenderPlayerEvent.Specials.Post(null, null, 0));
        // A mod that changes armour models per player needs vanilla's path for every player.
        setArmorModel = listened(new RenderPlayerEvent.SetArmorModel(null, null, 0, 0, null));
        return !setArmorModel;
    }

    private static boolean listened(Event e) {
        for (IEventListener l : e.getListenerList()
            .getListeners(busId)) {
            if (!(l instanceof EventPriority)) return true;
        }
        return false;
    }
}
