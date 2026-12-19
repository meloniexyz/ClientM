package com.clientm.gui;

import java.util.List;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;

import com.clientm.module.impl.WaypointsModule;
import com.clientm.module.impl.WaypointsModule.Waypoint;

/** The waypoints of the server being played on, a page at a time. */
public class WaypointListScreen extends GuiScreen {

    private static final int DONE = 0, NEW = 1, BACK = 2, NEXT = 3, EDIT = 1000, SHOW = 100000;
    private static final int ROW = 22;

    private final GuiScreen parent;
    private int page, perPage, left;

    public WaypointListScreen(GuiScreen parent) {
        this.parent = parent;
    }

    @Override
    public void initGui() {
        List<Waypoint> all = WaypointsModule.here();
        left = width / 2 - 150;
        perPage = Math.max(1, (height - 74) / ROW);
        int last = Math.max(0, (all.size() - 1) / perPage);
        page = Math.max(0, Math.min(page, last));
        buttonList.clear();
        for (int i = page * perPage; i < Math.min(all.size(), (page + 1) * perPage); i++) {
            int y = rowY(i);
            buttonList.add(new GuiButton(SHOW + i, left + 200, y, 48, 20, all.get(i).visible ? "Shown" : "Hidden"));
            buttonList.add(new GuiButton(EDIT + i, left + 252, y, 48, 20, "Edit"));
        }
        int y = height - 28;
        GuiButton back = new GuiButton(BACK, left, y, 30, 20, "<");
        GuiButton next = new GuiButton(NEXT, left + 270, y, 30, 20, ">");
        back.enabled = page > 0;
        next.enabled = page < last;
        buttonList.add(back);
        buttonList.add(next);
        buttonList.add(new GuiButton(NEW, left + 34, y, 114, 20, "New waypoint"));
        buttonList.add(new GuiButton(DONE, left + 152, y, 114, 20, "Done"));
    }

    private int rowY(int i) {
        return 32 + (i - page * perPage) * ROW;
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        List<Waypoint> all = WaypointsModule.here();
        int id = button.id;
        if (id >= SHOW) {
            Waypoint w = all.get(id - SHOW);
            w.visible = !w.visible;
            button.displayString = w.visible ? "Shown" : "Hidden";
            WaypointsModule.save();
        } else if (id >= EDIT) {
            mc.displayGuiScreen(new WaypointEditScreen(this, all.get(id - EDIT), false));
        } else if (id == NEW) {
            mc.displayGuiScreen(new WaypointEditScreen(this, WaypointsModule.atPlayer(), true));
        } else if (id == DONE) {
            mc.displayGuiScreen(parent);
        } else {
            page += id == NEXT ? 1 : -1;
            initGui();
        }
    }

    private static String dimension(int d) {
        return d == 0 ? "Overworld" : d == -1 ? "Nether" : d == 1 ? "End" : "Dimension " + d;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        drawCenteredString(fontRendererObj, "Waypoints", width / 2, 14, 0xFFFFFF);
        List<Waypoint> all = WaypointsModule.here();
        if (all.isEmpty()) drawCenteredString(fontRendererObj, "None on this server yet", width / 2, 50, 0xA0A0A0);
        for (int i = page * perPage; i < Math.min(all.size(), (page + 1) * perPage); i++) {
            Waypoint w = all.get(i);
            int y = rowY(i);
            Gui.drawRect(left, y + 1, left + 4, y + 19, 0xFF000000 | w.rgb());
            drawString(fontRendererObj, w.name, left + 10, y + 1, 0xFFFFFF);
            String place = w.x + ", " + w.y + ", " + w.z + "  " + dimension(w.dimension);
            drawString(fontRendererObj, place, left + 10, y + 11, 0xA0A0A0);
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
    }
}
