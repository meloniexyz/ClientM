package com.kangetsulyrics.gui;

import com.kangetsulyrics.KangetsuLyrics;
import com.kangetsulyrics.LyricsSettings;
import com.kangetsulyrics.setting.ActionSetting;
import com.kangetsulyrics.setting.BoolSetting;
import com.kangetsulyrics.setting.ColorSetting;
import com.kangetsulyrics.setting.ModeSetting;
import com.kangetsulyrics.setting.NumberSetting;
import com.kangetsulyrics.setting.RangeSetting;
import com.kangetsulyrics.setting.Setting;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiScreen;
import com.kangetsulyrics.port.GlStateManager;
import org.lwjgl.input.Mouse;

public class GlassLyricsScreen extends GuiScreen {
   private static final int BG = -536082412;
   private static final int PANEL_HI = -15200218;
   private static final int LINE = 583644912;
   private static final int TEXT = -988421;
   private static final int MUTED = -6319176;
   private static final int FAINT = -9608315;
   private static final int ACCENT = -4883457;
   private static final int ROW = 22;
   private static final int W = 300;
   private static final float SCALE = 0.8F;
   private final GuiScreen parent;
   private float open;
   private float scroll;
   private float scrollT;
   private long lastNanos;
   private NumberSetting dragging;
   private int px;
   private int py;
   private int ph;
   private int listTop;
   private int listH;
   private final Map<Setting<?>, Float> knob = new HashMap<>();
   private float chipX;
   private float chipY;
   private float chipW;
   private float chipH = 14.0F;
   private float chipHover;

   public GlassLyricsScreen(GuiScreen var1) {
      this.parent = var1;
   }

   public boolean doesGuiPauseGame() {
      return false;
   }

   private LyricsSettings s() {
      return KangetsuLyrics.SETTINGS;
   }

   private List<Setting<?>> rows() {
      ArrayList var1 = new ArrayList<>(this.s().settings);
      var1.remove(this.s().guiStyle);
      return var1;
   }

   public void drawScreen(int var1, int var2, float var3) {
      Draw.vGradient(0.0F, 0.0F, this.width, this.height, Draw.alpha(-1341848823, this.open), Draw.alpha(-804649964, this.open));
      int var4 = Math.round(this.width / 0.8F);
      int var5 = Math.round(this.height / 0.8F);
      int var6 = Math.round(var1 / 0.8F);
      int var7 = Math.round(var2 / 0.8F);
      GlStateManager.pushMatrix();
      GlStateManager.scale(0.8F, 0.8F, 1.0F);
      long var8 = System.nanoTime();
      float var10 = this.lastNanos == 0L ? 0.016666668F : Math.min(0.05F, (float)(var8 - this.lastNanos) / 1.0E9F);
      this.lastNanos = var8;
      Anim.tick(var10);
      this.open = Anim.to(this.open, 1.0F, 9.0F);
      this.scroll = Anim.to(this.scroll, this.scrollT, 16.0F);
      if (this.dragging != null) {
         if (Mouse.isButtonDown(0)) {
            this.setSlider(this.dragging, var6, this.px + 14 + 272 - 2);
         } else {
            this.dragging = null;
            this.s().save();
         }
      }

      List var11 = this.rows();
      this.ph = Math.min(var5 - 56, 60 + var11.size() * 22 + 12);
      this.px = (var4 - 300) / 2;
      this.py = (var5 - this.ph) / 2 - 8 + Math.round((1.0F - Anim.easeOutCubic(this.open)) * 14.0F);
      Draw.shadow(this.px, this.py, 300, this.ph, 12, this.open);
      Draw.roundF(this.px, this.py, 300.0F, this.ph, 12.0F, Draw.alpha(-536082412, this.open));
      Draw.roundOutlineF(this.px, this.py, 300.0F, this.ph, 12.0F, 1.0F, Draw.alpha(583644912, this.open));
      Draw.circle(this.px + 18, this.py + 18, 5.0F, Draw.alpha(-4883457, this.open));
      Draw.circle(this.px + 16.6F, this.py + 16.6F, 1.6F, Draw.alpha(-1, this.open * 0.8F));
      Draw.text("観月 Lyrics", this.px + 30, this.py + 11, Draw.alpha(-988421, this.open), 1.5F, true);
      Draw.text("Spotify world lyrics", this.px + 30, this.py + 27, Draw.alpha(-6319176, this.open), false);
      this.toggle(this.px + 300 - 46, this.py + 13, this.knobFor(null, this.s().isEnabled()), this.open);
      Draw.rect(this.px + 12, this.py + 46, 276, 1, Draw.alpha(583644912, this.open));
      this.listTop = this.py + 52;
      this.listH = this.ph - 60;
      float var12 = Math.max(0, var11.size() * 22 - this.listH);
      this.scrollT = Math.max(0.0F, Math.min(var12, this.scrollT));
      Draw.enableScissor(this.px, this.listTop, this.px + 300, this.listTop + this.listH, 0.8F);

      for (int var13 = 0; var13 < var11.size(); var13++) {
         Setting var14 = (Setting)var11.get(var13);
         float var15 = this.listTop + var13 * 22 - this.scroll;
         if (!(var15 < this.listTop - 22) && !(var15 > this.listTop + this.listH)) {
            float var16 = Anim.easeOutCubic(Anim.clamp01(this.open * 1.6F - var13 * 0.02F));
            this.row(var14, this.px + 14 + (1.0F - var16) * 10.0F, var15, 272, var6, var7, this.open * var16);
         }
      }

      Draw.disableScissor();
      if (var12 > 0.0F) {
         float var17 = (float)(this.listH * this.listH) / (var11.size() * 22);
         float var19 = this.listTop + (this.listH - var17) * (this.scroll / var12);
         Draw.roundF(this.px + 300 - 6, var19, 2.0F, var17, 1.0F, Draw.alpha(-9608315, this.open * 0.6F));
      }

      String var18 = "Style: Glass   ⇄   Vanilla";
      this.chipW = Draw.width(var18) + 22.0F;
      this.chipX = (var4 - this.chipW) / 2.0F;
      this.chipY = this.py + this.ph + 6;
      boolean var20 = var6 >= this.chipX && var6 < this.chipX + this.chipW && var7 >= this.chipY && var7 < this.chipY + this.chipH;
      this.chipHover = Anim.to(this.chipHover, var20 ? 1.0F : 0.0F, 14.0F);
      Draw.roundF(this.chipX, this.chipY, this.chipW, this.chipH, 7.0F, Draw.alpha(Draw.mix(-15200218, -4883457, this.chipHover * 0.85F), this.open));
      Draw.roundOutlineF(this.chipX, this.chipY, this.chipW, this.chipH, 7.0F, 1.0F, Draw.alpha(583644912, this.open));
      Draw.textCentered(var18, var4 / 2.0F, this.chipY + 3.0F, Draw.alpha(Draw.mix(-988421, -15595489, this.chipHover), this.open), 1.0F, false);
      Draw.textCentered("K opens this · Esc closes", var4 / 2.0F, this.chipY + this.chipH + 5.0F, Draw.alpha(-9608315, this.open), 1.0F, false);
      GlStateManager.popMatrix();
      Draw.resetColor();
   }

   private float knobFor(Setting<?> var1, boolean var2) {
      Float var3 = this.knob.get(var1);
      float var4 = var3 == null ? (var2 ? 1.0F : 0.0F) : var3;
      var4 = Anim.to(var4, var2 ? 1.0F : 0.0F, 16.0F);
      this.knob.put(var1, var4);
      return var4;
   }

   private void row(Setting<?> var1, float var2, float var3, int var4, int var5, int var6, float var7) {
      boolean var8 = var5 >= var2 && var5 < var2 + var4 && var6 >= var3 && var6 < var3 + 22.0F && var6 >= this.listTop && var6 < this.listTop + this.listH;
      if (var8) {
         Draw.roundF(var2 - 4.0F, var3 + 1.0F, var4 + 8, 20.0F, 6.0F, Draw.alpha(-15200218, var7));
      }

      float var9 = var3 + 7.0F;
      Draw.text(var1.name, var2 + 2.0F, var9, Draw.alpha(-988421, var7), false);
      float var10 = var2 + var4 - 2.0F;
      if (var1 instanceof BoolSetting) {
         BoolSetting var11 = (BoolSetting)var1;
         this.toggle(var10 - 26.0F, var3 + 5.0F, this.knobFor(var1, var11.on()), var7);
      } else if (var1 instanceof ModeSetting) {
         String var16 = ((ModeSetting)var1).current();
         float var12 = Draw.width(var16) + 22.0F;
         Draw.roundF(var10 - var12, var3 + 4.0F, var12, 14.0F, 7.0F, Draw.alpha(-15200218, var7));
         Draw.textRight("‹ " + var16 + " ›", var10 - 6.0F, var9, Draw.alpha(var8 ? -988421 : -6319176, var7), false);
      } else if (var1 instanceof NumberSetting) {
         NumberSetting var17 = (NumberSetting)var1;
         float var20 = 100.0F;
         float var13 = var10 - var20 - valueRoom(var17);
         float var14 = var17.fraction();
         Draw.roundF(var13, var3 + 11.0F - 1.5F, var20, 3.0F, 1.5F, Draw.alpha(822083583, var7));
         if (var17 instanceof RangeSetting) {
            float var24 = ((RangeSetting)var17).hiFraction();
            Draw.roundF(var13 + var20 * var14, var3 + 11.0F - 1.5F, var20 * (var24 - var14), 3.0F, 1.5F, Draw.alpha(-4883457, var7));
            Draw.circle(var13 + var20 * var14, var3 + 11.0F, this.dragging == var17 ? 5.0F : 4.0F, Draw.alpha(-1, var7));
            Draw.circle(var13 + var20 * var24, var3 + 11.0F, this.dragging == var17 ? 5.0F : 4.0F, Draw.alpha(-1, var7));
         } else {
            Draw.roundF(var13, var3 + 11.0F - 1.5F, var20 * var14, 3.0F, 1.5F, Draw.alpha(-4883457, var7));
            Draw.circle(var13 + var20 * var14, var3 + 11.0F, this.dragging == var17 ? 5.0F : 4.0F, Draw.alpha(-1, var7));
         }
         Draw.textRight(var17.display(), var10, var9, Draw.alpha(-6319176, var7), false);
      } else if (var1 instanceof ColorSetting) {
         ColorSetting var18 = (ColorSetting)var1;
         int[] var21 = ColorSetting.PRESETS;

         for (int var23 = 0; var23 < var21.length; var23++) {
            float var25 = var10 - 5.0F - (var21.length - 1 - var23) * 13;
            float var15 = var3 + 11.0F;
            if (var21[var23] == var18.argb()) {
               Draw.ringF(var25, var15, 6.0F, Draw.alpha(-1, var7), 1.2F);
            }

            Draw.circle(var25, var15, 4.2F, Draw.alpha(var21[var23], var7));
         }
      } else if (var1 instanceof ActionSetting) {
         String var19 = ((ActionSetting)var1).label.get();
         boolean var22 = var1.name.equals("Status");
         if (var22) {
            Draw.textRight(Draw.trim(var19, Math.round(var4 - Draw.width(var1.name) - 20.0F)), var10, var9, Draw.alpha(-6319176, var7), false);
         } else {
            float var24 = Draw.width(var19) + 18.0F;
            Draw.roundF(var10 - var24, var3 + 3.0F, var24, 16.0F, 7.0F, Draw.alpha(var8 ? -4883457 : -15200218, var7));
            Draw.textRight(var19, var10 - 9.0F, var9, Draw.alpha(var8 ? -15595489 : -988421, var7), false);
         }
      }
   }

   private void toggle(float var1, float var2, float var3, float var4) {
      Draw.roundF(var1, var2, 26.0F, 12.0F, 6.0F, Draw.alpha(Draw.mix(1090519039, -4883457, var3), var4));
      Draw.circle(var1 + 6.0F + var3 * 14.0F, var2 + 6.0F, 4.4F, Draw.alpha(-1, var4));
   }

   protected void mouseClicked(int var1, int var2, int var3) {
      double var4 = var1 / 0.8F;
      double var6 = var2 / 0.8F;
      boolean var8 = var3 == 1;
      if (var4 >= this.chipX && var4 < this.chipX + this.chipW && var6 >= this.chipY && var6 < this.chipY + this.chipH) {
         this.s().guiStyle.set(0);
         this.s().save();
         this.mc.displayGuiScreen(new LyricsScreen(this.parent));
      } else if (var4 >= this.px + 300 - 50 && var4 < this.px + 300 - 14 && var6 >= this.py + 8 && var6 < this.py + 32) {
         this.s().setEnabled(!this.s().isEnabled());
         this.s().save();
      } else if (!(var6 < this.listTop) && !(var6 >= this.listTop + this.listH) && !(var4 < this.px) && !(var4 >= this.px + 300)) {
         List var9 = this.rows();
         int var10 = (int)Math.floor((var6 - this.listTop + this.scroll) / 22.0);
         if (var10 >= 0 && var10 < var9.size()) {
            Setting var11 = (Setting)var9.get(var10);
            float var12 = this.px + 14;
            float var13 = 272.0F;
            float var14 = var12 + var13 - 2.0F;
            if (var11 instanceof BoolSetting) {
               ((BoolSetting)var11).toggle();
            } else if (var11 instanceof ModeSetting) {
               ((ModeSetting)var11).cycle(var8 ? -1 : 1);
            } else if (var11 instanceof NumberSetting) {
               this.dragging = (NumberSetting)var11;
               if (this.dragging instanceof RangeSetting) {
                  ((RangeSetting)this.dragging).pickHandle((var4 - (var14 - 100.0F - valueRoom(this.dragging))) / 100.0F);
               }

               this.setSlider(this.dragging, var4, var14);
            } else if (var11 instanceof ColorSetting) {
               int[] var15 = ColorSetting.PRESETS;

               for (int var16 = 0; var16 < var15.length; var16++) {
                  float var17 = var14 - 5.0F - (var15.length - 1 - var16) * 13;
                  if (Math.abs(var4 - var17) < 6.5) {
                     ((ColorSetting)var11).set(var15[var16]);
                  }
               }
            } else if (var11 instanceof ActionSetting && !var11.name.equals("Status")) {
               ((ActionSetting)var11).action.run();
            }

            this.s().tickPreset();
            this.s().save();
         }
      } else {
         super.mouseClicked(var1, var2, var3);
      }
   }

   /** Room right of a slider for its value; a range shows two numbers, so it needs more. */
   private static float valueRoom(NumberSetting var0) {
      return var0 instanceof RangeSetting ? Math.max(40.0F, Draw.width(var0.display()) + 8.0F) : 40.0F;
   }

   private void setSlider(NumberSetting var1, double var2, float var4) {
      float var5 = 100.0F;
      float var6 = var4 - var5 - valueRoom(var1);
      var1.setFraction((var2 - var6) / var5);
   }

   protected void mouseMovedOrUp(int var1, int var2, int var3) {
      if (this.dragging != null) {
         this.dragging = null;
         this.s().save();
      }

      super.mouseMovedOrUp(var1, var2, var3);
   }

   public void handleMouseInput() {
      super.handleMouseInput();
      int var1 = Mouse.getEventDWheel();
      if (var1 != 0) {
         this.scrollT = this.scrollT - Math.signum((float)var1) * 22.0F * 2.0F;
      }
   }

   protected void keyTyped(char var1, int var2) {
      if (var2 == 1) {
         this.close();
      } else {
         super.keyTyped(var1, var2);
      }
   }

   private void close() {
      this.s().save();
      this.mc.displayGuiScreen(this.parent);
   }
}
