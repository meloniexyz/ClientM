package com.clientm.mixins;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiNewChat;
import net.minecraft.util.IChatComponent;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.module.impl.ChatModule;

/** The Chat module: hiding the chat, its background, text shadow, timestamps and stacked repeated messages. */
@Mixin(GuiNewChat.class)
public abstract class MixinGuiNewChat_Chat {

    @Shadow
    public abstract void printChatMessageWithOptionalDeletion(IChatComponent message, int id);

    @Shadow
    public abstract boolean getChatOpen();

    @Inject(method = "printChatMessageWithOptionalDeletion", at = @At("HEAD"), cancellable = true)
    private void clientm$rewrite(IChatComponent message, int id, CallbackInfo ci) {
        Object[] out = ChatModule.rewrite(message, id);
        if (out == null) return;
        ci.cancel();
        ChatModule.printing(true);
        try {
            printChatMessageWithOptionalDeletion((IChatComponent) out[0], (Integer) out[1]);
        } finally {
            ChatModule.printing(false);
        }
    }

    /** "Show chat on screen" off: nothing is drawn unless the chat screen is open. */
    @Inject(method = "drawChat", at = @At("HEAD"), cancellable = true)
    private void clientm$hide(int updateCounter, CallbackInfo ci) {
        if (!ChatModule.visible()) ci.cancel();
    }

    /** The dark box behind each line (the first drawRect; the others draw the scroll bar). */
    @Redirect(method = "drawChat", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiNewChat;drawRect(IIIII)V", ordinal = 0))
    private void clientm$background(int left, int top, int right, int bottom, int color) {
        if (ChatModule.background() || getChatOpen()) Gui.drawRect(left, top, right, bottom, color);
    }

    @Redirect(
        method = "drawChat",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/FontRenderer;drawStringWithShadow(Ljava/lang/String;FFI)I"))
    private int clientm$shadow(FontRenderer font, String text, float x, float y, int color) {
        return font.drawString(text, x, y, color, ChatModule.shadow());
    }
}
