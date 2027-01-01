package com.clientm.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import com.clientm.ClientM;
import com.clientm.compat.PerformancePreset;
import com.clientm.module.Category;
import com.clientm.module.HudModule;
import com.clientm.module.Module;
import com.clientm.module.impl.HitFixModule;
import com.clientm.module.impl.KangetsuLyricsModule;
import com.clientm.module.impl.MeClipseModule;
import com.clientm.setting.ActionSetting;
import com.clientm.setting.BoolSetting;
import com.clientm.setting.ChoiceSetting;
import com.clientm.setting.DetailLine;
import com.clientm.setting.HelpBoolSetting;
import com.clientm.setting.InfoSetting;
import com.clientm.setting.IntSetting;
import com.clientm.setting.KeySetting;
import com.clientm.setting.NumberSetting;
import com.clientm.setting.PickSetting;
import com.clientm.setting.Setting;
import com.clientm.setting.TextFieldSetting;

/**
 * The whole ClientM interface in one screen ("Glass" layout). The game stays visible behind a see-through panel: on
 * the left the name, the categories and two links; on the right a grid of mod tiles with a search box. A tile's switch
 * turns the mod on or off, anywhere else on the tile opens its options in the same place (with a way back). "Edit HUD
 * layout" hides the panel so the HUD boxes can be dragged; every HUD box can be dragged whenever the panel is not over
 * it.
 */
public class ClientScreen extends GuiScreen {

    // ClientM's colours: black, the red accent and the purple of the presets
    private static final int GLASS = 0xF2000000 | Theme.PANEL;
    private static final int EDGE = Theme.over(0x1C);
    private static final int SPLIT = Theme.over(0x12);
    private static final int TILE = Theme.opaque(Theme.TILE);
    private static final int TILE_EDGE = Theme.over(0x12);
    private static final int HOVER = Theme.over(0x14);
    private static final int ROW_BG = Theme.over(0x09);
    private static final int TEXT = Theme.TEXT;
    private static final int TEXT_2 = Theme.TEXT_2;
    private static final int TEXT_3 = Theme.TEXT_3;
    private static final int ACCENT = Theme.opaque(Theme.ACCENT);
    private static final int PURPLE = Theme.opaque(Theme.PRESET);
    private static final int PURPLE_TINT = 0x29000000 | Theme.PRESET;
    private static final int INK = Theme.INK;
    private static final int SWITCH_OFF = Theme.opaque(Theme.SWITCH_OFF);

    private static final int RAIL_W = 92;
    private static final int CAT_ROW = 15;
    private static final int TILE_H = 46;
    private static final int GAP = 5;
    private static final int ROW = 17;
    private static final int SLIDER_W = 84;
    private static final int MIN_W = 60;
    private static final int MIN_H = 14;

    private static final String HUD_HINT = "Drag a HUD box to move it   Right-click: on/off   Middle-click: background";

    /** What the right side shows. */
    private enum View {
        GRID,
        OPTIONS,
        PRESETS
    }

    // Remembered between openings
    private static Category category; // null: all mods
    private static View view = View.GRID;
    private static String selectedId = "fps";
    private static boolean panelOpen = true;
    /** The MeClipse tab that is open while MeClipse is the selected mod. */
    private static int recorderTab;

    private Module selected;
    private long openedAt;
    private int gridScroll, listScroll;
    private String search = "";
    private boolean searchFocus;

    private final List<Module> shown = new ArrayList<>();
    private final PerformancePreset[] presets = PerformancePreset.values();

    // Smooth menu text; the HUD boxes keep Minecraft's font
    private SmoothFont f, bold, logo, big;

    private HudModule dragging;
    private int dragOffX, dragOffY;
    private IntSetting sliding;
    /** Hit Fix's rows; made again after each click on them, which may open or close details. */
    private List<Setting> hitFixRows;
    /** The key setting waiting for a key, if any. */
    private KeySetting binding;
    /** The Kangetsu Lyrics slider being dragged, if any. */
    private com.kangetsulyrics.setting.NumberSetting lyricSliding;

    // Geometry, recomputed in initGui
    private int sx, sy, sw, sh, mx, mw, gridY, gridH, cols, tileW, bodyY, bodyH;

    @Override
    public void initGui() {
        ClientM.modules.editing = true;
        Keyboard.enableRepeatEvents(true);
        int scale = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight).getScaleFactor();
        f = SmoothFont.get(scale, 9, false);
        bold = SmoothFont.get(scale, 9, true);
        big = SmoothFont.get(scale, 12, true);
        logo = SmoothFont.get(scale, 16, true);
        sw = Math.min(470, width - 20);
        sh = Math.min(270, height - 30);
        sx = (width - sw) / 2;
        sy = (height - sh) / 2;
        mx = sx + RAIL_W + 10;
        mw = sx + sw - 10 - mx;
        gridY = sy + 34;
        gridH = sy + sh - 10 - gridY;
        cols = Math.max(2, Math.min(4, (mw + GAP) / (96 + GAP)));
        tileW = (mw - (cols - 1) * GAP) / cols;
        bodyY = sy + 50;
        bodyH = sy + sh - 10 - bodyY;
        if (selected == null) {
            for (Module m : ClientM.modules.all()) if (m.id.equals(selectedId)) selected = m;
            if (selected == null) selected = ClientM.modules.all()
                .get(0);
        }
        hitFixRows = null; // the font or the room may have changed
        if (openedAt == 0) openedAt = System.currentTimeMillis();
        filter();
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        ClientM.modules.editing = false;
        TextFieldSetting.typing = null;
        if (NumberSetting.typing != null) MeClipseModule.finishTyping();
        ClientM.modules.save();
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    /** The tiles to show: the picked category (or all), narrowed by the search text. */
    private void filter() {
        shown.clear();
        String q = search.trim()
            .toLowerCase(Locale.ROOT);
        for (Module m : ClientM.modules.all()) {
            // MeClipse has its own place in the rail
            if (m.category == null) continue;
            if (category != null && m.category != category && q.isEmpty()) continue;
            if (!q.isEmpty() && !m.name.toLowerCase(Locale.ROOT)
                .contains(q)) continue;
            shown.add(m);
        }
        clampScroll();
    }

    private static int count(Category c) {
        int n = 0;
        for (Module m : ClientM.modules.all()) if (m.category != null && (c == null || m.category == c)) n++;
        return n;
    }

    private void select(Module m) {
        selected = m;
        selectedId = m.id;
        listScroll = 0;
        sliding = null;
        view = View.OPTIONS;
        panelOpen = true;
    }

    /** Opens the panel on one category's tiles. */
    public void showMods(Category c) {
        category = c;
        view = View.GRID;
        panelOpen = true;
        gridScroll = 0;
        search = "";
        if (f != null) filter();
    }

    /** Opens the panel on one of MeClipse's tabs. */
    public void showRecorder(int tab) {
        recorderTab = tab;
        search = "";
        select(MeClipseModule.get());
    }

    /** Opens the panel on one mod's options. */
    public void showSettings(Module module) {
        category = module.category;
        select(module);
        if (f != null) filter();
    }

    // ---------------------------------------------------------------- helpers

    private static boolean in(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    /** A block: square corners, as everywhere in the launcher's look (r is kept for the callers, unused). */
    private static void round(int x, int y, int w, int h, int r, int color) {
        Gui.drawRect(x, y, x + w, y + h, color);
    }

    /**
     * A square card with a one-pixel border and a heavier, darker bottom edge, like the launcher's wooden panels. The
     * border is drawn as thin edges, not under the fill, so a see-through fill does not show it through.
     */
    private static void outlined(int x, int y, int w, int h, int r, int edge, int fill) {
        Gui.drawRect(x + 1, y + 1, x + w - 1, y + h - 1, fill);
        Gui.drawRect(x + 1, y + 1, x + w - 1, y + 2, 0x12FFFFFF);
        Gui.drawRect(x, y, x + w, y + 1, edge);
        Gui.drawRect(x, y + 1, x + 1, y + h, edge);
        Gui.drawRect(x + w - 1, y + 1, x + w, y + h, edge);
        Gui.drawRect(x, y + h - 1, x + w, y + h, Theme.opaque(Theme.WOOD_D));
        Gui.drawRect(x + 1, y + h - 2, x + w - 1, y + h - 1, 0x30000000);
    }

    /** Faint plank lines over an area, as on the launcher's surfaces. */
    private static void planks(int x, int y, int w, int h) {
        for (int ly = y + 11; ly < y + h; ly += 12) Gui.drawRect(x, ly, x + w, ly + 1, Theme.alpha(Theme.WOOD, 0x12));
        for (int lx = x + 35; lx < x + w; lx += 36) Gui.drawRect(lx, y, lx + 1, y + h, Theme.alpha(Theme.WOOD, 0x0B));
    }

    private static void toggle(int x, int y, boolean on) {
        Gui.drawRect(x, y, x + 18, y + 9, on ? Theme.opaque(Theme.ACCENT_EDGE) : 0xFF000000);
        Gui.drawRect(x + 1, y + 1, x + 17, y + 8, on ? ACCENT : SWITCH_OFF);
        int kx = on ? x + 10 : x + 1;
        Gui.drawRect(kx, y + 1, kx + 7, y + 8, on ? 0xFFFFFFFF : 0xFF8A8A96);
        Gui.drawRect(kx, y + 7, kx + 7, y + 8, 0x40000000);
    }

    /** A small gear: an outlined square with notches, enough to read as "options" at this size. */
    private static void gear(int x, int y, int color) {
        Gui.drawRect(x + 1, y + 1, x + 6, y + 2, color);
        Gui.drawRect(x + 1, y + 5, x + 6, y + 6, color);
        Gui.drawRect(x + 1, y + 2, x + 2, y + 5, color);
        Gui.drawRect(x + 5, y + 2, x + 6, y + 5, color);
        Gui.drawRect(x + 3, y, x + 4, y + 1, color);
        Gui.drawRect(x + 3, y + 6, x + 4, y + 7, color);
        Gui.drawRect(x, y + 3, x + 1, y + 4, color);
        Gui.drawRect(x + 6, y + 3, x + 7, y + 4, color);
    }

    private void text(String s, int x, int y, int color) {
        f.draw(s, x, y, color);
    }

    private void centred(String s, int x, int y, int w, int h, int color) {
        f.draw(s, x + (w - f.width(s)) / 2, y + (h - 7) / 2, color);
    }

    private static int hudW(HudModule m) {
        return Math.max(m.scaledWidth(), MIN_W);
    }

    private static int hudH(HudModule m) {
        return Math.max(m.scaledHeight(), MIN_H);
    }

    private int hudX(HudModule m) {
        return Math.max(0, Math.min((int) (m.x * width), width - hudW(m)));
    }

    private int hudY(HudModule m) {
        return Math.max(0, Math.min((int) (m.y * height), height - hudH(m)));
    }

    /** Rows in the options list: "Show background" first for HUD mods, then the mod's own settings. */
    private int extraRows() {
        return selected instanceof HudModule ? 1 : 0;
    }

    /** The open mod's settings; MeClipse's are split over its tabs. */
    private List<Setting> settings() {
        if (selected instanceof HitFixModule) {
            if (hitFixRows == null) hitFixRows = ((HitFixModule) selected).rows(f::width, mw - 18);
            return hitFixRows;
        }
        return selected instanceof MeClipseModule ? ((MeClipseModule) selected).tab(recorderTab) : selected.settings;
    }

    /** MeClipse's own page or one of its tabs is open. */
    private boolean recorderOpen() {
        return view == View.OPTIONS && selected instanceof MeClipseModule;
    }

    private int rowCount() {
        if (selected instanceof KangetsuLyricsModule) return KangetsuLyricsModule.layout()
            .size();
        return extraRows() + settings().size();
    }

    private int gridContent() {
        int rows = (shown.size() + cols - 1) / cols;
        return rows * (TILE_H + GAP) - GAP;
    }

    private static int maxScroll(int content, int view) {
        return Math.max(0, content - view);
    }

    private void clampScroll() {
        gridScroll = Math.max(0, Math.min(gridScroll, maxScroll(gridContent(), gridH)));
        if (selected != null) listScroll = Math.max(0, Math.min(listScroll, maxScroll(rowCount() * ROW, bodyH)));
    }

    /** The "Mods" button shown while the panel is hidden for HUD editing. */
    private int reopenX() {
        return (width - 60) / 2;
    }

    // ---------------------------------------------------------------- drawing

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        // Faint fills (hover rows, plank lines) are below the alpha test's cut-off: switch it off for this screen
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        Gui.drawRect(0, 0, width, height, panelOpen ? 0x58000000 : 0x30000000);
        drawHud(mouseX, mouseY);

        if (!panelOpen) {
            // HUD editing: a button to bring the panel back, and how dragging works
            int bx = reopenX();
            round(bx, 6, 60, 16, 3, in(mouseX, mouseY, bx, 6, 60, 16) ? Theme.opaque(Theme.ACCENT_HI) : ACCENT);
            bold.draw("Mods", bx + (60 - bold.width("Mods")) / 2, 11, INK);
            f.drawShadowed(HUD_HINT, (width - f.width(HUD_HINT)) / 2, height - 11, TEXT_2);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            return;
        }
        float t = Math.min(1f, (System.currentTimeMillis() - openedAt) / 140f);
        GL11.glPushMatrix();
        GL11.glTranslatef(0f, (1f - t) * (1f - t) * 8f, 0f);
        // A soft accent glow around the panel, the panel with plank lines, and the accent strip along its top
        Glow.draw(sx + sw / 2f, sy + sh / 2f, sw / 2f + 60, sh / 2f + 50, Theme.ACCENT, 0.22f);
        Gui.drawRect(sx + 3, sy + sh, sx + sw + 3, sy + sh + 3, 0x70000000);
        outlined(sx, sy, sw, sh, 3, EDGE, GLASS);
        Gui.drawRect(sx + 1, sy + 1, sx + RAIL_W, sy + sh - 2, Theme.over(0x06));
        planks(sx + 1, sy + 3, sw - 2, sh - 5);
        Gui.drawRect(sx, sy, sx + sw, sy + 1, Theme.opaque(Theme.ACCENT_HI));
        Gui.drawRect(sx, sy + 1, sx + sw, sy + 2, ACCENT);
        Gui.drawRect(sx, sy + 2, sx + sw, sy + 3, Theme.opaque(Theme.ACCENT_D));
        Gui.drawRect(sx + RAIL_W, sy + 3, sx + RAIL_W + 1, sy + sh - 2, SPLIT);
        drawRail(mouseX, mouseY);
        if (view == View.GRID) drawGrid(mouseX, mouseY);
        else if (view == View.OPTIONS) drawOptions(mouseX, mouseY);
        else drawPresets(mouseX, mouseY);
        GL11.glPopMatrix();
        GL11.glEnable(GL11.GL_ALPHA_TEST);
    }

    private void drawHud(int mouseX, int mouseY) {
        boolean overPanel = panelOpen && in(mouseX, mouseY, sx, sy, sw, sh);
        for (HudModule m : ClientM.modules.hud()) {
            int x = hudX(m);
            int y = hudY(m);
            int w = hudW(m);
            int h = hudH(m);
            boolean empty = m.width() <= 0 || m.height() <= 0;

            GL11.glPushMatrix();
            GL11.glTranslatef(x, y, 0f);
            if (empty) {
                Gui.drawRect(0, 0, w, h, 0x6F000000);
                fontRendererObj.drawStringWithShadow(m.name, 3, 3, 0xFFFFFF);
            } else {
                GL11.glPushMatrix();
                GL11.glScalef(m.scale(), m.scale(), 1f);
                m.render(fontRendererObj);
                GL11.glPopMatrix();
            }
            if (!m.enabled) Gui.drawRect(0, 0, w, h, 0xB0200000);
            GL11.glPopMatrix();

            boolean hover = !overPanel && in(mouseX, mouseY, x, y, w, h);
            int border = hover || m == dragging ? ACCENT : 0x50FFFFFF;
            Gui.drawRect(x - 1, y - 1, x + w + 1, y, border);
            Gui.drawRect(x - 1, y + h, x + w + 1, y + h + 1, border);
            Gui.drawRect(x - 1, y, x, y + h, border);
            Gui.drawRect(x + w, y, x + w + 1, y + h, border);
            if (hover) {
                String label = m.enabled ? m.name : m.name + " (off)";
                fontRendererObj.drawStringWithShadow(label, x, y < 12 ? y + h + 3 : y - 10, Theme.ACCENT_TEXT);
            }
        }
    }

    /** The categories the rail lists: null stands for "All mods". */
    private static Category[] railCategories() {
        Category[] all = Category.values();
        Category[] out = new Category[all.length + 1];
        System.arraycopy(all, 0, out, 1, all.length);
        return out;
    }

    private int catY(int i) {
        return sy + 34 + i * CAT_ROW;
    }

    /** MeClipse and, below it, its tabs: under the categories, closer together when the panel is low. */
    private int recorderY(int i) {
        int top = catY(Category.values().length + 1) + 1;
        return i == 0 ? top : top + CAT_ROW - 1 + (i - 1) * recorderRow();
    }

    private int recorderRow() {
        int room = linkY(0) - 3 - recorderY(0) - CAT_ROW + 1;
        return Math.max(9, Math.min(13, room / (MeClipseModule.TABS.length - 1)));
    }

    private int linkY(int i) {
        return sy + sh - 30 + i * 13;
    }

    private void drawRail(int mouseX, int mouseY) {
        // Name: "Client" in white, "M" in the accent colour
        int lx = sx + 10;
        logo.drawShadowed("Client", lx, sy + 11, TEXT);
        logo.drawShadowed("M", lx + logo.width("Client"), sy + 11, Theme.ACCENT_TEXT);

        Category[] cats = railCategories();
        int x = sx + 6;
        int w = RAIL_W - 12;
        for (int i = 0; i < cats.length; i++) {
            int y = catY(i);
            Category c = cats[i];
            boolean on = view != View.PRESETS && !recorderOpen() && search.isEmpty() && c == category;
            if (on) {
                // The chosen category: the raised accent block, glowing
                Glow.draw(x + w / 2f, y + (CAT_ROW - 2) / 2f, w / 2f + 14, CAT_ROW, Theme.ACCENT, 0.35f);
                MenuTheme.button(x, y, w, CAT_ROW - 2, 2);
            } else if (in(mouseX, mouseY, x, y, w, CAT_ROW - 2)) round(x, y, w, CAT_ROW - 2, 2, HOVER);
            (on ? bold : f).draw(c == null ? "All mods" : c.label, x + 7, y + 3, on ? 0xFFFFFF : TEXT_2);
            String n = Integer.toString(count(c));
            text(n, x + w - 5 - f.width(n), y + 3, on ? 0xFFFFFF : TEXT_3);
        }

        if (MeClipseModule.get() != null) for (int i = 0; i < MeClipseModule.TABS.length; i++) {
            int y = recorderY(i);
            int h = i == 0 ? CAT_ROW - 2 : recorderRow() - 1;
            boolean on = recorderOpen() && recorderTab == i;
            if (on) {
                Glow.draw(x + w / 2f, y + h / 2f, w / 2f + 14, h + 2, Theme.ACCENT, 0.35f);
                MenuTheme.button(x, y, w, h, 2);
            } else if (in(mouseX, mouseY, x, y, w, h)) round(x, y, w, h, 2, HOVER);
            int color = on ? 0xFFFFFF : i == 0 ? TEXT_2 : TEXT_3;
            (on ? bold : f).draw(MeClipseModule.TABS[i], x + (i == 0 ? 7 : 15), y + (h - 7) / 2, color);
            // Switched on: a small light next to the name
            if (i == 0 && MeClipseModule.get().enabled)
                round(x + w - 9, y + (h - 4) / 2, 4, 4, 1, on ? 0xFFFFFFFF : ACCENT);
        }

        String[] links = { "Edit HUD layout", "Video presets" };
        for (int i = 0; i < links.length; i++) {
            int y = linkY(i);
            boolean on = i == 1 && view == View.PRESETS;
            boolean hover = in(mouseX, mouseY, x, y - 2, w, 12);
            text(links[i], x + 4, y, on ? PURPLE : hover ? TEXT : TEXT_3);
        }
    }

    private void drawSearch(int mouseX, int mouseY) {
        int w = Math.min(120, mw / 2);
        int x = mx + mw - w;
        int y = sy + 10;
        outlined(
            x,
            y,
            w,
            15,
            3,
            searchFocus ? PURPLE : Theme.over(0x30),
            searchFocus ? Theme.opaque(Theme.TILE_HI) : Theme.opaque(Theme.FIELD));
        boolean blink = searchFocus && (System.currentTimeMillis() / 500) % 2 == 0;
        if (search.isEmpty() && !searchFocus) text("Search mods...", x + 7, y + 4, TEXT_3);
        else text(f.trim(search, w - 16) + (blink ? "_" : ""), x + 7, y + 4, TEXT);
    }

    private String title() {
        if (!search.isEmpty()) return "Search";
        return category == null ? "All mods" : category.label;
    }

    private void drawGrid(int mouseX, int mouseY) {
        big.draw(title(), mx, sy + 12, TEXT);
        drawSearch(mouseX, mouseY);
        if (shown.isEmpty()) text("No mods match \"" + search + "\"", mx + 2, gridY + 4, TEXT_3);

        // Tiles outside the grid area are skipped; ones cut by its edge are clipped with a scissor.
        ScaledResolution res = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight);
        int s = res.getScaleFactor();
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(mx * s, mc.displayHeight - (gridY + gridH) * s, (mw + 2) * s, gridH * s);
        boolean inGrid = in(mouseX, mouseY, mx, gridY, mw, gridH);
        for (int i = 0; i < shown.size(); i++) {
            Module m = shown.get(i);
            int x = mx + (i % cols) * (tileW + GAP);
            int y = gridY + (i / cols) * (TILE_H + GAP) - gridScroll;
            if (y + TILE_H < gridY || y > gridY + gridH) continue;
            boolean hover = inGrid && in(mouseX, mouseY, x, y, tileW, TILE_H);
            boolean sel = m == selected;
            if (hover || sel) Glow.draw(
                x + tileW / 2f,
                y + TILE_H / 2f,
                tileW / 2f + 16,
                TILE_H / 2f + 14,
                Theme.ACCENT,
                sel ? 0.30f : 0.18f);
            outlined(
                x,
                y,
                tileW,
                TILE_H,
                3,
                sel || hover ? ACCENT : Theme.alpha(Theme.WOOD, 0x70),
                hover ? Theme.opaque(Theme.TILE_HI) : TILE);
            bold.draw(bold.trim(m.name, tileW - 14), x + 7, y + 7, TEXT);
            String d = m.description();
            if (d != null) text(f.trim(d, tileW - 14), x + 7, y + 18, TEXT_3);
            if (m.toggleable()) toggle(x + 7, y + TILE_H - 15, m.enabled);
            else text("Open", x + 7, y + TILE_H - 14, PURPLE);
            boolean gearHover = hover && mouseX >= x + tileW - 18 && mouseY >= y + TILE_H - 18;
            gear(x + tileW - 15, y + TILE_H - 14, gearHover ? Theme.opaque(Theme.TEXT) : Theme.opaque(Theme.TEXT_3));
        }
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        scrollbar(sx + sw - 5, gridY, gridH, gridContent(), gridScroll);
    }

    private void drawOptions(int mouseX, int mouseY) {
        int right = mx + mw;
        // Back to the tiles
        boolean backHover = in(mouseX, mouseY, mx, sy + 9, 14, 16);
        outlined(mx, sy + 9, 14, 16, 3, backHover ? PURPLE : TILE_EDGE, Theme.opaque(Theme.FIELD));
        text("<", mx + 5, sy + 13, backHover ? TEXT : TEXT_2);
        boolean recorder = selected instanceof MeClipseModule;
        String title = recorder && recorderTab > 0 ? "MeClipse: " + MeClipseModule.TABS[recorderTab] : selected.name;
        big.draw(title, mx + 22, sy + 12, TEXT);
        if (selected.toggleable()) toggle(right - 20, sy + 13, selected.enabled);
        String d = selected.description();
        if (recorder) drawTip(mouseX, mouseY, d);
        else if (d != null) text(f.trim(d, mw - 24), mx + 22, sy + 30, TEXT_3);
        Gui.drawRect(mx, bodyY - 5, right, bodyY - 4, SPLIT);

        int extra = extraRows();
        int rows = rowCount();
        int lw = mw;
        boolean versions = selected instanceof HitFixModule; // names stand out from the line under them
        List<Object> lyrics = selected instanceof KangetsuLyricsModule ? KangetsuLyricsModule.layout() : null;
        String help = null; // drawn last, over the rows
        if (rows == 0) text("No options", mx + 6, bodyY + 5, TEXT_3);
        for (int i = 0; i < rows; i++) {
            int y = bodyY + i * ROW - listScroll;
            if (y < bodyY || y + ROW > bodyY + bodyH) continue;
            if (lyrics != null && lyrics.get(i) instanceof String) {
                drawLyricHeading((String) lyrics.get(i), y);
                continue;
            }
            boolean hover = in(mouseX, mouseY, mx, y, lw, ROW - 1);
            if (hover) round(mx, y, lw, ROW - 1, 2, HOVER);
            else if ((i & 1) == 1) round(mx, y, lw, ROW - 1, 2, ROW_BG);

            if (lyrics != null) {
                drawLyricRow(lyrics.get(i), y, mouseX, hover);
                continue;
            }
            if (i < extra) {
                text("Show background", mx + 6, y + 5, TEXT);
                toggle(right - 24, y + 4, ((HudModule) selected).background);
                continue;
            }
            Setting s = settings().get(i - extra);
            if (s instanceof HelpBoolSetting) {
                text(s.name, mx + 12, y + 5, TEXT);
                int x = mx + 17 + f.width(s.name);
                boolean over = in(mouseX, mouseY, x - 2, y + 1, 13, ROW - 3);
                infoCircle(x, y + 4, over ? ACCENT : Theme.opaque(TEXT_2));
                if (over) help = ((HelpBoolSetting) s).help;
                toggle(right - 24, y + 4, ((BoolSetting) s).value);
            } else if (s instanceof PickSetting) {
                boolean picked = ((PickSetting) s).picked();
                String button = picked ? "In use" : ((PickSetting) s).button;
                int bw = f.width("In use") + 12;
                if (picked) Gui.drawRect(mx, y, mx + 2, y + ROW - 1, ACCENT);
                bold.draw(s.name, mx + 6, y + 5, TEXT);
                round(right - 6 - bw, y + 2, bw, 12, 2, picked || hover ? ACCENT : SWITCH_OFF);
                centred(button, right - 6 - bw, y + 2, bw, 12, TEXT);
            } else if (s instanceof BoolSetting) {
                (versions ? bold : f).draw(f.trim(s.name, lw - 40), mx + 6, y + 5, TEXT);
                toggle(right - 24, y + 4, ((BoolSetting) s).value);
            } else if (s instanceof ChoiceSetting) {
                // "< Label >" selector
                ChoiceSetting c = (ChoiceSetting) s;
                text(f.trim(c.name, lw - SLIDER_W - 20), mx + 6, y + 5, TEXT);
                int x = right - 6 - SLIDER_W;
                round(x, y + 2, SLIDER_W, 12, 2, SWITCH_OFF);
                text("<", x + 5, y + 4, TEXT_2);
                text(">", x + SLIDER_W - 5 - f.width(">"), y + 4, TEXT_2);
                centred(c.label(), x, y + 2, SLIDER_W, 12, TEXT);
            } else if (s instanceof DetailLine) {
                text(s.name, mx + 12, y + 5, TEXT_3);
            } else if (s instanceof InfoSetting) {
                (versions ? bold : f).draw(s.name, mx + 6, y + 5, TEXT);
                String v = f.trim(((InfoSetting) s).text.get(), lw - 24 - f.width(s.name));
                text(v, right - 6 - f.width(v), y + 5, TEXT_2);
            } else if (s instanceof TextFieldSetting) {
                // A wider field; while typing, the end of a long text is what shows
                int w = textFieldW(), x = right - 6 - w;
                boolean typing = TextFieldSetting.typing == s;
                String v = ((TextFieldSetting) s).value;
                text(f.trim(s.name, lw - w - 20), mx + 6, y + 5, TEXT);
                outlined(x, y + 1, w, 14, 2, typing || hover ? ACCENT : TILE_EDGE, Theme.opaque(Theme.FIELD));
                if (typing) {
                    while (f.width(v) > w - 16) v = v.substring(1);
                    text(v + ((System.currentTimeMillis() / 400) % 2 == 0 ? "_" : ""), x + 5, y + 4, TEXT);
                } else if (v.isEmpty()) text("Click to type", x + 5, y + 4, TEXT_3);
                else text(f.trim(v, w - 10), x + 5, y + 4, TEXT);
            } else if (s instanceof NumberSetting) {
                // A field to type the number into
                int x = right - 6 - SLIDER_W;
                boolean typing = NumberSetting.typing == s;
                text(f.trim(s.name, lw - SLIDER_W - 20), mx + 6, y + 5, TEXT);
                outlined(x, y + 1, SLIDER_W, 14, 2, typing || hover ? ACCENT : TILE_EDGE, Theme.opaque(Theme.FIELD));
                centred(((NumberSetting) s).label(), x, y + 2, SLIDER_W, 12, TEXT);
            } else if (s instanceof IntSetting) {
                IntSetting n = (IntSetting) s;
                text(f.trim(n.name, lw - SLIDER_W - 40), mx + 6, y + 5, TEXT);
                int x = right - 6 - SLIDER_W;
                int filled = n.max == n.min ? 0 : (n.value - n.min) * SLIDER_W / (n.max - n.min);
                String v = Integer.toString(n.value);
                text(v, x - 6 - f.width(v), y + 5, TEXT_2);
                Gui.drawRect(x, y + 7, x + SLIDER_W, y + 9, SWITCH_OFF);
                Gui.drawRect(x, y + 7, x + filled, y + 9, ACCENT);
                round(x + filled - 2, y + 4, 5, 8, 1, 0xFFFFFFFF);
            } else if (s instanceof ActionSetting) {
                ActionSetting a = (ActionSetting) s;
                int bw = f.width(a.button) + 12;
                text(f.trim(a.name, lw - bw - 16), mx + 6, y + 5, versions ? TEXT_2 : TEXT);
                round(right - 6 - bw, y + 2, bw, 12, 2, hover && mouseX >= right - 6 - bw ? ACCENT : SWITCH_OFF);
                centred(a.button, right - 6 - bw, y + 2, bw, 12, TEXT);
            } else if (s instanceof KeySetting) {
                int x = right - 6 - SLIDER_W;
                text(f.trim(s.name, lw - SLIDER_W - 20), mx + 6, y + 5, TEXT);
                round(x, y + 2, SLIDER_W, 12, 2, s == binding ? ACCENT : SWITCH_OFF);
                centred(
                    f.trim(s == binding ? "Press a key" : ((KeySetting) s).label(), SLIDER_W - 4),
                    x,
                    y + 2,
                    SLIDER_W,
                    12,
                    TEXT);
            }
        }
        scrollbar(sx + sw - 5, bodyY, bodyH, rows * ROW, listScroll);
        if (help != null) drawHelp(help, mouseX, mouseY);
    }

    /** An "i" in a circle, 9 pixels wide. */
    private static void infoCircle(int x, int y, int color) {
        Gui.drawRect(x + 3, y, x + 6, y + 1, color);
        Gui.drawRect(x + 3, y + 8, x + 6, y + 9, color);
        Gui.drawRect(x, y + 3, x + 1, y + 6, color);
        Gui.drawRect(x + 8, y + 3, x + 9, y + 6, color);
        for (int side = 0; side < 2; side++) {
            int a = side == 0 ? 1 : 7, b = side == 0 ? 2 : 6;
            Gui.drawRect(x + 1, y + b, x + 2, y + b + 1, color);
            Gui.drawRect(x + 7, y + b, x + 8, y + b + 1, color);
            Gui.drawRect(x + 2, y + a, x + 3, y + a + 1, color);
            Gui.drawRect(x + 6, y + a, x + 7, y + a + 1, color);
        }
        Gui.drawRect(x + 4, y + 2, x + 5, y + 3, color);
        Gui.drawRect(x + 4, y + 4, x + 5, y + 7, color);
    }

    /** A box with an option's explanation, next to the mouse and inside the window. */
    private void drawHelp(String help, int mouseX, int mouseY) {
        List<String> lines = HitFixModule.wrap(help, f::width, Math.min(200, mw - 24));
        int w = 0;
        for (String line : lines) w = Math.max(w, f.width(line));
        w += 12;
        int h = lines.size() * 11 + 9;
        int x = Math.max(4, Math.min(mouseX + 10, width - w - 4));
        int y = mouseY + 12 + h <= height - 4 ? mouseY + 12 : Math.max(4, mouseY - h - 6);
        outlined(x, y, w, h, 2, ACCENT, Theme.opaque(Theme.FIELD));
        for (int i = 0; i < lines.size(); i++) text(lines.get(i), x + 6, y + 5 + i * 11, TEXT);
    }

    private int textFieldW() {
        return Math.min(220, mw - 80);
    }

    /** What the MeClipse setting under the mouse does, in up to two lines under the title; else the status. */
    private void drawTip(int mouseX, int mouseY, String status) {
        String tip = status;
        int i = (mouseY - bodyY + listScroll) / ROW;
        if (in(mouseX, mouseY, mx, bodyY, mw, bodyH) && i < settings().size())
            tip = ((MeClipseModule) selected).tip(settings().get(i));
        int w = mw - 2, y = sy + 28;
        if (f.width(tip) <= w) {
            text(tip, mx + 1, y + 3, TEXT_3);
            return;
        }
        int cut = tip.length();
        while (cut > 0 && f.width(tip.substring(0, cut)) > w) cut = tip.lastIndexOf(' ', cut - 1);
        if (cut <= 0) cut = tip.length();
        text(tip.substring(0, cut), mx + 1, y, TEXT_3);
        text(
            f.trim(
                tip.substring(cut)
                    .trim(),
                w),
            mx + 1,
            y + 8,
            TEXT_3);
    }

    private int presetY(int i) {
        return sy + 50 + i * 22;
    }

    private void drawPresets(int mouseX, int mouseY) {
        big.draw("Video presets", mx, sy + 12, TEXT);
        text("One click sets Minecraft's and Angelica's video options.", mx, sy + 30, TEXT_3);
        for (int i = 0; i < presets.length; i++) {
            int y = presetY(i);
            boolean on = presets[i] == PerformancePreset.last;
            boolean hover = in(mouseX, mouseY, mx, y, mw, 18);
            if (on) round(mx, y, mw, 18, 3, PURPLE);
            else outlined(
                mx,
                y,
                mw,
                18,
                3,
                hover ? Theme.over(0x30) : TILE_EDGE,
                hover ? Theme.opaque(Theme.TILE_HI) : TILE);
            bold.draw(presets[i].label, mx + 9, y + 6, on ? INK : TEXT);
        }
    }

    private static void scrollbar(int x, int y, int h, int content, int scroll) {
        if (content <= h) return;
        int thumb = Math.max(10, h * h / content);
        int ty = y + Math.min(h - thumb, (h - thumb) * scroll / Math.max(1, content - h));
        round(x, ty, 2, thumb, 1, PURPLE);
    }

    // ---------------------------------------------------------------- Kangetsu Lyrics rows

    /** Swatch size and spacing for the lyrics colour pickers. */
    private static final int SWATCH = 9, SWATCH_GAP = 2;

    private void drawLyricHeading(String title, int y) {
        if (title.isEmpty()) return;
        bold.draw(title, mx + 6, y + 6, PURPLE);
        Gui.drawRect(mx + 10 + f.width(title) + 6, y + 10, mx + mw - 6, y + 11, SPLIT);
    }

    private void drawLyricRow(Object o, int y, int mouseX, boolean hover) {
        int right = mx + mw;
        int lw = mw;
        if (o instanceof com.kangetsulyrics.setting.BoolSetting) {
            com.kangetsulyrics.setting.BoolSetting b = (com.kangetsulyrics.setting.BoolSetting) o;
            text(f.trim(b.name, lw - 40), mx + 6, y + 5, TEXT);
            toggle(right - 24, y + 4, b.on());
        } else if (o instanceof com.kangetsulyrics.setting.ModeSetting) {
            com.kangetsulyrics.setting.ModeSetting c = (com.kangetsulyrics.setting.ModeSetting) o;
            int w = Math.max(SLIDER_W, f.width(c.current()) + 22);
            text(f.trim(c.name, lw - w - 20), mx + 6, y + 5, TEXT);
            int x = right - 6 - w;
            round(x, y + 2, w, 12, 2, SWITCH_OFF);
            text("<", x + 5, y + 4, TEXT_2);
            text(">", x + w - 5 - f.width(">"), y + 4, TEXT_2);
            centred(c.current(), x, y + 2, w, 12, TEXT);
        } else if (o instanceof com.kangetsulyrics.setting.NumberSetting) {
            com.kangetsulyrics.setting.NumberSetting n = (com.kangetsulyrics.setting.NumberSetting) o;
            String v = n.display();
            int x = right - 6 - SLIDER_W;
            text(f.trim(n.name, lw - SLIDER_W - f.width(v) - 24), mx + 6, y + 5, TEXT);
            text(v, x - 6 - f.width(v), y + 5, TEXT_2);
            Gui.drawRect(x, y + 7, x + SLIDER_W, y + 9, SWITCH_OFF);
            int lo = Math.round(n.fraction() * SLIDER_W);
            if (n instanceof com.kangetsulyrics.setting.RangeSetting) {
                int hi = Math.round(((com.kangetsulyrics.setting.RangeSetting) n).hiFraction() * SLIDER_W);
                Gui.drawRect(x + lo, y + 7, x + hi, y + 9, ACCENT);
                round(x + lo - 2, y + 4, 5, 8, 1, 0xFFFFFFFF);
                round(x + hi - 2, y + 4, 5, 8, 1, 0xFFFFFFFF);
            } else {
                Gui.drawRect(x, y + 7, x + lo, y + 9, ACCENT);
                round(x + lo - 2, y + 4, 5, 8, 1, 0xFFFFFFFF);
            }
        } else if (o instanceof com.kangetsulyrics.setting.ColorSetting) {
            com.kangetsulyrics.setting.ColorSetting c = (com.kangetsulyrics.setting.ColorSetting) o;
            int[] presets = com.kangetsulyrics.setting.ColorSetting.PRESETS;
            int x0 = right - 6 - (presets.length * (SWATCH + SWATCH_GAP) - SWATCH_GAP);
            text(f.trim(c.name, x0 - mx - 14), mx + 6, y + 5, TEXT);
            for (int k = 0; k < presets.length; k++) {
                int sx0 = x0 + k * (SWATCH + SWATCH_GAP);
                if (presets[k] == c.argb()) round(sx0 - 1, y + 3, SWATCH + 2, SWATCH + 2, 2, 0xFFFFFFFF);
                round(sx0, y + 4, SWATCH, SWATCH, 2, presets[k] | 0xFF000000);
            }
        } else if (o instanceof com.kangetsulyrics.setting.ActionSetting) {
            com.kangetsulyrics.setting.ActionSetting a = (com.kangetsulyrics.setting.ActionSetting) o;
            String label = a.label.get();
            if (a.name.equals("Status")) {
                // the status line is read-only: what is playing and how the lyrics are doing
                text("Status", mx + 6, y + 5, TEXT);
                String v = f.trim(label, lw - 60);
                text(v, right - 6 - f.width(v), y + 5, TEXT_2);
                return;
            }
            int bw = f.width(label) + 12;
            text(f.trim(a.name, lw - bw - 16), mx + 6, y + 5, TEXT);
            round(right - 6 - bw, y + 2, bw, 12, 2, hover && mouseX >= right - 6 - bw ? ACCENT : SWITCH_OFF);
            centred(label, right - 6 - bw, y + 2, bw, 12, TEXT);
        }
    }

    private void clickLyricRow(Object o, int mouseX) {
        int right = mx + mw;
        if (o instanceof com.kangetsulyrics.setting.BoolSetting) {
            ((com.kangetsulyrics.setting.BoolSetting) o).toggle();
        } else if (o instanceof com.kangetsulyrics.setting.ModeSetting) {
            com.kangetsulyrics.setting.ModeSetting c = (com.kangetsulyrics.setting.ModeSetting) o;
            int w = Math.max(SLIDER_W, f.width(c.current()) + 22);
            // left half of the selector goes back, anywhere else on the row goes forward
            c.cycle(mouseX >= right - 6 - w && mouseX < right - 6 - w / 2 ? -1 : 1);
        } else if (o instanceof com.kangetsulyrics.setting.NumberSetting) {
            if (mouseX < right - 10 - SLIDER_W) return;
            com.kangetsulyrics.setting.NumberSetting n = (com.kangetsulyrics.setting.NumberSetting) o;
            if (n instanceof com.kangetsulyrics.setting.RangeSetting)
                ((com.kangetsulyrics.setting.RangeSetting) n).pickHandle(lyricFraction(mouseX));
            lyricSliding = n;
            slideLyric(n, mouseX);
            return;
        } else if (o instanceof com.kangetsulyrics.setting.ColorSetting) {
            int[] presets = com.kangetsulyrics.setting.ColorSetting.PRESETS;
            int x0 = right - 6 - (presets.length * (SWATCH + SWATCH_GAP) - SWATCH_GAP);
            int k = (mouseX - x0) / (SWATCH + SWATCH_GAP);
            if (mouseX < x0 || k < 0 || k >= presets.length) return;
            ((com.kangetsulyrics.setting.ColorSetting) o).set(presets[k]);
        } else if (o instanceof com.kangetsulyrics.setting.ActionSetting) {
            com.kangetsulyrics.setting.ActionSetting a = (com.kangetsulyrics.setting.ActionSetting) o;
            if (a.name.equals("Status")) return;
            if (mouseX >= right - 18 - f.width(a.label.get())) a.action.run();
        } else {
            return;
        }
        lyricsChanged();
    }

    private float lyricFraction(int mouseX) {
        int x = mx + mw - 6 - SLIDER_W;
        return Math.max(0f, Math.min(1f, (mouseX - x) / (float) SLIDER_W));
    }

    private void slideLyric(com.kangetsulyrics.setting.NumberSetting n, int mouseX) {
        n.setFraction(lyricFraction(mouseX));
    }

    /** Same as the mod's own menu after a change: presets notice, and the file is saved. */
    private static void lyricsChanged() {
        com.kangetsulyrics.LyricsSettings s = com.kangetsulyrics.KangetsuLyrics.SETTINGS;
        if (s == null) return;
        s.tickPreset();
        s.save();
    }

    // ---------------------------------------------------------------- input

    private void slide(IntSetting s, int mouseX) {
        int x = mx + mw - 6 - SLIDER_W;
        float frac = Math.max(0f, Math.min(1f, (mouseX - x) / (float) SLIDER_W));
        s.set(s.min + Math.round(frac * (s.max - s.min)));
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        if (binding != null) {
            // Other mouse buttons can be bound too; a left click only stops waiting
            if (button > 0) binding.bind(button - 100);
            binding = null;
            return;
        }
        if (NumberSetting.typing != null) MeClipseModule.finishTyping();
        TextFieldSetting.typing = null;
        if (!panelOpen) {
            if (button == 0 && in(mouseX, mouseY, reopenX(), 6, 60, 16)) {
                panelOpen = true;
                openedAt = System.currentTimeMillis();
                return;
            }
        } else if (in(mouseX, mouseY, sx, sy, sw, sh)) {
            if (button == 0) clickPanel(mouseX, mouseY);
            return;
        }
        searchFocus = false;
        HudModule[] hud = ClientM.modules.hud();
        for (int i = hud.length - 1; i >= 0; i--) {
            HudModule m = hud[i];
            if (!in(mouseX, mouseY, hudX(m), hudY(m), hudW(m), hudH(m))) continue;
            if (button == 0) {
                dragging = m;
                dragOffX = mouseX - hudX(m);
                dragOffY = mouseY - hudY(m);
            } else if (button == 1) {
                m.setEnabled(!m.enabled);
            } else if (button == 2) {
                m.background = !m.background;
            }
            return;
        }
    }

    private void clickPanel(int mouseX, int mouseY) {
        int searchW = Math.min(120, mw / 2);
        searchFocus = view == View.GRID && in(mouseX, mouseY, mx + mw - searchW, sy + 10, searchW, 15);
        if (searchFocus) return;

        if (mouseX < sx + RAIL_W) {
            Category[] cats = railCategories();
            for (int i = 0; i < cats.length; i++) {
                if (in(mouseX, mouseY, sx + 6, catY(i), RAIL_W - 12, CAT_ROW - 2)) {
                    showMods(cats[i]);
                    return;
                }
            }
            if (MeClipseModule.get() != null) for (int i = 0; i < MeClipseModule.TABS.length; i++) {
                int h = (i == 0 ? CAT_ROW : recorderRow()) - 1;
                if (!in(mouseX, mouseY, sx + 6, recorderY(i), RAIL_W - 12, h)) continue;
                showRecorder(i);
                return;
            }
            if (in(mouseX, mouseY, sx + 6, linkY(0) - 2, RAIL_W - 12, 12)) {
                panelOpen = false; // edit the HUD
            } else if (in(mouseX, mouseY, sx + 6, linkY(1) - 2, RAIL_W - 12, 12)) {
                view = View.PRESETS;
            }
            return;
        }
        if (view == View.GRID) clickGrid(mouseX, mouseY);
        else if (view == View.OPTIONS) clickOptions(mouseX, mouseY);
        else {
            for (int i = 0; i < presets.length; i++) if (in(mouseX, mouseY, mx, presetY(i), mw, 18)) presets[i].apply();
        }
    }

    private void clickGrid(int mouseX, int mouseY) {
        if (!in(mouseX, mouseY, mx, gridY, mw, gridH)) return;
        for (int i = 0; i < shown.size(); i++) {
            int x = mx + (i % cols) * (tileW + GAP);
            int y = gridY + (i / cols) * (TILE_H + GAP) - gridScroll;
            if (!in(mouseX, mouseY, x, y, tileW, TILE_H)) continue;
            Module m = shown.get(i);
            // The switch (bottom left) turns the mod on or off; anywhere else opens its options.
            if (m.toggleable() && in(mouseX, mouseY, x + 3, y + TILE_H - 19, 26, 16)) m.setEnabled(!m.enabled);
            else select(m);
            return;
        }
    }

    private void clickOptions(int mouseX, int mouseY) {
        int right = mx + mw;
        if (in(mouseX, mouseY, mx, sy + 9, 14, 16)) {
            view = View.GRID;
            return;
        }
        if (mouseY < bodyY - 4) {
            if (selected.toggleable() && in(mouseX, mouseY, right - 24, sy + 9, 26, 16))
                selected.setEnabled(!selected.enabled);
            return;
        }
        int i = (mouseY - bodyY + listScroll) / ROW;
        int y = bodyY + i * ROW - listScroll;
        if (mouseY < bodyY || i >= rowCount() || y < bodyY || y + ROW > bodyY + bodyH) return;
        if (selected instanceof KangetsuLyricsModule) {
            clickLyricRow(
                KangetsuLyricsModule.layout()
                    .get(i),
                mouseX);
            return;
        }
        int extra = extraRows();
        if (i < extra) {
            HudModule h = (HudModule) selected;
            h.background = !h.background;
            return;
        }
        Setting s = settings().get(i - extra);
        if (s instanceof BoolSetting) {
            // The whole row is the click target, not only the switch.
            ((BoolSetting) s).value = !((BoolSetting) s).value;
            selected.onSettingsChanged();
        } else if (s instanceof ChoiceSetting) {
            // Left half of the selector goes back, anywhere else on the row goes forward.
            ((ChoiceSetting) s).step(mouseX >= right - 6 - SLIDER_W && mouseX < right - 6 - SLIDER_W / 2 ? -1 : 1);
            selected.onSettingsChanged();
        } else if (s instanceof TextFieldSetting) {
            TextFieldSetting.typing = (TextFieldSetting) s;
        } else if (s instanceof NumberSetting) {
            ((NumberSetting) s).startTyping();
        } else if (s instanceof IntSetting && mouseX >= right - 10 - SLIDER_W) {
            sliding = (IntSetting) s;
            slide(sliding, mouseX);
        } else if (s instanceof ActionSetting) {
            ActionSetting a = (ActionSetting) s;
            if (a instanceof PickSetting || mouseX >= right - 18 - f.width(a.button)) a.action.run();
            hitFixRows = null;
            clampScroll();
        } else if (s instanceof KeySetting) {
            binding = (KeySetting) s;
        }
    }

    @Override
    protected void keyTyped(char c, int key) {
        if (binding != null) {
            // Esc clears the key, as in Controls
            binding.bind(key == Keyboard.KEY_ESCAPE ? Keyboard.KEY_NONE : key);
            binding = null;
            return;
        }
        if (TextFieldSetting.typing != null) {
            TextFieldSetting.key(c, key);
            return;
        }
        if (MeClipseModule.typingKey(c, key)) return;
        if (searchFocus && view == View.GRID) {
            if (key == Keyboard.KEY_ESCAPE || key == Keyboard.KEY_RETURN) {
                searchFocus = false;
                return;
            }
            if (key == Keyboard.KEY_BACK) {
                if (!search.isEmpty()) search = search.substring(0, search.length() - 1);
            } else if (c >= ' ' && c != 127 && search.length() < 24) {
                search += c;
            }
            gridScroll = 0;
            filter();
            return;
        }
        if (key == Keyboard.KEY_ESCAPE && view != View.GRID && panelOpen) {
            view = View.GRID; // Esc goes back to the tiles first
            return;
        }
        super.keyTyped(c, key);
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int button, long timeSinceClick) {
        if (lyricSliding != null) {
            slideLyric(lyricSliding, mouseX);
        } else if (sliding != null) {
            slide(sliding, mouseX);
        } else if (dragging != null && button == 0) {
            int x = Math.max(0, Math.min(mouseX - dragOffX, width - hudW(dragging)));
            int y = Math.max(0, Math.min(mouseY - dragOffY, height - hudH(dragging)));
            // Half a pixel is added so converting back to pixels lands on the same pixel.
            dragging.x = (x + 0.5f) / width;
            dragging.y = (y + 0.5f) / height;
        }
    }

    @Override
    protected void mouseMovedOrUp(int mouseX, int mouseY, int which) {
        if (which != 0) return;
        dragging = null;
        if (lyricSliding != null) {
            lyricSliding = null;
            lyricsChanged();
        }
        if (sliding != null) {
            // Apply once on release, so dragging a slider does not reload chunks on every pixel.
            sliding = null;
            selected.onSettingsChanged();
        }
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0 || !panelOpen) return;
        if (view == View.GRID) gridScroll += wheel > 0 ? -(TILE_H + GAP) / 2 : (TILE_H + GAP) / 2;
        else if (view == View.OPTIONS) listScroll += wheel > 0 ? -ROW : ROW;
        clampScroll();
    }
}
