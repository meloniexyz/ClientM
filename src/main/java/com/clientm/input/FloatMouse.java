package com.clientm.input;

import java.lang.reflect.Method;

import net.minecraft.util.MouseHelper;

/**
 * Mouse movement on 1.7.10. lwjgl3ify measures parts of a pixel and has the camera use those instead of
 * MouseHelper.deltaX and deltaY; using the whole numbers here would lose the rest.
 */
final class FloatMouse {

    private static Method x, y;

    static {
        try {
            Class<?> helper = Class.forName("me.eigenraven.lwjgl3ify.api.FloatMouseHelper");
            x = helper.getMethod("lwjgl3ify$getFloatDX");
            y = helper.getMethod("lwjgl3ify$getFloatDY");
        } catch (ReflectiveOperationException e) {
            x = y = null; // no lwjgl3ify, or another version: whole pixels
        }
    }

    private FloatMouse() {}

    static float x(MouseHelper mouse) {
        return read(x, mouse, mouse.deltaX);
    }

    static float y(MouseHelper mouse) {
        return read(y, mouse, mouse.deltaY);
    }

    private static float read(Method method, MouseHelper mouse, int whole) {
        if (method == null || !method.getDeclaringClass()
            .isInstance(mouse)) return whole;
        try {
            return (Float) method.invoke(mouse);
        } catch (ReflectiveOperationException e) {
            return whole;
        }
    }
}
