package com.clientm.gui;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;

import org.lwjgl.input.Keyboard;

import com.clientm.module.impl.WaypointsModule;
import com.clientm.module.impl.WaypointsModule.Waypoint;

/** Makes or changes one waypoint: its name, place and colour. */
public class WaypointEditScreen extends GuiScreen {

    private static final int SAVE = 0, CANCEL = 1, COLOUR = 2, DELETE = 3;
    private static final String[] LABELS = { "Name", "X", "Y", "Z" };

    private final GuiScreen parent;
    private final Waypoint waypoint;
    private final boolean isNew;
    private final String[] typed;
    private final GuiTextField[] fields = new GuiTextField[4];
    private final Waypoint preview = new Waypoint();
    private GuiButton saveButton, colourButton;
    private int left, top;

    public WaypointEditScreen(GuiScreen parent, Waypoint waypoint, boolean isNew) {
        this.parent = parent;
        this.waypoint = waypoint;
        this.isNew = isNew;
        preview.colour = waypoint.colour;
        typed = new String[] { waypoint.name, "" + waypoint.x, "" + waypoint.y, "" + waypoint.z };
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        left = width / 2 - 100;
        top = Math.max(24, height / 2 - 80);
        for (int i = 0; i < fields.length; i++) {
            if (fields[i] != null) typed[i] = fields[i].getText(); // the window changed size
            int x = fieldX(i), w = i == 0 ? 200 : 64, y = i == 0 ? top + 12 : top + 48;
            // #if MC189
            // $$ fields[i] = new GuiTextField(i, fontRendererObj, x, y, w, 18);
            // #else
            fields[i] = new GuiTextField(fontRendererObj, x, y, w, 18);
            // #endif
            fields[i].setMaxStringLength(i == 0 ? 32 : 9);
            fields[i].setText(typed[i]);
        }
        fields[0].setFocused(true);
        buttonList.clear();
        colourButton = new GuiButton(COLOUR, left, top + 76, 200, 20, "");
        saveButton = new GuiButton(SAVE, left, top + 102, 98, 20, "Save");
        buttonList.add(colourButton);
        buttonList.add(saveButton);
        buttonList.add(new GuiButton(CANCEL, left + 102, top + 102, 98, 20, "Cancel"));
        if (!isNew) buttonList.add(new GuiButton(DELETE, left, top + 126, 200, 20, "Delete waypoint"));
        refresh();
    }

    private int fieldX(int i) {
        return i == 0 ? left : left + (i - 1) * 68;
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    private static Integer number(String s) {
        try {
            return Integer.valueOf(s.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void refresh() {
        colourButton.displayString = "Colour: " + WaypointsModule.COLOUR_NAMES[preview.colour];
        boolean ok = !fields[0].getText()
            .trim()
            .isEmpty();
        for (int i = 1; i < fields.length; i++) ok &= number(fields[i].getText()) != null;
        saveButton.enabled = ok;
    }

    private void save() {
        if (!saveButton.enabled) return;
        waypoint.name = fields[0].getText()
            .trim();
        waypoint.x = number(fields[1].getText());
        waypoint.y = number(fields[2].getText());
        waypoint.z = number(fields[3].getText());
        waypoint.colour = preview.colour;
        waypoint.death = false; // changed by hand: the next death leaves it alone
        if (isNew) WaypointsModule.here()
            .add(waypoint);
        WaypointsModule.save();
        mc.displayGuiScreen(parent);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == SAVE) {
            save();
        } else if (button.id == CANCEL) {
            mc.displayGuiScreen(parent);
        } else if (button.id == COLOUR) {
            preview.colour = (preview.colour + 1) % WaypointsModule.COLOUR_NAMES.length;
            refresh();
        } else if (button.id == DELETE) {
            WaypointsModule.here()
                .remove(waypoint);
            WaypointsModule.save();
            mc.displayGuiScreen(parent);
        }
    }

    @Override
    protected void keyTyped(char c, int key) {
        if (key == Keyboard.KEY_ESCAPE) {
            mc.displayGuiScreen(parent);
        } else if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) {
            save();
        } else if (key == Keyboard.KEY_TAB) {
            int at = 0;
            for (int i = 0; i < fields.length; i++) if (fields[i].isFocused()) at = i;
            fields[at].setFocused(false);
            fields[(at + 1) % fields.length].setFocused(true);
        } else {
            for (GuiTextField f : fields) f.textboxKeyTyped(c, key);
            refresh();
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        for (GuiTextField f : fields) f.mouseClicked(mouseX, mouseY, button);
        super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void updateScreen() {
        for (GuiTextField f : fields) f.updateCursorCounter();
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        drawCenteredString(fontRendererObj, isNew ? "New waypoint" : "Edit waypoint", width / 2, top - 16, 0xFFFFFF);
        for (int i = 0; i < fields.length; i++) {
            drawString(fontRendererObj, LABELS[i], fieldX(i), i == 0 ? top : top + 36, 0xC0C0C0);
            fields[i].drawTextBox();
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
        Gui.drawRect(left + 182, top + 81, left + 192, top + 91, 0xFF000000 | preview.rgb());
    }
}
