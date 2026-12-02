package com.kangetsulyrics.lyrics;

import com.kangetsulyrics.KangetsuLyrics;
import com.kangetsulyrics.LyricsSettings;
import com.kangetsulyrics.gui.Anim;
import com.kangetsulyrics.gui.Draw;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;

public final class LyricsHud {
   private static float bars;
   private static float barIn;
   private static float hlX;
   private static float hlW;
   private static float hlA;
   private static float scrollX;
   private static float titleT = 99.0F;
   private static long lastNanos;
   private static String barKey = "";
   private static int barLine = -1;

   private LyricsHud() {
   }

   public static void render(int var0, int var1) {
      long var2 = System.nanoTime();
      float var4 = lastNanos == 0L ? 0.016F : Math.min(0.1F, (float)(var2 - lastNanos) / 1.0E9F);
      lastNanos = var2;
      LyricsSettings var5 = KangetsuLyrics.SETTINGS;
      Minecraft var6 = Minecraft.getMinecraft();
      if (var5 != null && var6.thePlayer != null) {
         boolean var7 = var5.isEnabled() && var5.cinematic.on() && LyricsRenderer.active();
         bars = bars + ((var7 ? 1.0F : 0.0F) - bars) * (1.0F - (float)Math.exp(-var4 * 3.5F));
         if (bars < 0.003F) {
            bars = 0.0F;
         }

         if (bars > 0.0F) {
            float var8 = Anim.easeInOutCubic(bars);
            int var9 = Math.round(Math.min(var1 * 0.075F, 26.0F) * var8);
            int var10 = Draw.alpha(-16777216, 0.92F);
            Draw.fill(0.0F, 0.0F, var0, var9, var10);
            Draw.fill(0.0F, var1 - var9, var0, var1, var10);
            Draw.vGradient(0.0F, var9, var0, 14.0F, Draw.alpha(-16777216, 0.35F * var8), 0);
            Draw.vGradient(0.0F, var1 - var9 - 14, var0, 14.0F, 0, Draw.alpha(-16777216, 0.35F * var8));
            int var11 = Math.round(var0 * 0.12F);
            Draw.hGradient(0.0F, var9, var11, var1 - 2 * var9, Draw.alpha(-16777216, 0.28F * var8), 0);
            Draw.hGradient(var0 - var11, var9, var11, var1 - 2 * var9, 0, Draw.alpha(-16777216, 0.28F * var8));
            NowPlaying var12 = LyricsService.INSTANCE.now();
            if (var12 != null && var9 >= 12) {
               int var13 = var5.color.argb();
               String var14 = "♪ " + var12.title() + "  ·  " + var12.artist();
               var14 = Draw.trim(var14, var0 - 120);
               long var15 = Math.min(var12.durationMs(), LyricsRenderer.clockMs());
               String var17 = var12.durationMs() > 0L ? " " + mmss(var15) + " / " + mmss(var12.durationMs()) : "";
               float var18 = Draw.width(var14) + Draw.width(var17);
               float var19 = (var9 - 8) / 2.0F;
               Draw.text(var14, (var0 - var18) / 2.0F, var19, Draw.alpha(-1, 0.85F * var8), false);
               Draw.text(var17, (var0 - var18) / 2.0F + Draw.width(var14), var19, Draw.alpha(-1, 0.45F * var8), false);
               if (var12.durationMs() > 0L) {
                  float var20 = Anim.clamp01((float)var15 / (float)var12.durationMs());
                  Draw.fill(0.0F, var9 - 1, var0, var9, Draw.alpha(-1, 0.08F * var8));
                  Draw.hGradient(0.0F, var9 - 1, Math.round(var0 * var20), 1.0F, Draw.alpha(var5.color2.argb(), var8), Draw.alpha(var13, var8));
               }
            }
         }

         karaokeBar(var6, var5, var4, var0, bars > 0.0F ? Math.round(Math.min(var1 * 0.075F, 26.0F) * Anim.easeInOutCubic(bars)) : 0);
         float var21 = LyricsRenderer.flash();
         if (var21 > 0.01F && var5.isEnabled()) {
            Draw.fill(0.0F, 0.0F, var0, var1, Draw.alpha(-1, Math.min(0.12F, var21 * 0.07F)));
         }

         if (var5.debug.on()) {
            debugPanel(var0, var1);
         }

         Draw.resetColor();
      }
   }

   private static void debugPanel(int var0, int var1) {
      List var2 = LyricsDebug.rows();
      int var3 = Math.min(var0 - 12, 320);
      byte var4 = 92;
      int var5 = var3 - var4 - 18;
      ArrayList var6 = new ArrayList();

      for (LyricsDebug.Row var8 : (java.lang.Iterable<LyricsDebug.Row>) var2) {
         List var9 = Draw.wrap(var8.value(), var5);

         for (int var10 = 0; var10 < var9.size(); var10++) {
            var6.add(new Object[]{var10 == 0 ? var8 : null, var9.get(var10), var8.level()});
         }
      }

      byte var18 = 10;
      int var19 = 18 + var6.size() * var18 + 14;
      float var20 = 6.0F;
      float var21 = Math.min(34, Math.max(4, var1 - var19 - 4));
      Draw.roundF(var20, var21, var3, var19, 6.0F, -536147948);
      Draw.text("観月 Lyrics debug", var20 + 8.0F, var21 + 6.0F, -3561729, false);
      float var11 = var21 + 19.0F;

      for (Object[] var13 : (java.lang.Iterable<Object[]>) var6) {
         int var14 = (Integer)var13[2];
         int var15 = var14 == 0 ? -10755190 : (var14 == 1 ? -12470 : (var14 == 2 ? -42396 : -7699049));
         boolean var16 = false;
         if (var13[0] instanceof LyricsDebug.Row) {
            LyricsDebug.Row var17 = (LyricsDebug.Row)var13[0];
            Draw.circle(var20 + 11.0F, var11 + 3.5F, 2.5F, var15);
            Draw.text(var17.label(), var20 + 18.0F, var11, -4672570, false);
            var16 = var17.label().equals("Likely cause");
         }

         Draw.text((String)var13[1], var20 + 18.0F + var4 - 8.0F, var11, var16 ? var15 : -921608, false);
         var11 += var18;
      }

      Draw.text("Copy all of it: K -> Copy debug info", var20 + 8.0F, var11 + 3.0F, -9475459, false);
   }

   private static void karaokeBar(Minecraft var0, LyricsSettings var1, float var2, int var3, int var4) {
      NowPlaying var5 = LyricsService.INSTANCE.now();
      Lyrics var6 = LyricsService.INSTANCE.lyrics();
      if (var5 != null && !var5.key().equals(barKey)) {
         barKey = var5.key();
         titleT = 0.0F;
         barLine = -1;
      }

      titleT += var2;
      boolean var7 = var1.isEnabled() && var1.topBar.on() && var5 != null && (var6 != null || titleT < 2.6F);
      barIn = barIn + ((var7 ? 1.0F : 0.0F) - barIn) * (1.0F - (float)Math.exp(-var2 * 7.0F));
      if (!(barIn < 0.004F) && var5 != null) {
         float var8 = Anim.easeOutCubic(barIn);
         int var9 = LyricsRenderer.accent();
         int var10 = Math.min(var3 - 70, 300);
         byte var11 = 16;
         float var12 = (var3 - var10) / 2.0F;
         float var13 = var4 + 5 - (1.0F - var8) * 8.0F;
         Draw.roundF(var12, var13, var10, var11, 8.0F, Draw.alpha(-535688164, var8));
         Draw.roundOutlineF(var12, var13, var10, var11, 8.0F, 1.0F, Draw.alpha(var9, 0.35F * var8));
         long var14 = LyricsRenderer.clockMs();
         Draw.textRight(mmss(var14), var12 - 6.0F, var13 + 4.0F, Draw.alpha(-1, 0.8F * var8), true);
         float var16 = (float)(System.nanoTime() / 1.0E9 * (var5.playing() ? 3 : 0));
         Draw.circle(var12 + 9.0F, var13 + var11 / 2.0F, 4.5F, Draw.alpha(var9, var8));
         Draw.circle(var12 + 9.0F + (float)Math.cos(var16) * 2.2F, var13 + var11 / 2.0F + (float)Math.sin(var16) * 2.2F, 1.1F, Draw.alpha(-1, 0.9F * var8));
         float var17 = LyricsRenderer.beatNow();
         double var18 = System.nanoTime() / 1.0E9;

         for (int var20 = 0; var20 < 4; var20++) {
            float var21 = var5.playing()
               ? 0.25F + 0.45F * var17 * (var20 % 2 == 0 ? 1.0F : 0.7F) + 0.3F * (0.5F + 0.5F * (float)Math.sin(var18 * (5.0 + var20 * 1.7) + var20))
               : 0.2F;
            float var22 = 2.0F + 8.0F * Anim.clamp01(var21);
            Draw.roundF(var12 + var10 - 22.0F + var20 * 4, var13 + var11 / 2.0F - var22 / 2.0F, 2.0F, var22, 1.0F, Draw.alpha(Draw.mix(var9, -1, 0.3F), var8));
         }

         int var44 = Math.round(var12 + 18.0F);
         int var45 = Math.round(var12 + var10 - 26.0F);
         float var46 = var13 + 4.0F;
         Draw.enableScissor(var44, var13, var45, var13 + var11, 1.0F);
         int var23 = var6 == null ? -1 : var6.indexAt(var14);
         if (!(titleT < 2.6F) && var23 >= 0) {
            Lyrics.Line var47 = var6.lines.get(var23);
            List var48 = var47.words();
            int var26 = var48.size();
            float[] var27 = new float[var26];
            float[] var28 = new float[var26];
            float var29 = Draw.width(" ");
            float var30 = 0.0F;

            for (int var31 = 0; var31 < var26; var31++) {
               var27[var31] = var30;
               var28[var31] = Draw.width(((Lyrics.Word)var48.get(var31)).text());
               var30 += var28[var31] + var29;
            }

            int var32 = -1;

            for (int var33 = 0; var33 < var26; var33++) {
               if (((Lyrics.Word)var48.get(var33)).start() <= var14) {
                  var32 = var33;
               }
            }

            float var49 = 0.0F;
            if (var32 >= 0 && var32 + 1 < var26) {
               long var34 = ((Lyrics.Word)var48.get(var32)).start();
               long var36 = ((Lyrics.Word)var48.get(var32 + 1)).start();
               float var38 = Anim.clamp01((float)(var14 - var34) / (float)Math.max(1L, var36 - var34));
               var49 = Anim.easeInOutCubic(Anim.clamp01((var38 - 0.72F) / 0.28F));
            }

            float var50 = var32 < 0 ? 0.0F : (var32 + 1 < var26 ? var27[var32] + (var27[var32 + 1] - var27[var32]) * var49 : var27[var32]);
            float var35 = var32 < 0
               ? (var26 > 0 ? var28[0] : 0.0F)
               : (var32 + 1 < var26 ? var28[var32] + (var28[var32 + 1] - var28[var32]) * var49 : var28[var32]);
            boolean var51 = var23 != barLine;
            barLine = var23;
            float var37 = var51 ? 1.0F : 1.0F - (float)Math.exp(-var2 * 22.0F);
            hlX = hlX + (var50 - hlX) * var37;
            hlW = hlW + (var35 - hlW) * var37;
            hlA = hlA + ((var32 >= 0 ? 1.0F : 0.0F) - hlA) * (1.0F - (float)Math.exp(-var2 * 10.0F));
            float var52 = var45 - var44 - 4;
            float var39 = Math.max(0.0F, Math.min(var30 - var52 * 0.6F, hlX + hlW / 2.0F - var52 * 0.4F));
            scrollX = var51 ? var39 : scrollX + (var39 - scrollX) * (1.0F - (float)Math.exp(-var2 * 8.0F));
            float var40 = var44 + 2 - scrollX;
            if (hlA > 0.01F) {
               Draw.roundF(var40 + hlX - 3.0F, var13 + 2.5F, hlW + 6.0F, var11 - 5, 5.0F, Draw.alpha(var9, 0.92F * var8 * hlA));
            }

            int var41 = var49 >= 0.5F && var32 + 1 < var26 ? var32 + 1 : var32;

            for (int var42 = 0; var42 < var26; var42++) {
               int var43 = var42 == var41 ? -15594978 : (var42 < var41 ? -218103809 : 1946157055);
               Draw.text(((Lyrics.Word)var48.get(var42)).text(), var40 + var27[var42], var46, Draw.alpha(var43, var8), false);
            }

            if (var23 + 1 < var6.lines.size()) {
               Draw.text("·  " + var6.lines.get(var23 + 1).text(), var40 + var30 + 2.0F, var46, Draw.alpha(1308622847, var8), false);
            }
         } else {
            String var24 = "✔ ♪ " + var5.title() + "  ·  " + var5.artist();
            float var25 = Anim.easeOutCubic(Math.min(titleT, 2.6F) / 0.4F);
            Draw.text(var24, var44 + 2 + (1.0F - var25) * 10.0F, var46, Draw.alpha(-1, 0.9F * var8 * var25), false);
            Draw.text("✔", var44 + 2 + (1.0F - var25) * 10.0F, var46, Draw.alpha(-14756000, var8 * var25), false);
         }

         Draw.disableScissor();
      }
   }

   private static String mmss(long var0) {
      long var2 = var0 / 1000L;
      return var2 / 60L + ":" + (var2 % 60L < 10L ? "0" : "") + var2 % 60L;
   }
}
