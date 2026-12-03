package com.kangetsulyrics.gui;

import com.kangetsulyrics.KangetsuLyrics;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.font.LineMetrics;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import com.kangetsulyrics.port.GlStateManager;
import com.kangetsulyrics.port.Tessellator;
import com.kangetsulyrics.port.WorldRenderer;
import net.minecraft.client.renderer.texture.TextureUtil;
import com.kangetsulyrics.port.DefaultVertexFormats;
import com.kangetsulyrics.port.Compat;

public final class Fonts {
   public static final int SMOOTH = 0;
   public static final int SMOOTH_BOLD = 1;
   public static final int ELEGANT = 2;
   public static final int IMPACT = 3;
   public static final int PIXEL = 4;
   public static final int PIXEL_BOLD = 5;
   /** Montserrat SemiBold, the face of Negusify's lyrics view (made from its variable font at weight 600) */
   public static final int MONTSERRAT = 6;
   private static final int OVERSAMPLE = 5;
   private static final int PAGE = 1024;
   private static final FontRenderContext FRC = new FontRenderContext(null, true, true);
   private static Fonts.Ttf[] ttf;
   private static boolean failed;
   private static final List<Integer> PAGES = new ArrayList<>();
   private static int cx = 1024;
   private static int cy;
   private static int rowH;

   private Fonts() {
   }

   public static boolean isPixel(int var0) {
      return var0 == 4 || var0 == 5 || failed;
   }

   public static float width(int var0, String var1) {
      if (var1 == null || var1.isEmpty()) {
         return 0.0F;
      } else if (!isPixel(var0) && fonts() != null) {
         Fonts.Ttf var2 = ttf[var0];
         float var3 = 0.0F;
         int var4 = 0;

         while (var4 < var1.length()) {
            int var5 = var1.codePointAt(var4);
            var4 += Character.charCount(var5);
            var3 += var2.glyph(var5).advance;
         }

         return var3;
      } else {
         return vanilla().getStringWidth(var0 == 5 ? "§l" + var1 : var1);
      }
   }

   public static void draw(int var0, String var1, float var2, float var3, int var4, boolean var5) {
      if (var1 != null && !var1.isEmpty() && var4 >>> 24 > 3) {
         if (var5) {
            drawOnce(var0, var1, var2 + 1.0F, var3 + 1.0F, (var4 & 16579836) >> 2 | var4 & 0xFF000000);
         }

         drawOnce(var0, var1, var2, var3, var4);
      }
   }

   private static void drawOnce(int var0, String var1, float var2, float var3, int var4) {
      if (!isPixel(var0) && fonts() != null) {
         Fonts.Ttf var5 = ttf[var0];
         float var6 = (var4 >>> 24 & 0xFF) / 255.0F;
         float var7 = (var4 >> 16 & 0xFF) / 255.0F;
         float var8 = (var4 >> 8 & 0xFF) / 255.0F;
         float var9 = (var4 & 0xFF) / 255.0F;
         Tessellator var10 = Tessellator.getInstance();
         WorldRenderer var11 = var10.getWorldRenderer();
         GlStateManager.enableTexture2D();
         GlStateManager.enableBlend();
         GlStateManager.blendFunc(770, 771, 1, 0);
         int var12 = -1;
         float var13 = var2;
         int var14 = 0;

         while (var14 < var1.length()) {
            int var15 = var1.codePointAt(var14);
            var14 += Character.charCount(var15);
            Fonts.Glyph var16 = var5.glyph(var15);
            if (var16.vanilla != null) {
               if (var12 >= 0) {
                  var10.draw();
               }

               var12 = -1;
               Compat.drawString(vanilla(), var16.vanilla, var13, var3, var4, false);
               GlStateManager.enableBlend();
            } else if (var16.page >= 0) {
               if (var16.page != var12) {
                  if (var12 >= 0) {
                     var10.draw();
                  }

                  var12 = var16.page;
                  GlStateManager.bindTexture(PAGES.get(var12));
                  var11.begin(7, DefaultVertexFormats.POSITION_TEX_COLOR);
               }

               float var17 = var13 + var16.x0;
               float var18 = var3 + var16.y0;
               float var19 = var17 + var16.w;
               float var20 = var18 + var16.h;
               var11.pos(var17, var18, 0.0).tex(var16.u0, var16.v0).color(var7, var8, var9, var6).endVertex();
               var11.pos(var17, var20, 0.0).tex(var16.u0, var16.v1).color(var7, var8, var9, var6).endVertex();
               var11.pos(var19, var20, 0.0).tex(var16.u1, var16.v1).color(var7, var8, var9, var6).endVertex();
               var11.pos(var19, var18, 0.0).tex(var16.u1, var16.v0).color(var7, var8, var9, var6).endVertex();
            }

            var13 += var16.advance;
         }

         if (var12 >= 0) {
            var10.draw();
         }
      } else {
         Compat.drawString(vanilla(), var0 == 5 ? "§l" + var1 : var1, var2, var3, var4, false);
      }
   }

   private static FontRenderer vanilla() {
      return Minecraft.getMinecraft().fontRenderer;
   }

   private static Fonts.Ttf[] fonts() {
      if (ttf == null && !failed) {
         try {
            Fonts.Face var0 = face("smooth", 10.0F, 0.5F);
            Fonts.Face var1 = face("smooth_cyrillic", 9.3F, 0.5F);
            Fonts.Face var2 = face("smooth_bold", 10.0F, 0.5F);
            Fonts.Face var3 = face("smooth_cyrillic_bold", 9.3F, 0.5F);
            Fonts.Face var4 = face("elegant", 11.0F, 0.0F);
            Fonts.Face var5 = face("impact", 10.0F, 0.0F);
            Fonts.Face var8 = face("montserrat_semibold", 10.0F, 0.5F);
            // slots 4 and 5 are the pixel faces, which use Minecraft's own font
            Fonts.Ttf[] var6 = new Fonts.Ttf[]{
               new Fonts.Ttf(var0, var1), new Fonts.Ttf(var2, var3), new Fonts.Ttf(var4, var0, var1), new Fonts.Ttf(var5, var2, var3), null, null,
               new Fonts.Ttf(var8, var3, var2)
            };
            ttf = var6;
         } catch (Throwable var7) {
            failed = true;
            KangetsuLyrics.LOG.warn("Couldn't load the lyrics fonts, using Minecraft's font", var7);
         }

         return ttf;
      } else {
         return ttf;
      }
   }

   private static Fonts.Face face(String var0, float var1, float var2) throws Exception {
      InputStream var3 = Fonts.class.getResourceAsStream("/assets/kangetsulyrics/font/" + var0 + ".ttf");
      if (var3 == null) {
         throw new IllegalStateException("missing font " + var0);
      } else {
         Font var4;
         try {
            var4 = Font.createFont(0, var3);
         } finally {
            var3.close();
         }

         LineMetrics var5 = var4.deriveFont(100.0F).getLineMetrics("Hg", FRC);
         float var6 = (var5.getAscent() + var5.getDescent()) / 100.0F;
         Fonts.Face var7 = new Fonts.Face();
         var7.font = var4.deriveFont(var1 * 5.0F / Math.max(0.5F, var6));
         var7.baseline = 7.0F + var2;
         return var7;
      }
   }

   private static int[] alloc(int var0, int var1) {
      if (cx + var0 + 1 > 1024) {
         cx = 0;
         cy = cy + rowH + 1;
         rowH = 0;
      }

      if (PAGES.isEmpty() || cy + var1 + 1 > 1024) {
         int var2 = TextureUtil.glGenTextures();
         TextureUtil.allocateTexture(var2, 1024, 1024);
         BufferedImage var3 = new BufferedImage(1024, 64, 2);
         int[] var4 = new int[65536];

         for (int var5 = 0; var5 < var4.length; var5++) {
            var4[var5] = 16777215;
         }

         var3.setRGB(0, 0, 1024, 64, var4, 0, 1024);

         for (int var7 = 0; var7 < 1024; var7 += 64) {
            TextureUtil.uploadTextureImageSub(var2, var3, 0, var7, true, true);
         }

         PAGES.add(var2);
         cx = 0;
         cy = 0;
         rowH = 0;
      }

      int[] var6 = new int[]{PAGES.size() - 1, cx, cy};
      cx += var0 + 1;
      rowH = Math.max(rowH, var1);
      return var6;
   }

   private static final class Face {
      Font font;
      float baseline;

      private Face() {
      }
   }

   private static final class Glyph {
      int page = -1;
      float u0;
      float v0;
      float u1;
      float v1;
      float x0;
      float y0;
      float w;
      float h;
      float advance;
      String vanilla;

      private Glyph() {
      }
   }

   private static final class Ttf {
      final Fonts.Face[] chain;
      final Map<Integer, Fonts.Glyph> glyphs = new HashMap<>();

      Ttf(Fonts.Face... var1) {
         this.chain = var1;
      }

      Fonts.Glyph glyph(int var1) {
         Fonts.Glyph var2 = this.glyphs.get(var1);
         if (var2 == null) {
            var2 = this.make(var1);
            this.glyphs.put(var1, var2);
         }

         return var2;
      }

      private Fonts.Glyph make(int var1) {
         Fonts.Glyph var2 = new Fonts.Glyph();
         String var3 = new String(Character.toChars(var1));
         Fonts.Face var4 = null;

         for (Fonts.Face var8 : this.chain) {
            if (var8.font.canDisplay(var1)) {
               var4 = var8;
               break;
            }
         }

         if (var4 == null) {
            var2.vanilla = var1 <= 65535 ? var3 : "?";
            var2.advance = Fonts.vanilla().getStringWidth(var2.vanilla);
            return var2;
         } else {
            GlyphVector var14 = var4.font.createGlyphVector(Fonts.FRC, var3);
            var2.advance = (float)var14.getLogicalBounds().getWidth() / 5.0F;
            Rectangle var15 = var14.getPixelBounds(Fonts.FRC, 0.0F, 0.0F);
            if (var15.width > 0 && var15.height > 0) {
               byte var16 = 2;
               int var17 = var15.width + var16 * 2;
               int var9 = var15.height + var16 * 2;
               BufferedImage var10 = new BufferedImage(var17, var9, 2);
               Graphics2D var11 = var10.createGraphics();
               var11.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
               var11.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
               var11.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
               var11.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
               var11.setColor(Color.WHITE);
               var11.drawGlyphVector(var14, var16 - var15.x, var16 - var15.y);
               var11.dispose();
               int[] var12 = var10.getRGB(0, 0, var17, var9, null, 0, var17);

               for (int var13 = 0; var13 < var12.length; var13++) {
                  var12[var13] = var12[var13] & 0xFF000000 | 16777215;
               }

               var10.setRGB(0, 0, var17, var9, var12, 0, var17);
               int[] var18 = Fonts.alloc(var17, var9);
               TextureUtil.uploadTextureImageSub(Fonts.PAGES.get(var18[0]), var10, var18[1], var18[2], true, true);
               var2.page = var18[0];
               var2.u0 = var18[1] / 1024.0F;
               var2.v0 = var18[2] / 1024.0F;
               var2.u1 = (var18[1] + var17) / 1024.0F;
               var2.v1 = (var18[2] + var9) / 1024.0F;
               var2.x0 = (var15.x - var16) / 5.0F;
               var2.y0 = var4.baseline + (var15.y - var16) / 5.0F;
               var2.w = var17 / 5.0F;
               var2.h = var9 / 5.0F;
               return var2;
            } else {
               return var2;
            }
         }
      }
   }
}
