package com.clientm.module.impl;

import java.util.List;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.WorldServer;
import net.minecraftforge.client.GuiIngameForge;

import org.lwjgl.opengl.GL11;

import com.clientm.module.HudModule;
import com.clientm.setting.BoolSetting;
import com.clientm.setting.ChoiceSetting;

/**
 * Shows saturation, the hidden part of the hunger bar: a number on the HUD, and a gold outline around the hunger icons,
 * the same from the right
 * as the hunger itself. Holding food blinks what eating it would add, and food tooltips say it in numbers.
 *
 * A server only sends the saturation together with a change of health or hunger, so between those the outline shows the
 * last value it told us. In singleplayer the real value is read.
 */
public class HungerModule extends HudModule {

    private static HungerModule instance;

    private final ChoiceSetting number = add(
        new ChoiceSetting("number", "Number on the HUD", 1, "Off", "Saturation: 5.2", "5.2", "Hunger / saturation"));
    private final BoolSetting bar = add(new BoolSetting("bar", "Saturation on the hunger bar", true));
    private final BoolSetting held = add(new BoolSetting("held", "Preview the food you hold", true));
    private final BoolSetting tooltip = add(new BoolSetting("tooltip", "Food values in tooltips", true));

    private float saturation;
    private String text = "";
    private int textWidth;

    public HungerModule() {
        super("hunger", "Hunger Saturation", false, 0.005f, 0.22f);
        addToggleKey();
        instance = this;
    }

    @Override
    public String description() {
        return "Saturation on the hunger bar, and what food gives";
    }

    @Override
    public void onTick() {
        EntityPlayer player = mc.thePlayer;
        if (player == null) return;
        IntegratedServer server = mc.getIntegratedServer();
        if (server != null) {
            WorldServer world = server.worldServerForDimension(player.dimension);
            Entity same = world == null ? null : world.getEntityByID(player.getEntityId());
            if (same instanceof EntityPlayer) player = (EntityPlayer) same;
        }
        saturation = player.getFoodStats()
            .getSaturationLevel();
        String s = number.value == 0 ? "" : Float.toString(Math.round(saturation * 10f) / 10f);
        if (number.value == 1) s = "Saturation: " + s;
        else if (number.value == 3) s = mc.thePlayer.getFoodStats()
            .getFoodLevel() + " / " + s;
        if (s.equals(text)) return;
        text = s;
        textWidth = mc.fontRenderer.getStringWidth(s);
    }

    @Override
    public int width() {
        return text.isEmpty() ? 0 : textWidth + 6;
    }

    @Override
    public int height() {
        return text.isEmpty() ? 0 : mc.fontRenderer.FONT_HEIGHT + 5;
    }

    @Override
    public void render(FontRenderer font) {
        if (!text.isEmpty()) drawLabel(font, text);
    }

    /** Right after the hunger bar is drawn; the icon texture is still bound. */
    public static void afterFood(ScaledResolution res) {
        HungerModule m = instance;
        if (m == null || !m.enabled || m.mc.thePlayer == null) return;
        m.draw(res.getScaledWidth() / 2 + 91, res.getScaledHeight() - GuiIngameForge.right_height + 10);
    }

    private void draw(int right, int top) {
        EntityPlayer player = mc.thePlayer;
        int food = player.getFoodStats()
            .getFoodLevel();
        int newFood = food;
        float newSaturation = saturation;
        ItemStack stack = player.getHeldItem();
        if (held.value && stack != null
            && stack.getItem() instanceof ItemFood
            && player.canEat(stack.getItem() == Items.golden_apple)) {
            newFood = Math.min(20, food + heal(stack));
            newSaturation = Math.max(saturation, Math.min(newFood, saturation + saturation(stack)));
        }
        if (!bar.value && newFood == food && newSaturation <= saturation) return;

        float blink = 0.5f + 0.35f * (float) Math.sin(System.currentTimeMillis() % 1000L / 1000.0 * Math.PI * 2);
        GL11.glEnable(GL11.GL_BLEND);
        if (newSaturation > saturation) outline(right, top, newSaturation, food, blink);
        if (bar.value) outline(right, top, saturation, food, 1f);
        if (newFood > food) {
            GL11.glColor4f(1f, 1f, 1f, blink);
            for (int i = food / 2; i < 10; i++) icon(right, top, i, newFood);
        }
        GL11.glColor4f(1f, 1f, 1f, 1f);
        GL11.glDisable(GL11.GL_BLEND);
    }

    /**
     * The white outline of the hunger icon (part of every resource pack) in gold, with the food drawn over it again.
     */
    private void outline(int right, int top, float amount, int food, float alpha) {
        Gui gui = mc.ingameGUI;
        for (int i = 0; i < 10 && amount > i * 2; i++) {
            int w = (int) Math.ceil(Math.min(1f, (amount - i * 2) / 2f) * 9);
            GL11.glColor4f(1f, 0.8f, 0.1f, alpha);
            gui.drawTexturedModalRect(right - i * 8 - w, top, 34 - w, 27, w, 9);
            GL11.glColor4f(1f, 1f, 1f, 1f);
            icon(right, top, i, food);
        }
    }

    /** One hunger icon as the game draws it: full, half or nothing. */
    private void icon(int right, int top, int i, int food) {
        int u = mc.thePlayer.isPotionActive(Potion.hunger) ? 88 : 52;
        if (food <= i * 2) return;
        mc.ingameGUI.drawTexturedModalRect(right - i * 8 - 9, top, food == i * 2 + 1 ? u + 9 : u, 27, 9, 9);
    }

    private static int heal(ItemStack stack) {
        return ((ItemFood) stack.getItem()).func_150905_g(stack);
    }

    private static float saturation(ItemStack stack) {
        return heal(stack) * ((ItemFood) stack.getItem()).func_150906_h(stack) * 2f;
    }

    public static void addTooltip(ItemStack stack, List<String> lines) {
        HungerModule m = instance;
        if (m == null || !m.enabled || !m.tooltip.value || !(stack.getItem() instanceof ItemFood)) return;
        float s = Math.round(saturation(stack) * 10f) / 10f;
        lines.add(EnumChatFormatting.GOLD + "+" + heal(stack) + " hunger, +" + s + " saturation");
    }
}
