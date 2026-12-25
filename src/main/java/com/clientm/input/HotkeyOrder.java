package com.clientm.input;

import java.util.ArrayList;
import java.util.List;

/**
 * Decides what one game tick does with the hotbar keys and clicks that arrived since the last one.
 *
 * Vanilla only counts presses: each tick it first goes through hotbar keys 1 to 9, then clicks. With several presses in
 * one tick (50 ms) the highest slot wins instead of the last one, "3, click, 1" clicks with slot 1, and a click right
 * after switching away from an item still in use (blocking, eating) is thrown away.
 *
 * Here the presses are taken in the order they were made. A tick still does at most what a vanilla tick can: one slot
 * change, then clicks. What does not fit (a slot key after a click) waits for the next tick, so a server sees the same
 * packets as from somebody who pressed a moment later.
 *
 * Hit Fix v5: while an item is in use (a sword blocking), the game throws clicks away, including those made after the
 * use key was let go but before the next tick. Those wait for the next tick too, when the block has ended. Clicks
 * made while still blocking do nothing, as in vanilla.
 */
public final class HotkeyOrder {

    public static final int SLOTS = 9;
    /** Kinds of press; 0 to 8 are the hotbar slots. */
    public static final int ATTACK = 9;
    public static final int USE = 10;
    /** Letting go of the use key; the game does not count this, it only marks a place in the order. */
    public static final int USE_RELEASED = 11;
    private static final int KINDS = 11;

    private static final class Press {

        final int kind;
        final long time;

        Press(int kind, long time) {
            this.kind = kind;
            this.time = time;
        }
    }

    /** Presses since the last tick, in order. */
    private final List<Press> fresh = new ArrayList<>();
    /** Presses the last tick left for this one, in order. */
    private final List<Press> waiting = new ArrayList<>();
    private int slot = -1;
    private int attacks;
    private int uses;

    /** A press; time in nanoseconds, on the same clock for mouse and keyboard. */
    public void pressed(int kind, long time) {
        // The game reads all mouse events before the keyboard's, so the times put them back in order. For equal times a
        // slot key goes before a click, as in vanilla.
        int at = fresh.size();
        while (at > 0 && before(kind, time, fresh.get(at - 1))) at--;
        fresh.add(at, new Press(kind, time));
    }

    private static boolean before(int kind, long time, Press other) {
        long difference = time - other.time;
        return difference < 0 || difference == 0 && kind < SLOTS && other.kind >= SLOTS;
    }

    /** Forgets everything: a screen opened, or the window lost focus. */
    public void clear() {
        fresh.clear();
        waiting.clear();
        slot = -1;
        attacks = uses = 0;
    }

    /**
     * Plans a tick.
     *
     * @param counts      how often the game counted each kind of press; it has the last word on what was pressed
     * @param currentSlot the selected slot
     * @param usingItem   whether the player is using an item, during which the game throws clicks away
     * @param stopsUsing  whether this tick ends that because the use key is up, and hits made since then should count
     */
    public void plan(int[] counts, int currentSlot, boolean usingItem, boolean stopsUsing) {
        slot = -1;
        attacks = uses = 0;

        int[] surplus = new int[KINDS + 1];
        for (Press p : fresh) if (p.kind < KINDS) surplus[p.kind]++;
        for (int kind = 0; kind < KINDS; kind++) surplus[kind] -= counts[kind];
        List<Press> queue = new ArrayList<>(waiting);
        for (Press p : fresh) if (surplus[p.kind]-- <= 0) queue.add(p);
        fresh.clear();
        waiting.clear();

        int selected = currentSlot;
        boolean clicked = false;
        boolean released = false;
        for (int i = 0; i < queue.size(); i++) {
            int kind = queue.get(i).kind;
            if (kind == USE_RELEASED) {
                released = usingItem && stopsUsing;
                continue;
            }
            boolean isSlot = kind < SLOTS;
            // Using an item ends at the end of the tick that switched away from it; clicks count from the next one.
            boolean mustWait = isSlot ? clicked && kind != selected
                : usingItem && selected != currentSlot || released && kind == ATTACK;
            if (mustWait) {
                waiting.addAll(queue.subList(i, queue.size()));
                return;
            }
            if (isSlot) {
                slot = selected = kind;
            } else {
                if (kind == ATTACK) attacks++;
                else uses++;
                if (!usingItem) clicked = true;
            }
        }
    }

    /** Whether the game should see this press now; each planned press is handed out once. */
    public boolean take(int kind) {
        if (kind == ATTACK) return attacks > 0 && attacks-- > 0;
        if (kind == USE) return uses > 0 && uses-- > 0;
        if (kind != slot) return false;
        slot = -1;
        return true;
    }
}
