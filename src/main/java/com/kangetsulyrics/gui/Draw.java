package com.kangetsulyrics.gui;

import com.kangetsulyrics.Fx;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import com.kangetsulyrics.port.GlStateManager;
import com.kangetsulyrics.port.Tessellator;
import com.kangetsulyrics.port.WorldRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import com.kangetsulyrics.port.DefaultVertexFormats;
import org.lwjgl.opengl.GL11;

public final class Draw {
   private static final Map<Long, DynamicTexture> SHAPES = new HashMap<>();
   public static final String[] LYRIC_FONTS = new String[]{"Smooth", "Elegant", "Impact", "Pixel"};

   private Draw() {
   }

   private static float clamp(float var0, float var1, float var2) {
      return var0 < var1 ? var1 : (var0 > var2 ? var2 : var0);
   }

   public static int alpha(int var0, float var1) {
      int var2 = Math.round((var0 >>> 24 & 0xFF) * clamp(var1, 0.0F, 1.0F));
      return var2 << 24 | var0 & 16777215;
   }

   public static int withAlpha(int var0, int var1) {
      return Math.max(0, Math.min(255, var1)) << 24 | var0 & 16777215;
   }

   public static int mix(int var0, int var1, float var2) {
      var2 = clamp(var2, 0.0F, 1.0F);
      int var3 = var0 >>> 24 & 0xFF;
      int var4 = var0 >> 16 & 0xFF;
      int var5 = var0 >> 8 & 0xFF;
      int var6 = var0 & 0xFF;
      int var7 = var1 >>> 24 & 0xFF;
      int var8 = var1 >> 16 & 0xFF;
      int var9 = var1 >> 8 & 0xFF;
      int var10 = var1 & 0xFF;
      return Math.round(var3 + (var7 - var3) * var2) << 24
         | Math.round(var4 + (var8 - var4) * var2) << 16
         | Math.round(var5 + (var9 - var5) * var2) << 8
         | Math.round(var6 + (var10 - var6) * var2);
   }

   public static int hsvToRgb(float var0, float var1, float var2) {
      return Color.HSBtoRGB(var0, var1, var2) & 16777215;
   }

   public static int hsv(float var0, float var1, float var2) {
      return 0xFF000000 | hsvToRgb((var0 % 1.0F + 1.0F) % 1.0F, clamp(var1, 0.0F, 1.0F), clamp(var2, 0.0F, 1.0F));
   }

   public static int brighten(int var0, float var1) {
      return mix(var0, var0 & 0xFF000000 | 16777215, var1);
   }

   public static boolean visible(int var0) {
      return var0 >>> 24 > 3;
   }

   private static void color(WorldRenderer var0, double var1, double var3, int var5) {
      var0.pos(var1, var3, 0.0).color(var5 >> 16 & 0xFF, var5 >> 8 & 0xFF, var5 & 0xFF, var5 >>> 24 & 0xFF).endVertex();
   }

   public static void fill(float var0, float var1, float var2, float var3, int var4) {
      if (!(var2 <= var0) && !(var3 <= var1) && visible(var4)) {
         gradient(var0, var1, var2, var3, var4, var4, var4, var4);
      }
   }

   private static void gradient(float var0, float var1, float var2, float var3, int var4, int var5, int var6, int var7) {
      Tessellator var8 = Tessellator.getInstance();
      WorldRenderer var9 = var8.getWorldRenderer();
      GlStateManager.disableTexture2D();
      GlStateManager.enableBlend();
      GlStateManager.disableAlpha();
      GlStateManager.blendFunc(770, 771, 1, 0);
      GlStateManager.shadeModel(7425);
      var9.begin(7, DefaultVertexFormats.POSITION_COLOR);
      color(var9, var0, var1, var4);
      color(var9, var0, var3, var7);
      color(var9, var2, var3, var6);
      color(var9, var2, var1, var5);
      var8.draw();
      GlStateManager.shadeModel(7424);
      GlStateManager.enableAlpha();
      GlStateManager.enableTexture2D();
   }

   private static void texQuad(int var0, float var1, float var2, float var3, float var4, float var5, float var6, float var7, float var8, int var9) {
      Tessellator var10 = Tessellator.getInstance();
      WorldRenderer var11 = var10.getWorldRenderer();
      GlStateManager.enableTexture2D();
      GlStateManager.enableBlend();
      GlStateManager.disableAlpha();
      GlStateManager.blendFunc(770, 771, 1, 0);
      GlStateManager.bindTexture(var0);
      int var12 = var9 >> 16 & 0xFF;
      int var13 = var9 >> 8 & 0xFF;
      int var14 = var9 & 0xFF;
      int var15 = var9 >>> 24 & 0xFF;
      var11.begin(7, DefaultVertexFormats.POSITION_TEX_COLOR);
      var11.pos(var1, var2, 0.0).tex(var5, var6).color(var12, var13, var14, var15).endVertex();
      var11.pos(var1, var4, 0.0).tex(var5, var8).color(var12, var13, var14, var15).endVertex();
      var11.pos(var3, var4, 0.0).tex(var7, var8).color(var12, var13, var14, var15).endVertex();
      var11.pos(var3, var2, 0.0).tex(var7, var6).color(var12, var13, var14, var15).endVertex();
      var10.draw();
      GlStateManager.enableAlpha();
   }

   public static void rect(int var0, int var1, int var2, int var3, int var4) {
      if (var2 > 0 && var3 > 0 && visible(var4)) {
         fill(var0, var1, var0 + var2, var1 + var3, var4);
      }
   }

   public static void rect(float var0, float var1, float var2, float var3, int var4) {
      rect(Math.round(var0), Math.round(var1), Math.round(var0 + var2) - Math.round(var0), Math.round(var1 + var3) - Math.round(var1), var4);
   }

   public static float guiScale() {
      return new ScaledResolution(Minecraft.getMinecraft(), Minecraft.getMinecraft().displayWidth, Minecraft.getMinecraft().displayHeight).getScaleFactor();
   }

   private static int shape(int var0, int var1) {
      long var2 = (long)var0 << 20 | var1;
      DynamicTexture var4 = SHAPES.get(var2);
      if (var4 != null) {
         return var4.getGlTextureId();
      } else {
         BufferedImage var5 = new BufferedImage(var0, var0, 2);
         float var6 = var0 / 2.0F;
         float var7 = var0 / 2.0F;

         for (int var8 = 0; var8 < var0; var8++) {
            for (int var9 = 0; var9 < var0; var9++) {
               int var10 = 0;

               for (int var11 = 0; var11 < 4; var11++) {
                  for (int var12 = 0; var12 < 4; var12++) {
                     float var13 = var9 + (var12 + 0.5F) / 4.0F - var7;
                     float var14 = var8 + (var11 + 0.5F) / 4.0F - var7;
                     float var15 = (float)Math.sqrt(var13 * var13 + var14 * var14);
                     if (var15 <= var6 && (var1 == 0 || var15 >= var6 - var1)) {
                        var10++;
                     }
                  }
               }

               int var19 = Math.round(var10 / 16.0F * 255.0F);
               var5.setRGB(var9, var8, var19 << 24 | 16777215);
            }
         }

         if (SHAPES.size() > 600) {
            for (DynamicTexture var18 : SHAPES.values()) {
               var18.deleteGlTexture();
            }

            SHAPES.clear();
         }

         var4 = new DynamicTexture(var5);
         SHAPES.put(var2, var4);
         return var4.getGlTextureId();
      }
   }

   private static void blitPx(int var0, int var1, int var2, int var3, int var4, int var5, int var6, int var7, int var8) {
      texQuad(
         var0, var1, var2, var1 + var5, var2 + var6, (float)var3 / var7, (float)var4 / var7, (float)(var3 + var5) / var7, (float)(var4 + var6) / var7, var8
      );
   }

   private static void pixelsBegin(float var0) {
      GlStateManager.pushMatrix();
      GlStateManager.scale(1.0F / var0, 1.0F / var0, 1.0F);
   }

   private static void pixelsEnd() {
      GlStateManager.popMatrix();
   }

   public static void round(int var0, int var1, int var2, int var3, int var4, int var5) {
      roundF(var0, var1, var2, var3, var4, var5);
   }

   public static void round(float var0, float var1, float var2, float var3, int var4, int var5) {
      roundF(var0, var1, var2, var3, var4, var5);
   }

   public static void roundF(float var0, float var1, float var2, float var3, float var4, int var5) {
      if (!(var2 <= 0.0F) && !(var3 <= 0.0F) && visible(var5)) {
         float var6 = guiScale();
         int var7 = Math.round(var0 * var6);
         int var8 = Math.round(var1 * var6);
         int var9 = Math.round((var0 + var2) * var6);
         int var10 = Math.round((var1 + var3) * var6);
         int var11 = var9 - var7;
         int var12 = var10 - var8;
         int var13 = Math.min(Math.round(var4 * var6), Math.min(var11, var12) / 2);
         pixelsBegin(var6);
         if (var13 <= 0) {
            fill(var7, var8, var9, var10, var5);
         } else {
            int var14 = var13 * 2;
            int var15 = shape(var14, 0);
            blitPx(var15, var7, var8, 0, 0, var13, var13, var14, var5);
            blitPx(var15, var9 - var13, var8, var13, 0, var13, var13, var14, var5);
            blitPx(var15, var7, var10 - var13, 0, var13, var13, var13, var14, var5);
            blitPx(var15, var9 - var13, var10 - var13, var13, var13, var13, var13, var14, var5);
            if (var11 > var14) {
               fill(var7 + var13, var8, var9 - var13, var8 + var13, var5);
               fill(var7 + var13, var10 - var13, var9 - var13, var10, var5);
            }

            if (var12 > var14) {
               fill(var7, var8 + var13, var9, var10 - var13, var5);
            }
         }

         pixelsEnd();
      }
   }

   public static void roundOutline(int var0, int var1, int var2, int var3, int var4, int var5) {
      roundOutlineF(var0, var1, var2, var3, var4, 1.0F, var5);
   }

   public static void roundOutlineF(float var0, float var1, float var2, float var3, float var4, float var5, int var6) {
      if (!(var2 <= 1.0F) && !(var3 <= 1.0F) && visible(var6)) {
         float var7 = guiScale();
         int var8 = Math.round(var0 * var7);
         int var9 = Math.round(var1 * var7);
         int var10 = Math.round((var0 + var2) * var7);
         int var11 = Math.round((var1 + var3) * var7);
         int var12 = var10 - var8;
         int var13 = var11 - var9;
         int var14 = Math.max(1, Math.round(var5 * var7));
         int var15 = Math.max(var14, Math.min(Math.round(var4 * var7), Math.min(var12, var13) / 2));
         pixelsBegin(var7);
         int var16 = var15 * 2;
         int var17 = shape(var16, var14);
         blitPx(var17, var8, var9, 0, 0, var15, var15, var16, var6);
         blitPx(var17, var10 - var15, var9, var15, 0, var15, var15, var16, var6);
         blitPx(var17, var8, var11 - var15, 0, var15, var15, var15, var16, var6);
         blitPx(var17, var10 - var15, var11 - var15, var15, var15, var15, var15, var16, var6);
         fill(var8 + var15, var9, var10 - var15, var9 + var14, var6);
         fill(var8 + var15, var11 - var14, var10 - var15, var11, var6);
         fill(var8, var9 + var15, var8 + var14, var11 - var15, var6);
         fill(var10 - var14, var9 + var15, var10, var11 - var15, var6);
         pixelsEnd();
      }
   }

   public static void circle(float var0, float var1, float var2, int var3) {
      if (!(var2 <= 0.25F) && visible(var3)) {
         float var4 = guiScale();
         int var5 = Math.max(1, Math.round(var2 * 2.0F * var4));
         if (var5 > 512) {
            roundF(var0 - var2, var1 - var2, var2 * 2.0F, var2 * 2.0F, var2, var3);
         } else {
            int var6 = Math.round(var0 * var4 - var5 / 2.0F);
            int var7 = Math.round(var1 * var4 - var5 / 2.0F);
            pixelsBegin(var4);
            blitPx(shape(var5, 0), var6, var7, 0, 0, var5, var5, var5, var3);
            pixelsEnd();
         }
      }
   }

   public static void ring(float var0, float var1, float var2, int var3, int var4) {
      ringF(var0, var1, var2, var3, var4);
   }

   public static void ringF(float var0, float var1, float var2, int var3, float var4) {
      if (!(var2 < 1.0F) && visible(var3)) {
         float var5 = guiScale();
         int var6 = Math.max(1, Math.round(var4 * var5));
         int var7 = Math.round((var2 + var4 / 2.0F) * 2.0F * var5);
         pixelsBegin(var5);
         if (var7 <= 512) {
            int var8 = Math.round(var0 * var5 - var7 / 2.0F);
            int var9 = Math.round(var1 * var5 - var7 / 2.0F);
            blitPx(shape(var7, var6), var8, var9, 0, 0, var7, var7, var7, var3);
         } else {
            int var15 = Math.max(32, Math.round((float)((Math.PI * 2) * var2 * var5) / Math.max(1.0F, var6 * 0.5F)));
            int var16 = shape(var6, 0);

            for (int var10 = 0; var10 < var15; var10++) {
               double var11 = var10 * Math.PI * 2.0 / var15;
               int var13 = Math.round((float)((var0 + Math.cos(var11) * var2) * var5 - var6 / 2.0F));
               int var14 = Math.round((float)((var1 + Math.sin(var11) * var2) * var5 - var6 / 2.0F));
               blitPx(var16, var13, var14, 0, 0, var6, var6, var6, var3);
            }
         }

         pixelsEnd();
      }
   }

   public static void shadow(int var0, int var1, int var2, int var3, int var4, float var5) {
      for (int var6 = 8; var6 >= 1; var6--) {
         float var7 = var5 * 0.085F * (1.0F - var6 / 9.0F);
         roundF(var0 - var6, var1 - var6 + 3, var2 + var6 * 2, var3 + var6 * 2, var4 + var6, alpha(-16777216, var7));
      }
   }

   public static void hGradient(float var0, float var1, float var2, float var3, int var4, int var5) {
      if (!(var2 <= 0.0F) && !(var3 <= 0.0F)) {
         gradient(var0, var1, var0 + var2, var1 + var3, var4, var5, var5, var4);
      }
   }

   public static void vGradient(float var0, float var1, float var2, float var3, int var4, int var5) {
      if (!(var2 <= 0.0F) && !(var3 <= 0.0F)) {
         gradient(var0, var1, var0 + var2, var1 + var3, var4, var4, var5, var5);
      }
   }

   public static void enableScissor(float var0, float var1, float var2, float var3, float var4) {
      Minecraft var5 = Minecraft.getMinecraft();
      float var6 = guiScale() * var4;
      int var7 = Math.round(var0 * var6);
      int var8 = Math.round(var1 * var6);
      int var9 = Math.round(var2 * var6);
      int var10 = Math.round(var3 * var6);
      GL11.glEnable(3089);
      GL11.glScissor(var7, var5.displayHeight - var10, Math.max(0, var9 - var7), Math.max(0, var10 - var8));
   }

   public static void disableScissor() {
      GL11.glDisable(3089);
   }

   public static Txt comp(String var0) {
      return comp(var0, false);
   }

   public static Txt comp(String var0, boolean var1) {
      return Fx.smoothFont() ? new Txt(var0, var1 ? 1 : 0) : new Txt(var0, var1 ? 5 : 4);
   }

   public static Txt lyric(String var0, boolean var1, int var2) {
      switch (var2) {
         case 1:
            return new Txt(var0, 2);
         case 2:
            return new Txt(var0, 3);
         case 3:
            return new Txt(var0, var1 ? 5 : 4);
         default:
            return new Txt(var0, var1 ? 1 : 0);
      }
   }

   public static Txt seq(String var0) {
      return comp(var0);
   }

   public static float width(String var0) {
      return comp(var0).width();
   }

   public static float width(String var0, boolean var1) {
      return comp(var0, var1).width();
   }

   public static void text(String var0, float var1, float var2, int var3, boolean var4) {
      if (visible(var3) && !var0.isEmpty()) {
         comp(var0).draw(var1, var2, var3, var4);
      }
   }

   public static void text(String var0, float var1, float var2, int var3, float var4, boolean var5) {
      if (visible(var3) && !var0.isEmpty()) {
         if (Math.abs(var4 - 1.0F) < 0.01F) {
            text(var0, var1, var2, var3, var5);
         } else {
            GlStateManager.pushMatrix();
            GlStateManager.translate(var1, var2, 0.0F);
            GlStateManager.scale(var4, var4, 1.0F);
            comp(var0).draw(0.0F, 0.0F, var3, var5);
            GlStateManager.popMatrix();
         }
      }
   }

   public static void textCentered(String var0, float var1, float var2, int var3, float var4, boolean var5) {
      text(var0, var1 - width(var0) * var4 / 2.0F, var2, var3, var4, var5);
   }

   public static void textRight(String var0, float var1, float var2, int var3, boolean var4) {
      text(var0, var1 - width(var0), var2, var3, var4);
   }

   public static String trim(String var0, int var1) {
      if (width(var0) <= var1) {
         return var0;
      } else {
         String var2 = "...";
         float var3 = width((String)var2);
         StringBuilder var4 = new StringBuilder();
         int var5 = 0;

         while (var5 < var0.length()) {
            int var6 = var0.codePointAt(var5);
            String var7 = var4.toString() + new String(Character.toChars(var6));
            if (width(var7) + var3 > var1) {
               break;
            }

            var4.appendCodePoint(var6);
            var5 += Character.charCount(var6);
         }

         return var4 + var2;
      }
   }

   public static List<String> wrap(String var0, int var1) {
      ArrayList var2 = new ArrayList();
      StringBuilder var3 = new StringBuilder();

      for (String var7 : var0.split(" ")) {
         String var8 = var3.length() == 0 ? var7 : var3 + " " + var7;
         if (width(var8) > var1 && var3.length() > 0) {
            var2.add(var3.toString());
            var3 = new StringBuilder(var7);
         } else {
            var3 = new StringBuilder(var8);
         }
      }

      if (var3.length() > 0) {
         var2.add(var3.toString());
      }

      return var2;
   }

   public static void resetColor() {
      GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
      GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
   }

   public static boolean inside(double var0, double var2, float var4, float var5, float var6, float var7) {
      return var0 >= var4 && var2 >= var5 && var0 < var4 + var6 && var2 < var5 + var7;
   }
}
