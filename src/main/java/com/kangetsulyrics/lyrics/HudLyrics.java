package com.kangetsulyrics.lyrics;

import com.kangetsulyrics.KangetsuLyrics;
import com.kangetsulyrics.gui.Draw;
import com.kangetsulyrics.gui.Txt;
import com.kangetsulyrics.math.Mat4;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import com.kangetsulyrics.port.GlStateManager;
import com.kangetsulyrics.port.Tessellator;
import com.kangetsulyrics.port.WorldRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import com.kangetsulyrics.port.DefaultVertexFormats;
import org.lwjgl.opengl.GL11;

public final class HudLyrics {
   private static final int TEXT = 0;
   private static final int PUFF = 1;
   private static final int QUAD = 2;
   private static final int PUFF_TEX = 64;
   private static final List<HudLyrics.Cmd> POOL = new ArrayList<>();
   private static final List<HudLyrics.Cmd> FRAME = new ArrayList<>();
   private static int used;
   private static final Mat4 PV = new Mat4();
   private static final Mat4 FULL = new Mat4();
   private static final float[] V = new float[4];
   private static final float[] P = new float[12];
   private static boolean ready;
   private static float groupDepth;
   private static float groupAlpha = 1.0F;
   private static DynamicTexture puffTex;
   private static final Mat4 AFF = new Mat4();
   private static float fade = 1.0F;
   private static int why;

   private HudLyrics() {
   }

   public static void reset() {
      used = 0;
      ready = false;
   }

   public static boolean begin() {
      reset();

      try {
         PV.set(LyricsRenderer.projectionView());
      } catch (Throwable var1) {
         return false;
      }

      ready = true;
      return true;
   }

   public static boolean recording() {
      return ready;
   }

   public static void group(float var0, float var1) {
      groupDepth = var0;
      groupAlpha = var1;
   }

   private static HudLyrics.Cmd next(int var0, Mat4 var1, int var2) {
      HudLyrics.Cmd var3;
      if (used < POOL.size()) {
         var3 = POOL.get(used);
      } else {
         var3 = new HudLyrics.Cmd();
         POOL.add(var3);
      }

      used++;
      var3.kind = var0;
      var3.order = used;
      var3.pose.set(var1);
      var3.depth = groupDepth;
      var3.color = Draw.alpha(var2, groupAlpha);
      return var3;
   }

   public static void text(Mat4 var0, float var1, float var2, Txt var3, boolean var4, int var5) {
      if (ready && Draw.visible(Draw.alpha(var5, groupAlpha))) {
         HudLyrics.Cmd var6 = next(0, var0, var5);
         var6.x = var1;
         var6.y = var2;
         var6.text = var3;
         var6.shadow = var4;
         var6.width = var3.width();
      }
   }

   public static void puff(Mat4 var0, float var1, float var2, float var3, int var4) {
      if (ready && Draw.visible(Draw.alpha(var4, groupAlpha))) {
         HudLyrics.Cmd var5 = next(1, var0, var4);
         var5.x = var1;
         var5.y = var2;
         var5.x1 = var3;
      }
   }

   public static void quad(Mat4 var0, float var1, float var2, float var3, float var4, int var5) {
      if (ready && Draw.visible(Draw.alpha(var5, groupAlpha))) {
         HudLyrics.Cmd var6 = next(2, var0, var5);
         var6.x = var1;
         var6.y = var2;
         var6.x1 = var3;
         var6.y1 = var4;
      }
   }

   public static void render(int var0, int var1) {
      if (ready && used != 0) {
         FRAME.clear();

         for (int var2 = 0; var2 < used; var2++) {
            FRAME.add(POOL.get(var2));
         }

         Collections.sort(FRAME, new Comparator<HudLyrics.Cmd>() {
            public int compare(HudLyrics.Cmd var1, HudLyrics.Cmd var2) {
               int var3 = Float.compare(var2.depth, var1.depth);
               return var3 != 0 ? var3 : Integer.compare(var1.order, var2.order);
            }
         });
         int var11 = 0;
         int var3 = 0;
         int var4 = 0;
         GlStateManager.enableBlend();
         GlStateManager.blendFunc(770, 771, 1, 0);
         GlStateManager.alphaFunc(516, 0.003F);

         try {
            for (HudLyrics.Cmd var6 : FRAME) {
               FULL.set(PV).mul(var6.pose);
               float[] var7;
               if (var6.kind == 0) {
                  float var8 = var6.x + var6.width / 2.0F;
                  float var9 = var6.y + 4.0F;
                  var7 = affine(var8, var9, Math.max(1.0F, var6.width / 2.0F), 4.5F, var0, var1);
               } else if (var6.kind == 1) {
                  var7 = affine(var6.x, var6.y, Math.max(0.5F, var6.x1), Math.max(0.5F, var6.x1), var0, var1);
               } else {
                  float var12 = var6.x1 - var6.x;
                  float var14 = var6.y1 - var6.y;
                  if (var12 <= 0.0F || var14 <= 0.0F) {
                     continue;
                  }

                  var7 = affine((var6.x + var6.x1) / 2.0F, (var6.y + var6.y1) / 2.0F, Math.max(1.0F, var12 / 2.0F), Math.max(0.5F, var14 / 2.0F), var0, var1);
               }

               if (var7 == null) {
                  if (why == 2) {
                     var3++;
                  } else {
                     var4++;
                  }
               } else {
                  var11++;
                  if (fade < 0.99F) {
                     var3++;
                  }

                  GlStateManager.pushMatrix();
                  glAffine(var7);
                  int var13 = Draw.alpha(var6.color, fade);
                  if (var6.kind == 0) {
                     var6.text.draw(var6.x, var6.y, var13, var6.shadow);
                  } else if (var6.kind == 1) {
                     float var15 = var6.x1;
                     puffQuad(var6.x - var15, var6.y - var15, var6.x + var15, var6.y + var15, var13);
                  } else {
                     fillQuad(var6.x, var6.y, var6.x1, var6.y1, var13);
                  }

                  GlStateManager.popMatrix();
               }
            }
         } catch (Throwable var10) {
            KangetsuLyrics.LOG.debug("HUD lyrics failed", var10);
            LyricsDebug.note("HUD drawing failed: " + var10);
         }

         GlStateManager.alphaFunc(516, 0.1F);
         LyricsDebug.hudRecorded = used;
         LyricsDebug.hudDrawn = var11;
         LyricsDebug.hudSteep = var3;
         LyricsDebug.hudOff = var4;
         used = 0;
         ready = false;
      } else {
         LyricsDebug.hudOff = 0;
         LyricsDebug.hudSteep = 0;
         LyricsDebug.hudDrawn = 0;
         LyricsDebug.hudRecorded = 0;
         used = 0;
      }
   }

   private static void glAffine(float[] var0) {
      AFF.identity();
      AFF.m[0] = var0[0];
      AFF.m[1] = var0[1];
      AFF.m[4] = var0[2];
      AFF.m[5] = var0[3];
      AFF.m[12] = var0[4];
      AFF.m[13] = var0[5];
      AFF.glMul();
   }

   private static void fillQuad(float var0, float var1, float var2, float var3, int var4) {
      Tessellator var5 = Tessellator.getInstance();
      WorldRenderer var6 = var5.getWorldRenderer();
      GlStateManager.disableTexture2D();
      var6.begin(7, DefaultVertexFormats.POSITION_COLOR);
      int var7 = var4 >> 16 & 0xFF;
      int var8 = var4 >> 8 & 0xFF;
      int var9 = var4 & 0xFF;
      int var10 = var4 >>> 24 & 0xFF;
      var6.pos(var0, var1, 0.0).color(var7, var8, var9, var10).endVertex();
      var6.pos(var0, var3, 0.0).color(var7, var8, var9, var10).endVertex();
      var6.pos(var2, var3, 0.0).color(var7, var8, var9, var10).endVertex();
      var6.pos(var2, var1, 0.0).color(var7, var8, var9, var10).endVertex();
      var5.draw();
      GlStateManager.enableTexture2D();
   }

   private static void puffQuad(float var0, float var1, float var2, float var3, int var4) {
      Tessellator var5 = Tessellator.getInstance();
      WorldRenderer var6 = var5.getWorldRenderer();
      GlStateManager.enableTexture2D();
      GlStateManager.bindTexture(puffTexture().getGlTextureId());
      var6.begin(7, DefaultVertexFormats.POSITION_TEX_COLOR);
      int var7 = var4 >> 16 & 0xFF;
      int var8 = var4 >> 8 & 0xFF;
      int var9 = var4 & 0xFF;
      int var10 = var4 >>> 24 & 0xFF;
      var6.pos(var0, var1, 0.0).tex(0.0, 0.0).color(var7, var8, var9, var10).endVertex();
      var6.pos(var0, var3, 0.0).tex(0.0, 1.0).color(var7, var8, var9, var10).endVertex();
      var6.pos(var2, var3, 0.0).tex(1.0, 1.0).color(var7, var8, var9, var10).endVertex();
      var6.pos(var2, var1, 0.0).tex(1.0, 0.0).color(var7, var8, var9, var10).endVertex();
      var5.draw();
   }

   private static boolean project(float var0, float var1, int var2, int var3, int var4) {
      FULL.transform(var0, var1, 0.0F, 1.0F, V);
      if (V[3] < 0.05F) {
         return false;
      } else {
         P[var2] = (V[0] / V[3] * 0.5F + 0.5F) * var3;
         P[var2 + 1] = (0.5F - V[1] / V[3] * 0.5F) * var4;
         return true;
      }
   }

   private static float[] affine(float var0, float var1, float var2, float var3, int var4, int var5) {
      fade = 1.0F;
      why = 1;
      if (project(var0, var1, 0, var4, var5)
         && project(var0 + 0.5F, var1, 2, var4, var5)
         && project(var0 - 0.5F, var1, 4, var4, var5)
         && project(var0, var1 + 0.5F, 6, var4, var5)
         && project(var0, var1 - 0.5F, 8, var4, var5)) {
         float var6 = (P[2] - P[4]) / 1.0F;
         float var7 = (P[3] - P[5]) / 1.0F;
         float var8 = (P[6] - P[8]) / 1.0F;
         float var9 = (P[7] - P[9]) / 1.0F;
         if (var6 * var9 - var7 * var8 <= 0.0F) {
            return null;
         } else {
            float var10 = (float)(Math.sqrt(var6 * var6 + var7 * var7) * var2 + Math.sqrt(var8 * var8 + var9 * var9) * var3);
            if (var10 > var4 * 2) {
               return null;
            } else if (!(P[0] < -var10 - var4) && !(P[0] > var4 * 2 + var10) && !(P[1] < -var10 - var5) && !(P[1] > var5 * 2 + var10)) {
               float var11 = 0.0F;

               for (int var12 = 0; var12 < 4; var12++) {
                  float var13 = (var12 & 1) == 0 ? -var2 : var2;
                  float var14 = (var12 & 2) == 0 ? -var3 : var3;
                  if (!project(var0 + var13, var1 + var14, 10, var4, var5)) {
                     return null;
                  }

                  float var15 = P[0] + var6 * var13 + var8 * var14;
                  float var16 = P[1] + var7 * var13 + var9 * var14;
                  float var17 = (float)Math.sqrt((P[10] - var15) * (P[10] - var15) + (P[11] - var16) * (P[11] - var16));
                  var11 = Math.max(var11, var17 / Math.max(2.0F, var10));
               }

               if (var11 > 0.55F) {
                  why = 2;
                  return null;
               } else {
                  fade = 1.0F - Math.max(0.0F, Math.min(1.0F, (var11 - 0.2F) / 0.35F));
                  return new float[]{var6, var7, var8, var9, P[0] - var6 * var0 - var8 * var1, P[1] - var7 * var0 - var9 * var1};
               }
            } else {
               return null;
            }
         }
      } else {
         return null;
      }
   }

   private static DynamicTexture puffTexture() {
      if (puffTex != null) {
         return puffTex;
      } else {
         BufferedImage var0 = new BufferedImage(64, 64, 2);
         float var1 = 32.0F;

         for (int var2 = 0; var2 < 64; var2++) {
            for (int var3 = 0; var3 < 64; var3++) {
               float var4 = (var3 + 0.5F - var1) / var1;
               float var5 = (var2 + 0.5F - var1) / var1;
               float var6 = (float)Math.sqrt(var4 * var4 + var5 * var5);
               float var7 = var6 >= 1.0F ? 0.0F : (var6 < 0.5F ? 1.0F - 0.9F * var6 : 1.1F * (1.0F - var6));
               var0.setRGB(var3, var2, Math.round(Math.max(0.0F, Math.min(1.0F, var7)) * 255.0F) << 24 | 16777215);
            }
         }

         puffTex = new DynamicTexture(var0);
         GlStateManager.bindTexture(puffTex.getGlTextureId());
         GL11.glTexParameteri(3553, 10241, 9729);
         GL11.glTexParameteri(3553, 10240, 9729);
         return puffTex;
      }
   }

   private static final class Cmd {
      int kind;
      int order;
      final Mat4 pose = new Mat4();
      float x;
      float y;
      float x1;
      float y1;
      float depth;
      Txt text;
      float width;
      int color;
      boolean shadow;

      private Cmd() {
      }
   }
}
