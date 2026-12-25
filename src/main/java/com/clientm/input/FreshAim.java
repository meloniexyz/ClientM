package com.clientm.input;

import net.minecraft.client.Minecraft;

import org.lwjgl.opengl.Display;

import com.clientm.module.impl.HitFixModule;

/**
 * Hit Fix v5. The game turns the player with the mouse while drawing a frame, but checks clicks at the start of a tick,
 * before the next frame: movement that has arrived since then only counts for the next click. This applies it first,
 * exactly as EntityRenderer.updateCameraAndRender does. The order of what is sent does not change.
 */
public final class FreshAim {

    private FreshAim() {}

    /** Right before the tick looks up what the crosshair is on. */
    public static void apply() {
        if (!HitFixModule.freshAim()) return;
        Minecraft mc = Minecraft.getMinecraft();
        // The smooth camera spreads movement over frames itself; leave its share alone.
        if (mc.thePlayer == null || mc.currentScreen != null
            || !mc.inGameHasFocus
            || mc.gameSettings.smoothCamera
            || !Display.isActive()) return;
        mc.mouseHelper.mouseXYChange();
        // #if MC189
        // $$ float x = mc.mouseHelper.deltaX, y = mc.mouseHelper.deltaY;
        // #else
        float x = FloatMouse.x(mc.mouseHelper), y = FloatMouse.y(mc.mouseHelper);
        // #endif
        if (x == 0f && y == 0f) return;
        float s = mc.gameSettings.mouseSensitivity * 0.6F + 0.2F;
        float speed = s * s * s * 8.0F;
        mc.thePlayer.setAngles(x * speed, y * speed * (mc.gameSettings.invertMouse ? -1 : 1));
    }
}
