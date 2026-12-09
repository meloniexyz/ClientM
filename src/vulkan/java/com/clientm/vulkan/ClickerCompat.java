package com.clientm.vulkan;

import org.lwjgl.sdl.SDL;
import org.lwjgl.sdl.SDLSystem;
import org.lwjgl.sdl.SDL_WindowsMessageHook;
import org.lwjgl.system.APIUtil;
import org.lwjgl.system.JNI;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.Platform;
import org.lwjgl.system.SharedLibrary;
import org.lwjglx.input.Mouse;

import me.eigenraven.lwjgl3ify.api.Lwjgl3Aware;

/**
 * Makes the LWJGL 3 (SDL) game window look and behave like the LWJGL 2 window of a vanilla 1.7.10 game to other
 * programs on Windows, such as auto clickers. Two things differ on SDL and are put back here:
 * <ul>
 * <li>The window class. Vanilla's is "LWJGL", SDL's is "SDL_app". Programs find the game by that name.</li>
 * <li>Clicks sent as window messages. SDL takes the mouse buttons from raw input while the mouse is captured (in
 * game) and ignores WM_LBUTTONDOWN and the like, and in menus it reads the button state from the message's flags
 * rather than from which message it is. So a click another program posts to the window is lost or misread. Here
 * every posted button message becomes one button event for the game, as on LWJGL 2: a "down" always clicks, even
 * without an "up" before it.</li>
 * </ul>
 * Windows says where a message came from: real input (the mouse itself, or input another program injects system-wide)
 * is left entirely to SDL, exactly as before. Only messages that were posted to the window are handled here.
 */
@Lwjgl3Aware
public final class ClickerCompat {

    /** Window class style SDL uses for its own class name: CS_BYTEALIGNCLIENT | CS_OWNDC (OpenGL needs CS_OWNDC). */
    private static final int CLASS_STYLE = 0x1000 | 0x0020;

    private static final int WM_LBUTTONDOWN = 0x201, WM_MBUTTONDBLCLK = 0x209;

    /** Offset of MSG.message on 64-bit Windows (after the window handle). */
    private static final int MSG_MESSAGE = 8;

    /** user32's GetCurrentInputMessageSource, or 0 where it is missing (before Windows 8). */
    private static long messageSource;

    // Kept in a field: SDL holds on to this callback for as long as the game runs.
    private static SDL_WindowsMessageHook hook;
    private static boolean installed;

    private ClickerCompat() {}

    /** Whether the window message being handled was posted by a program, not made by Windows from real input. */
    private static boolean posted() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            // INPUT_MESSAGE_SOURCE { deviceType, originId }; device type 0 is IMDT_UNAVAILABLE: no input device.
            long source = stack.nmalloc(4, 8);
            MemoryUtil.memPutLong(source, -1L);
            return JNI.invokePI(source, messageSource) != 0 && MemoryUtil.memGetInt(source) == 0;
        }
    }

    /** Call before the game window is created. Does nothing off Windows or when called again. */
    public static void install() {
        if (installed || Platform.get() != Platform.WINDOWS) return;
        installed = true;

        // SDL registered its window class when video started. No window uses it yet, so it can be swapped. The two
        // functions are looked up by hand: LWJGL 3.4.2's own binding asks SDL for a misspelt name and finds nothing.
        SharedLibrary sdl = SDL.getLibrary();
        long unregister = sdl.getFunctionAddress("SDL_UnregisterApp");
        long register = sdl.getFunctionAddress("SDL_RegisterApp");
        if (unregister != 0L && register != 0L) {
            JNI.invokeV(unregister);
            try (MemoryStack stack = MemoryStack.stackPush()) {
                JNI.invokePPZ(MemoryUtil.memAddress(stack.UTF8("LWJGL")), CLASS_STYLE, 0L, register);
            }
        }

        try {
            messageSource = APIUtil.apiCreateLibrary("user32")
                .getFunctionAddress("GetCurrentInputMessageSource");
        } catch (Throwable t) {
            messageSource = 0L;
        }
        if (messageSource == 0L) return;

        hook = SDL_WindowsMessageHook.create((userdata, msg) -> {
            int message = MemoryUtil.memGetInt(msg + MSG_MESSAGE);
            if (message < WM_LBUTTONDOWN || message > WM_MBUTTONDBLCLK || !posted()) return true;
            int i = message - WM_LBUTTONDOWN; // down, up, double click for left, then right, then middle
            Mouse.addButtonEvent(i / 3, i % 3 != 1);
            return false; // SDL would ignore it in game and misread it in menus
        });
        SDLSystem.SDL_SetWindowsMessageHook(hook, 0L);
    }
}
