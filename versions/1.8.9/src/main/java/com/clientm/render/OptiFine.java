package com.clientm.render;

import java.lang.reflect.Method;

/** What the player's OptiFine (if any) is doing right now, looked up once a tick. */
public final class OptiFine {

    private static final Method SHADERS = find("isShaders"), MULTITEXTURE = find("isMultiTexture");
    private static boolean shaders, multiTexture;

    private OptiFine() {}

    private static Method find(String name) {
        for (String config : new String[] { "Config", "net.optifine.Config" }) try {
            return Class.forName(config)
                .getMethod(name);
        } catch (Throwable ignored) {}
        return null;
    }

    public static void look() {
        shaders = ask(SHADERS);
        multiTexture = ask(MULTITEXTURE);
    }

    private static boolean ask(Method m) {
        try {
            return m != null && (Boolean) m.invoke(null);
        } catch (Throwable t) {
            return true;
        }
    }

    /** Whether a shader pack is on. */
    public static boolean shaders() {
        return shaders;
    }

    /** Whether items are drawn the ordinary way: shader packs add to each vertex, anisotropic filtering swaps textures. */
    public static boolean plainItems() {
        return !shaders && !multiTexture;
    }
}
