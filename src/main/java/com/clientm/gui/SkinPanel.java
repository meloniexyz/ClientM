package com.clientm.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import com.clientm.render.Capes;

/**
 * Left of the title screen's buttons: the player standing on the menu's own background, looking at the pointer and
 * turned by
 * dragging, and under it everything that changes their skin and cape (the work itself is in {@link SkinChanger}).
 */
final class SkinPanel {

    /** Skin pixels kept free over the model: a tilted head reaches higher. */
    private static final float HEADROOM = 2F;
    private static final int PAD = 6;
    private static final int ROW_H = 18;
    private static final int GAP = 4;
    private static final int ROWS = 4;
    private static final int GO_W = 22;
    private static final int ARROW_W = 18;
    /** Two lines of text under the card. */
    private static final int STATUS_H = 20;

    private static final int NONE = -1, NAME = 0, FILE = 1, ARMS = 2, CAPE_BACK = 3, CAPE_NEXT = 4, EDITOR = 5,
        APPLY = 6, CANCEL = 7;

    private static final float BACK = 155F;

    private final ClientMainMenu menu;
    /** Set each frame: the room on the left and the card in it. */
    private int x, y, w, h, stageH;
    private float scale;

    /** What is typed in the name box, and whether keys go there. */
    private String name = "";
    private boolean typing;

    // Degrees the model is turned: where it is going and where it is. Positions and speeds are per frame, not per tick,
    // so it moves at the screen's own rate.
    private float turnTarget, turn, turnSpeed;
    private boolean dragging;
    private float dragX;
    /** Where the pointer is from the model's face, -1 to 1 each way, eased. */
    private float lookX, lookY;
    private long lastFrame;
    /** Seconds since the last frame. */
    private float dt;

    /** How lit each control is, 0 to 1, by its number; they fade instead of switching. */
    private final float[] heat = new float[8];
    /** 0 to 1: the card sliding in when the screen opens, and the last row after its buttons changed. */
    private float opened, rowIn = 1F;
    private boolean wasPending;
    /** 1 just after the model put on something else, then back to 0. */
    private float changed;
    private ResourceLocation seenSkin, seenCape;
    private boolean seenSlim;
    private String seenStatus;
    private float statusIn;

    SkinPanel(ClientMainMenu menu) {
        this.menu = menu;
    }

    // ------------------------------------------------------------------ places

    /**
     * @param room   width left of the title screen's buttons
     * @param top    highest the card may start
     * @param bottom lowest the text under it may end
     */
    void layout(int room, int top, int bottom) {
        w = Math.min(128, room - 12);
        x = (room - w) / 2;
        int rest = PAD * 3 + 12 + ROWS * ROW_H + (ROWS - 1) * GAP + 2;
        int space = bottom - STATUS_H - top;
        scale = Math
            .max(1F, Math.min(5F, Math.min((w - PAD * 2) / 20F, (space - rest) / (SkinModel.HEIGHT + HEADROOM))));
        stageH = Math.round((SkinModel.HEIGHT + HEADROOM) * scale) + 12;
        h = rest - 12 + stageH;
        y = top + Math.max(0, (space - h) / 2);
    }

    private int rowY(int row) {
        return y + PAD + stageH + PAD + row * (ROW_H + GAP);
    }

    private int innerW() {
        return w - PAD * 2;
    }

    private int halfW() {
        return (innerW() - GAP) / 2;
    }

    private int rightHalf() {
        return x + w - PAD - halfW();
    }

    /** The control under the pointer. */
    private int at(int mx, int my) {
        int left = x + PAD;
        if (mx < left || mx >= left + innerW()) return NONE;
        for (int row = 0; row < ROWS; row++) {
            if (my < rowY(row) || my >= rowY(row) + ROW_H) continue;
            if (row == 0) return NAME;
            if (row == 2) return mx < left + ARROW_W ? CAPE_BACK : CAPE_NEXT;
            boolean pending = SkinChanger.hasPending();
            if (row == 3 && !pending) return EDITOR;
            if (mx < left + halfW()) return row == 1 ? FILE : APPLY;
            if (mx >= rightHalf()) return row == 1 ? ARMS : CANCEL;
        }
        return NONE;
    }

    // ------------------------------------------------------------------ drawing

    /** @param covered something lies over the panel, so the pointer is not on it */
    void draw(int mx, int my, boolean covered) {
        long now = System.nanoTime();
        dt = lastFrame == 0 ? 0F : Math.min(0.1F, (now - lastFrame) / 1e9F);
        lastFrame = now;
        SkinChanger.update();

        boolean busy = SkinChanger.busy(), pending = SkinChanger.hasPending();
        int hover = covered || busy ? NONE : at(mx, my);
        if (pending != wasPending) {
            wasPending = pending;
            rowIn = 0F;
            heat[APPLY] = heat[CANCEL] = heat[EDITOR] = 0F;
        }
        boolean onGo = hover == NAME && mx >= x + w - PAD - GO_W;
        for (int i = 0; i < heat.length; i++) {
            float to = i == hover ? 1F : 0F;
            if (i == NAME) to = onGo ? 1F : 0F;
            // Apply stands out by itself, and breathes while it works
            if (i == APPLY && pending)
                to = SkinChanger.applying() ? 0.6F + 0.4F * (float) Math.sin(now / 1.6e8) : Math.max(to, 0.75F);
            heat[i] += (to - heat[i]) * ease(dt, 16F);
        }
        opened += (1F - opened) * ease(dt, 9F);
        rowIn += (1F - rowIn) * ease(dt, 14F);

        GL11.glPushMatrix();
        GL11.glTranslatef((opened - 1F) * 18F, 0F, 0F);
        drawStage();

        int left = x + PAD, half = halfW();
        drawName(heat[NAME]);
        button("Skin file", left, rowY(1), half, heat[FILE]);
        button(SkinChanger.slim() ? "Slim arms" : "Wide arms", rightHalf(), rowY(1), half, heat[ARMS]);
        drawCape();
        GL11.glPushMatrix();
        GL11.glTranslatef(0F, (1F - rowIn) * 5F, 0F);
        if (pending) {
            button(SkinChanger.applying() ? "Applying..." : "Apply", left, rowY(3), half, heat[APPLY]);
            button("Cancel", rightHalf(), rowY(3), half, heat[CANCEL]);
        } else button("OptiFine editor", left, rowY(3), innerW(), heat[EDITOR]);
        GL11.glPopMatrix();
        drawStatus();
        GL11.glPopMatrix();
    }

    private void button(String label, int bx, int by, int bw, float lit) {
        menu.button(label, bx, by, bw, ROW_H, lit);
    }

    private void drawStage() {
        int sx = x + PAD, sy = y + PAD, sw = innerW();
        float mid = x + w / 2F, feet = sy + stageH - 6;
        // No frame: light fading out behind the player, and a pool of it with a shadow where they stand
        Glow.draw(mid, sy + stageH * 0.5F, sw * 0.85F, stageH * 0.62F, Theme.ACCENT, 0.26F);
        Glow.draw(mid, feet, 15 * scale, 2.6F * scale, Theme.ACCENT, 0.55F);
        Glow.draw(mid, feet, 8 * scale, 1.4F * scale, 0x000000, 0.75F);

        ResourceLocation skin = SkinChanger.texture(), cape = SkinChanger.capeTexture();
        boolean slim = SkinChanger.slim();
        if (skin != seenSkin || cape != seenCape || slim != seenSlim) {
            if (seenSkin != null) changed = 1F;
            seenSkin = skin;
            seenCape = cape;
            seenSlim = slim;
        }
        changed -= changed * ease(dt, 7F);
        // Something new: a flash of light behind the player, who grows back to full size from the feet up
        if (changed > 0.01F)
            Glow.draw(mid, sy + stageH * 0.5F, sw * 0.8F, stageH * 0.55F, Theme.ACCENT_HI, 0.5F * changed);
        float size = scale * (1F - 0.07F * changed);
        float top = sy + 6 + HEADROOM * scale + SkinModel.HEIGHT * (scale - size);
        move(mid, sy + 6 + (HEADROOM + 4.5F) * scale);
        // Facing away, the same pointer is on the player's other side
        float facing = (float) Math.cos(Math.toRadians(turn));
        SkinModel.draw(
            skin,
            slim,
            cape,
            mid,
            top,
            size,
            turn - lookX * 25F * facing,
            -lookX * 35F * facing,
            lookY * 28F,
            (System.nanoTime() / 1000000L % 3600000L) / 1000F);
    }

    /** Moves the model on by one frame. */
    private void move(float faceX, float faceY) {
        Minecraft mc = Minecraft.getMinecraft();
        // Finer than the whole GUI units the screen is given, which would turn the model in steps
        float px = Mouse.getX() * (float) menu.width / mc.displayWidth;
        float py = menu.height - Mouse.getY() * (float) menu.height / mc.displayHeight;

        if (dragging) {
            float by = (dragX - px) * 2F;
            dragX = px;
            turnTarget += by;
            if (dt > 0F) turnSpeed += (by / dt - turnSpeed) * ease(dt, 20F);
            if (!Mouse.isButtonDown(0)) {
                dragging = false;
                // Let go while moving: it turns on a little and comes to rest
                turnTarget += Math.max(-150F, Math.min(150F, turnSpeed * 0.15F));
            }
        }
        turn += (turnTarget - turn) * ease(dt, dragging ? 22F : 8F);
        if (Math.abs(turn) > 360F) {
            float whole = Math.signum(turn) * 360F;
            turn -= whole;
            turnTarget -= whole;
        }

        float near = ease(dt, 12F);
        lookX += (reach(px - faceX) - lookX) * near;
        lookY += (reach(py - faceY) - lookY) * near;
    }

    /** The part of the way to go in this frame, the same at every frame rate. */
    private static float ease(float dt, float rate) {
        return 1F - (float) Math.exp(-dt * rate);
    }

    private static float reach(float distance) {
        return (float) (Math.atan(distance / 70F) / (Math.PI / 2));
    }

    /** Turns the shortest way to the given side. */
    private void turnTo(float yaw) {
        float by = (yaw - turn) % 360F;
        if (by > 180F) by -= 360F;
        if (by < -180F) by += 360F;
        turnTarget = turn + by;
    }

    private void drawName(float go) {
        int left = x + PAD, ny = rowY(0), nw = innerW();
        // Like the buttons, but dark inside: something to write in
        int edge = typing ? Theme.opaque(Theme.ACCENT) : Theme.alpha(Theme.WOOD, 0x70);
        ClientMainMenu.fill(left + 1, ny, nw - 2, 1, edge);
        ClientMainMenu.fill(left + 1, ny + ROW_H - 1, nw - 2, 1, edge);
        ClientMainMenu.fill(left, ny + 1, 1, ROW_H - 2, edge);
        ClientMainMenu.fill(left + nw - 1, ny + 1, 1, ROW_H - 2, edge);
        ClientMainMenu.fill(left + 1, ny + 1, nw - 2, ROW_H - 2, Theme.alpha(Theme.BG, 0xC0));
        int textY = ny + (ROW_H - 6) / 2;
        if (name.isEmpty() && !typing) {
            menu.font.draw(menu.font.trim("Skin by player name", nw - 10), left + 5, textY, Theme.TEXT_3);
            return;
        }
        // A name too long for the box shows its end
        String shown = name;
        while (menu.font.width(shown) > nw - 8 - GO_W) shown = shown.substring(1);
        menu.font.draw(shown, left + 5, textY, Theme.TEXT);
        if (typing && System.currentTimeMillis() / 500 % 2 == 0)
            ClientMainMenu.fill(left + 6 + menu.font.width(shown), ny + 4, 1, ROW_H - 8, Theme.opaque(Theme.TEXT));
        if (name.isEmpty()) return;
        int goX = left + nw - GO_W;
        ClientMainMenu.fill(goX, ny + 1, GO_W - 1, ROW_H - 2, Theme.alpha(Theme.ACCENT, 0x50 + Math.round(0xAF * go)));
        menu.bold.draw(
            "Go",
            goX + (GO_W - 1 - menu.bold.width("Go")) / 2F,
            textY,
            ClientMainMenu.mix(Theme.TEXT, 0xFFFFFF, go));
    }

    /** One button with an arrow at each end: back and forth through the capes. */
    private void drawCape() {
        int left = x + PAD, cy = rowY(2), cw = innerW();
        float lit = Math.min(1F, heat[CAPE_BACK] + heat[CAPE_NEXT]);
        String cape = SkinChanger.capeName(), label = "Cape: " + cape;
        int room = cw - 2 * ARROW_W - 4;
        if (menu.font.width(label) > room) label = menu.font.trim(cape, room);
        button(label, left, cy, cw, lit);
        int ay = cy + (ROW_H - 7) / 2 - 1;
        GL11.glPushMatrix();
        GL11.glTranslatef(0F, -lit, 0F); // with the button
        arrow(left + 7, ay, true, ClientMainMenu.mix(Theme.TEXT_2, 0xFFFFFF, heat[CAPE_BACK]));
        arrow(left + cw - 11, ay, false, ClientMainMenu.mix(Theme.TEXT_2, 0xFFFFFF, heat[CAPE_NEXT]));
        GL11.glPopMatrix();
    }

    private static void arrow(int ax, int ay, boolean toLeft, int rgb) {
        for (int i = 0; i < 7; i++) {
            int in = 3 - Math.abs(3 - i);
            ClientMainMenu.fill(toLeft ? ax + 3 - in : ax + in, ay + i, 2, 1, Theme.opaque(rgb));
        }
    }

    private void drawStatus() {
        String rest = SkinChanger.status();
        if (rest != null && !rest.equals(seenStatus)) statusIn = 0F;
        seenStatus = rest;
        statusIn += (1F - statusIn) * ease(dt, 8F);
        int colour = ClientMainMenu.mix(Theme.BG, Theme.TEXT_2, statusIn);
        // Up to two lines under the card
        for (int i = 0; i < 2 && rest != null && !rest.isEmpty(); i++) {
            String part = menu.tiny.trim(rest, w + 8);
            int space = part.length() < rest.length() ? part.lastIndexOf(' ') : -1;
            if (space > 0) part = part.substring(0, space);
            menu.tiny.draw(part, x + (w - menu.tiny.width(part)) / 2F, y + h + 6 + i * 9, colour);
            rest = rest.substring(part.length())
                .trim();
        }
    }

    // ------------------------------------------------------------------ input

    /** True when the click was on the panel. */
    boolean click(int mx, int my) {
        if (mx < x || mx >= x + w || my < y || my >= y + h) return false;
        int on = at(mx, my);
        if (on == NAME) {
            if (!name.isEmpty() && mx >= x + w - PAD - GO_W) lookUp();
            else type(true);
            return true;
        }
        if (on == NONE) {
            if (my < y + PAD + stageH) {
                dragging = true;
                turnSpeed = 0F;
                dragX = Mouse.getX() * (float) menu.width / Minecraft.getMinecraft().displayWidth;
            }
            return true;
        }
        if (SkinChanger.busy()) return true;
        menu.click();
        if (on == FILE) {
            turnTo(0F);
            SkinChanger.pick();
        } else if (on == ARMS) SkinChanger.toggleArms();
        else if (on == CAPE_BACK || on == CAPE_NEXT) {
            SkinChanger.stepCape(on == CAPE_NEXT ? 1 : -1);
            turnTo(BACK); // capes hang there
        } else if (on == EDITOR) Capes.openEditor(SkinChanger::sayLater);
        else if (on == APPLY) SkinChanger.apply();
        else SkinChanger.cancel();
        return true;
    }

    /** Whether keys go to the name box. */
    void type(boolean on) {
        if (typing == on) return;
        typing = on;
        Keyboard.enableRepeatEvents(on);
    }

    private void lookUp() {
        if (name.isEmpty() || SkinChanger.busy()) return;
        menu.click();
        type(false);
        turnTo(0F);
        SkinChanger.pickByName(name);
    }

    void key(char typed, int key) {
        if (!typing) return;
        if (key == Keyboard.KEY_ESCAPE) type(false);
        else if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) lookUp();
        else if (key == Keyboard.KEY_BACK) {
            if (!name.isEmpty()) name = name.substring(0, name.length() - 1);
        } else {
            boolean paste = key == Keyboard.KEY_V && GuiScreen.isCtrlKeyDown();
            String more = paste ? GuiScreen.getClipboardString() : String.valueOf(typed);
            name += more.replaceAll("[^A-Za-z0-9_]", "");
            if (name.length() > 16) name = name.substring(0, 16);
        }
    }
}
