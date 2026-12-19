package com.clientm.gui;

import java.util.List;

import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiMultiplayer;
import net.minecraft.client.gui.GuiOptions;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiSelectWorld;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.GuiOpenEvent;

import org.lwjgl.opengl.GL11;

import com.clientm.Tags;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/**
 * The title screen: Minecraft's own layout (the name, then Singleplayer, Multiplayer, Options and Quit in a column,
 * the account at the top right) drawn in the launcher's look and theme (see {@link Theme}): a strip of the accent
 * colour on top, faint plank lines, soft glows, and square raised buttons. It replaces the vanilla title screen (and
 * its animated panorama, which is the most expensive thing vanilla draws in a menu); everything here is flat
 * rectangles and text. Left of the buttons stands the player in their skin, with the skin changer (see
 * {@link SkinChanger}).
 */
public class ClientMainMenu extends GuiScreen {

    private static final int TEXT = Theme.TEXT;
    private static final int TEXT_2 = Theme.TEXT_2;
    private static final int TEXT_3 = Theme.TEXT_3;
    private static final int ACCENT = Theme.opaque(Theme.ACCENT);

    private static final String[] LABELS = { "Singleplayer", "Multiplayer", "Options", "Quit" };
    private static final int STRIP = 3;
    private static final int BTN_W = 170;
    private static final int BTN_H = 22;
    private static final int GAP = 6;
    private static final int ACC_Y = STRIP + 6;
    private static final int ACC_H = 20;
    private static final int ROW_H = 20;
    private static final String COPYRIGHT = "Copyright Mojang AB. Do not distribute!";

    private SmoothFont font, bold, logo, tiny;
    private int top;
    /** True while the account list under the account button is open. */
    private boolean accountsOpen;

    /** Swaps the vanilla title screen for this one whenever the game opens it. */
    public static class Hook {

        @SubscribeEvent
        public void onOpen(GuiOpenEvent event) {
            if (event.gui != null && event.gui.getClass() == GuiMainMenu.class) event.gui = new ClientMainMenu();
        }
    }

    @Override
    public void initGui() {
        int scale = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight).getScaleFactor();
        font = SmoothFont.get(scale, 9, false);
        bold = SmoothFont.get(scale, 9, true);
        logo = SmoothFont.get(scale, 30, true);
        tiny = SmoothFont.get(scale, 7, true);
        int total = 34 + 18 + LABELS.length * (BTN_H + GAP);
        top = (height - total) / 2;
    }

    private int buttonY(int i) {
        return top + 34 + 18 + i * (BTN_H + GAP);
    }

    private int buttonAt(int mouseX, int mouseY) {
        int x = (width - BTN_W) / 2;
        for (int i = 0; i < LABELS.length; i++) {
            int y = buttonY(i);
            if (mouseX >= x && mouseX < x + BTN_W && mouseY >= y && mouseY < y + BTN_H) return i;
        }
        return -1;
    }

    // ------------------------------------------------------------------ pieces of the look

    /**
     * A rectangle. The alpha test is off while it is drawn: with it on, the game throws away anything fainter than
     * 10%, which is every plank line and glow here.
     */
    private static void fill(int x, int y, int w, int h, int argb) {
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        Gui.drawRect(x, y, x + w, y + h, argb);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
    }

    /** A flat card: a see-through fill over the panel colour, a thin frame and a heavier bottom edge. */
    private static void card(int x, int y, int w, int h, int fill, int frame) {
        fill(x, y, w, h, Theme.opaque(Theme.PANEL));
        fill(x, y, w, h, frame);
        fill(x + 1, y + 1, w - 2, h - 2, Theme.opaque(Theme.PANEL));
        fill(x + 1, y + 1, w - 2, h - 2, fill);
        fill(x, y + h - 1, w, 1, Theme.opaque(Theme.WOOD_D));
    }

    /** Faint plank lines, as on the launcher's surfaces. */
    private static void planks(int x, int y, int w, int h) {
        for (int ly = y + 11; ly < y + h; ly += 12) fill(x, ly, w, 1, Theme.alpha(Theme.WOOD, 0x14));
        for (int lx = x + 35; lx < x + w; lx += 36) fill(lx, y, 1, h, Theme.alpha(Theme.WOOD, 0x0D));
    }

    /** A button at rest: a top-to-bottom fill with a dark border and a light top edge, sitting on a shadow. */
    private void woodButton(String label, int x, int y, int w, int h) {
        fill(x, y + h, w, 2, 0x66000000);
        fill(x, y, w, h, Theme.opaque(Theme.BTN_EDGE));
        drawGradientRect(x + 1, y + 1, x + w - 1, y + h - 1, Theme.opaque(Theme.BTN_TOP), Theme.opaque(Theme.BTN_BOT));
        fill(x + 1, y + 1, w - 2, 1, 0x2EFFFFFF);
        fill(x + 1, y + h - 3, w - 2, 2, 0x2E000000);
        font.draw(label, x + (w - font.width(label)) / 2, y + 8, Theme.BTN_TEXT);
    }

    /** The button under the pointer: the accent, lifted a pixel, glowing, with a light top and a dark bottom edge. */
    private void accentButton(String label, int x, int y, int w, int h) {
        Glow.draw(x + w / 2f, y + h / 2f, w / 2f + 34, h / 2f + 22, Theme.ACCENT, 0.38f);
        y--;
        fill(x, y + h, w, 3, 0x80000000);
        fill(x, y, w, h, Theme.opaque(Theme.ACCENT_EDGE));
        fill(x + 1, y + 1, w - 2, h - 2, Theme.opaque(Theme.ACCENT_D));
        fill(x + 1, y + 1, w - 2, 1, Theme.opaque(Theme.ACCENT_HI));
        fill(x + 1, y + h - 3, w - 2, 2, Theme.opaque(Theme.ACCENT_DD));
        bold.drawShadowed(label, x + (w - bold.width(label)) / 2, y + 8, 0xFFFFFF);
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        // The theme's background, fading to its second shade at the bottom (ClientM: black to a very dark red)
        drawGradientRect(0, 0, width, height, Theme.opaque(Theme.BG), Theme.opaque(Theme.BG_LOW));
        // Soft light: from the top right in the preset colour, and rising from the bottom in the accent
        Glow.draw(width, 0, width * 0.6f, height * 0.7f, Theme.PRESET, 0.20f);
        drawGradientRect(0, height * 3 / 5, width, height, 0, Theme.alpha(Theme.ACCENT, 0x18));
        planks(0, STRIP, width, height - STRIP);

        // The accent strip across the top: light, plain, dark
        fill(0, 0, width, 1, Theme.opaque(Theme.ACCENT_HI));
        fill(0, 1, width, 1, ACCENT);
        fill(0, 2, width, 1, Theme.opaque(Theme.ACCENT_D));

        // The name, glowing: "Client" in the text colour, "M" in the accent, the game version underneath
        int half = logo.width("ClientM") / 2;
        Glow.draw(width / 2f, top + 14, half + 80, 52, Theme.ACCENT, 0.30f);
        logo.draw("Client", width / 2 - half, top, TEXT);
        logo.draw("M", width / 2 - half + logo.width("Client"), top, Theme.ACCENT_TEXT);
        String tag = "MINECRAFT " + cpw.mods.fml.common.Loader.MC_VERSION;
        tiny.draw(tag, (width - tiny.width(tag)) / 2, top + 35, Theme.ACCENT_TEXT);

        int x = (width - BTN_W) / 2;
        int hover = accountsOpen ? -1 : buttonAt(mouseX, mouseY);
        for (int i = 0; i < LABELS.length; i++) {
            if (i == hover) accentButton(LABELS[i], x, buttonY(i), BTN_W, BTN_H);
            else woodButton(LABELS[i], x, buttonY(i), BTN_W, BTN_H);
        }

        drawSkin(mouseX, mouseY);
        drawAccounts(mouseX, mouseY);

        // The running version, bottom left: name in grey, number in the accent colour so it stands out.
        font.draw("ClientM ", 6, height - 12, TEXT_2);
        font.draw(Tags.VERSION, 6 + font.width("ClientM "), height - 12, Theme.ACCENT_TEXT);
        font.draw(COPYRIGHT, width - 6 - font.width(COPYRIGHT), height - 12, TEXT_3);
    }

    // ------------------------------------------------------------------ skin changer (left)

    private static final int SKIN_BUTTONS = 3;
    private static final int SKIN_GAP = 4;
    /** Degrees the model is turned (it starts looking towards the buttons); dragging turns it. */
    private float skinYaw = -25F;
    private boolean skinTurning;
    private int skinDragX;

    private int skinW() {
        return Math.min(116, (width - BTN_W) / 2 - 12);
    }

    private int skinX() {
        return ((width - BTN_W) / 2 - skinW()) / 2;
    }

    private float skinScale() {
        // What is left between the account button's row and the version line, without the card's edges, its buttons
        // and the two lines of text under it
        int room = height - 24 - (ACC_Y + ACC_H + 4) - 16 - 20 - SKIN_BUTTONS * (BTN_H + SKIN_GAP);
        return Math.max(1F, Math.min(5F, Math.min((skinW() - 12) / 18F, room / SkinModel.HEIGHT)));
    }

    private int skinModelH() {
        return Math.round(SkinModel.HEIGHT * skinScale());
    }

    private int skinH() {
        return 16 + skinModelH() + SKIN_BUTTONS * (BTN_H + SKIN_GAP);
    }

    private int skinY() {
        int from = ACC_Y + ACC_H + 4, to = height - 24 - 20;
        return from + Math.max(0, (to - from - skinH()) / 2);
    }

    private int skinButtonY(int i) {
        return skinY() + 14 + skinModelH() + i * (BTN_H + SKIN_GAP);
    }

    private int skinButtonAt(int mx, int my) {
        if (mx < skinX() + 6 || mx >= skinX() + skinW() - 6) return -1;
        for (int i = 0; i < SKIN_BUTTONS; i++) if (my >= skinButtonY(i) && my < skinButtonY(i) + BTN_H) return i;
        return -1;
    }

    private void drawSkin(int mx, int my) {
        SkinChanger.update();
        int x = skinX(), y = skinY(), w = skinW();
        fill(x + 2, y + 2, w, skinH(), 0x50000000);
        card(x, y, w, skinH(), Theme.alpha(Theme.WOOD, 0x10), Theme.alpha(Theme.WOOD, 0x70));
        SkinModel.draw(SkinChanger.texture(), SkinChanger.slim(), x + w / 2F, y + 8, skinScale(), skinYaw);

        String arms = SkinChanger.slim() ? "Arms: slim" : "Arms: wide";
        String[] labels = SkinChanger.hasPending() ? new String[] { "Apply", arms, "Cancel" }
            : new String[] { "Change skin", arms, "Cape editor" };
        int hover = accountsOpen || SkinChanger.busy() ? -1 : skinButtonAt(mx, my);
        for (int i = 0; i < SKIN_BUTTONS; i++) {
            if (i == hover) accentButton(labels[i], x + 6, skinButtonY(i), w - 12, BTN_H);
            else woodButton(labels[i], x + 6, skinButtonY(i), w - 12, BTN_H);
        }

        String rest = SkinChanger.status();
        // Up to two lines under the card
        for (int i = 0; i < 2 && rest != null && !rest.isEmpty(); i++) {
            String part = tiny.trim(rest, w + 8);
            int space = part.length() < rest.length() ? part.lastIndexOf(' ') : -1;
            if (space > 0) part = part.substring(0, space);
            tiny.draw(part, x + (w - tiny.width(part)) / 2F, y + skinH() + 5 + i * 9, Theme.ACCENT_TEXT);
            rest = rest.substring(part.length())
                .trim();
        }
    }

    /** True when the click was on the skin changer. */
    private boolean clickSkin(int mx, int my) {
        int i = skinButtonAt(mx, my);
        if (i >= 0) {
            if (SkinChanger.busy()) return true;
            click();
            boolean pending = SkinChanger.hasPending();
            if (i == 1) SkinChanger.toggleArms();
            else if (i == 0 && pending) SkinChanger.apply();
            else if (i == 0) SkinChanger.pick();
            else if (pending) SkinChanger.cancel();
            else com.clientm.render.Capes.openEditor(SkinChanger::sayLater);
            return true;
        }
        if (mx < skinX() || mx >= skinX() + skinW() || my < skinY() || my >= skinY() + skinH()) return false;
        skinTurning = true;
        skinDragX = mx;
        return true;
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int button, long timeSinceClick) {
        if (!skinTurning) return;
        skinYaw = (skinYaw - (mouseX - skinDragX) * 2F) % 360F;
        skinDragX = mouseX;
    }

    @Override
    protected void mouseMovedOrUp(int mouseX, int mouseY, int which) {
        if (which == 0) skinTurning = false;
    }

    // ------------------------------------------------------------------ account switcher (top right)

    /** Test aid: opens or closes the account list. */
    public void setAccountsOpen(boolean open) {
        accountsOpen = open;
    }

    private String currentName() {
        return mc.getSession()
            .getUsername();
    }

    private int accountWidth() {
        return 6 + 14 + 6 + font.width(currentName()) + 8;
    }

    private int listWidth() {
        int w = accountWidth();
        for (Accounts.Account a : Accounts.all()) w = Math.max(w, 6 + 14 + 6 + font.width(a.name) + 8);
        return Math.max(w, 150);
    }

    private boolean onAccountButton(int mx, int my) {
        int w = accountWidth();
        return mx >= width - 6 - w && mx < width - 6 && my >= ACC_Y && my < ACC_Y + ACC_H;
    }

    /** The row of the open list under the pointer, or -1. */
    private int accountRowAt(int mx, int my) {
        if (!accountsOpen) return -1;
        int w = listWidth();
        int x = width - 6 - w;
        int y = ACC_Y + ACC_H + 4;
        int rows = Math.max(
            1,
            Accounts.all()
                .size());
        if (mx < x || mx >= x + w || my < y + 3 || my >= y + 3 + rows * ROW_H) return -1;
        return (my - y - 3) / ROW_H;
    }

    private void drawAccounts(int mx, int my) {
        int w = accountWidth();
        int x = width - 6 - w;
        boolean hover = onAccountButton(mx, my) || accountsOpen;
        int frame = hover ? Theme.alpha(Theme.ACCENT, 0xD0) : Theme.alpha(Theme.WOOD, 0x70);
        card(x, ACC_Y, w, ACC_H, Theme.alpha(Theme.WOOD, 0x1C), frame);
        Accounts.drawFace(null, x + 4, ACC_Y + 3, 14);
        font.draw(currentName(), x + 6 + 14 + 6, ACC_Y + 7, TEXT);

        if (!accountsOpen) return;
        List<Accounts.Account> list = Accounts.all();
        int lw = listWidth();
        int lx = width - 6 - lw;
        int ly = ACC_Y + ACC_H + 4;
        int rows = Math.max(1, list.size());
        fill(lx + 2, ly + 2, lw, rows * ROW_H + 6, 0x70000000);
        card(lx, ly, lw, rows * ROW_H + 6, Theme.alpha(Theme.WOOD, 0x10), Theme.alpha(Theme.WOOD, 0xA0));
        if (list.isEmpty()) {
            font.draw("Add accounts in the ClientM launcher", lx + 8, ly + 3 + 6, TEXT_3);
            return;
        }
        int over = accountRowAt(mx, my);
        for (int i = 0; i < list.size(); i++) {
            Accounts.Account a = list.get(i);
            int ry = ly + 3 + i * ROW_H;
            boolean current = Accounts.isCurrent(a);
            if (i == over && !current) fill(lx + 3, ry, lw - 6, ROW_H, Theme.over(0x22));
            Accounts.drawFace(a, lx + 7, ry + 3, 14);
            font.draw(a.name, lx + 7 + 14 + 6, ry + 7, current ? Theme.ACCENT_TEXT : i == over ? TEXT : TEXT_2);
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        if (button != 0) return;
        if (onAccountButton(mouseX, mouseY)) {
            accountsOpen = !accountsOpen;
            click();
            return;
        }
        if (accountsOpen) {
            int row = accountRowAt(mouseX, mouseY);
            List<Accounts.Account> list = Accounts.all();
            if (row >= 0 && row < list.size()) {
                Accounts.switchTo(list.get(row));
                click();
            }
            accountsOpen = false;
            return;
        }
        if (clickSkin(mouseX, mouseY)) return;
        int i = buttonAt(mouseX, mouseY);
        if (i < 0) return;
        click();
        if (i == 0) mc.displayGuiScreen(new GuiSelectWorld(this));
        else if (i == 1) mc.displayGuiScreen(new GuiMultiplayer(this));
        else if (i == 2) mc.displayGuiScreen(new GuiOptions(this, mc.gameSettings));
        else mc.shutdown();
    }

    private void click() {
        mc.getSoundHandler()
            .playSound(PositionedSoundRecord.func_147674_a(new ResourceLocation("gui.button.press"), 1.0F));
    }

    @Override
    protected void keyTyped(char typed, int key) {
        // Escape does nothing on the title screen, as in vanilla.
    }
}
