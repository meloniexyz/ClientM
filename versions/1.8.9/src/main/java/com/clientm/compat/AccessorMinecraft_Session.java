package com.clientm.compat;

import net.minecraft.util.Session;

/**
 * Lets the account switcher replace the signed-in account while the game runs. On 1.8.9 the session field is final,
 * which Mixin 0.7's accessors cannot set, so com.clientm.mixins.MixinMinecraft_Session implements this on Minecraft.
 */
public interface AccessorMinecraft_Session {

    void clientm$setSession(Session session);
}
