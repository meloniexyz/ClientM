package com.kangetsulyrics.lyrics;

import com.kangetsulyrics.KangetsuLyrics;
import com.kangetsulyrics.LyricsSettings;
import com.kangetsulyrics.gui.Draw;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import com.kangetsulyrics.port.GlStateManager;
import com.kangetsulyrics.port.Tessellator;
import com.kangetsulyrics.port.WorldRenderer;
import com.kangetsulyrics.port.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import com.kangetsulyrics.port.BlockPos.MutableBlockPos;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraftforge.client.IRenderHandler;
import org.lwjgl.opengl.GL11;

public final class LyricsRain {
   private static boolean installed;
   private static float strength;
   private static float beat;
   private static int color = -1;
   private static long last;
   private static int ticks;
   private static final ResourceLocation RAIN = new ResourceLocation("textures/environment/rain.png");
   private static final ResourceLocation SNOW = new ResourceLocation("textures/environment/snow.png");
   private static final float[] RAIN_X = new float[1024];
   private static final float[] RAIN_Y = new float[1024];
   private static final Random RANDOM = new Random();
   private static final IRenderHandler RENDERER;

   private LyricsRain() {
   }

   static long lastFrame() {
      return last;
   }

   static float strength() {
      return strength;
   }

   public static void tick(Minecraft var0) {
      if (!var0.isGamePaused()) {
         ticks++;
      }

      WorldClient var1 = var0.theWorld;
      if (var1 == null) {
         installed = false;
      } else {
         LyricsSettings var2 = KangetsuLyrics.SETTINGS;
         boolean var3 = var2 != null && var2.isEnabled() && var2.albumRain.on() && !ShaderCompat.shaderPackOn();
         IRenderHandler var4 = var1.provider.getWeatherRenderer();
         if (var3 && var4 == null) {
            var1.provider.setWeatherRenderer(RENDERER);
            installed = true;
         } else if (!var3 && var4 == RENDERER) {
            var1.provider.setWeatherRenderer(null);
            installed = false;
         } else {
            installed = var4 == RENDERER;
         }
      }
   }

   static boolean installed() {
      return installed;
   }

   private static void frame() {
      long var0 = System.nanoTime();
      float var2 = last == 0L ? 0.016F : Math.min(0.1F, (float)(var0 - last) / 1.0E9F);
      last = var0;
      LyricsSettings var3 = KangetsuLyrics.SETTINGS;
      NowPlaying var4 = var3 != null && var3.isEnabled() && var3.albumRain.on() ? LyricsService.INSTANCE.now() : null;
      boolean var5 = var4 != null && var4.playing();
      strength = strength + ((var5 ? 1.0F : 0.0F) - strength) * (1.0F - (float)Math.exp(-var2 * 1.6F));
      if (strength < 0.003F) {
         strength = 0.0F;
         beat = 0.0F;
      } else {
         int var6 = LyricsService.INSTANCE.albumColor();
         int var7 = var6 != 0 ? var6 : LyricsRenderer.accent();
         color = Draw.mix(color, 0xFF000000 | var7, 1.0F - (float)Math.exp(-var2 * 3.0F));
         if (!var5) {
            beat = beat * (float)Math.exp(-var2 * 6.0F);
         } else {
            Lyrics var8 = LyricsService.INSTANCE.lyrics();
            long var9 = LyricsRenderer.clockMs();
            beat = var8 != null ? var8.beat(var9) : (float)Math.exp(-((float)(var9 % 500L) / 500.0F) * 7.0F);
         }
      }
   }

   private static int tint(float var0) {
      if (strength <= 0.0F) {
         return Draw.withAlpha(16777215, Math.round(var0 * 255.0F));
      } else {
         int var1 = Draw.mix(-1, color, 0.85F * strength);
         var1 = Draw.mix(var1, Draw.brighten(color, 0.6F), Math.min(1.0F, beat * 0.7F) * strength);
         float var2 = Math.min(1.0F, var0 * (1.0F + (0.2F + 0.6F * beat) * strength));
         return Draw.withAlpha(var1, Math.round(var2 * 255.0F));
      }
   }

   private static void draw(float var0, Minecraft var1) {
      float var2 = var1.theWorld.getRainStrength(var0);
      if (!(var2 <= 0.0F)) {
         var1.entityRenderer.enableLightmap(0.0);
         Entity var3 = var1.renderViewEntity;
         WorldClient var4 = var1.theWorld;
         int var5 = MathHelper.floor_double(var3.posX);
         int var6 = MathHelper.floor_double(var3.posY);
         int var7 = MathHelper.floor_double(var3.posZ);
         Tessellator var8 = Tessellator.getInstance();
         WorldRenderer var9 = var8.getWorldRenderer();
         GlStateManager.disableCull();
         GL11.glNormal3f(0.0F, 1.0F, 0.0F);
         GlStateManager.enableBlend();
         GlStateManager.blendFunc(770, 771, 1, 0);
         GlStateManager.alphaFunc(516, 0.1F);
         double var10 = var3.lastTickPosX + (var3.posX - var3.lastTickPosX) * var0;
         double var12 = var3.lastTickPosY + (var3.posY - var3.lastTickPosY) * var0;
         double var14 = var3.lastTickPosZ + (var3.posZ - var3.lastTickPosZ) * var0;
         int var16 = MathHelper.floor_double(var12);
         int var17 = var1.gameSettings.fancyGraphics ? 10 : 5;
         byte var18 = -1;
         float var19 = ticks + var0;
         var9.setTranslation(-var10, -var12, -var14);
         GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
         MutableBlockPos var20 = new MutableBlockPos();

         for (int var21 = var7 - var17; var21 <= var7 + var17; var21++) {
            for (int var22 = var5 - var17; var22 <= var5 + var17; var22++) {
               int var23 = (var21 - var7 + 16) * 32 + var22 - var5 + 16;
               double var24 = RAIN_X[var23] * 0.5;
               double var26 = RAIN_Y[var23] * 0.5;
               var20.set(var22, 0, var21);
               BiomeGenBase var28 = var4.getBiomeGenForCoords(var20.getX(), var20.getZ());
               if (var28.canSpawnLightningBolt() || var28.getEnableSnow()) {
                  int var29 = var4.getPrecipitationHeight(var20.getX(), var20.getZ());
                  int var30 = Math.max(var6 - var17, var29);
                  int var31 = Math.max(var6 + var17, var29);
                  int var32 = Math.max(var29, var16);
                  if (var30 != var31) {
                     RANDOM.setSeed(var22 * var22 * 3121 + var22 * 45238971 ^ var21 * var21 * 418711 + var21 * 13761);
                     var20.set(var22, var30, var21);
                     float var33 = var28.getFloatTemperature(var20.getX(), var20.getY(), var20.getZ());
                     if (var4.getWorldChunkManager().getTemperatureAtHeight(var33, var29) >= 0.15F) {
                        if (var18 != 0) {
                           if (var18 >= 0) {
                              var8.draw();
                           }

                           var18 = 0;
                           var1.getTextureManager().bindTexture(RAIN);
                           var9.begin(7, DefaultVertexFormats.PARTICLE_POSITION_TEX_COLOR_LMAP);
                        }

                        double var34 = ((double)(ticks + var22 * var22 * 3121 + var22 * 45238971 + var21 * var21 * 418711 + var21 * 13761 & 31) + var0)
                           / 32.0
                           * (3.0 + RANDOM.nextDouble());
                        double var36 = var22 + 0.5F - var3.posX;
                        double var38 = var21 + 0.5F - var3.posZ;
                        float var40 = MathHelper.sqrt_double(var36 * var36 + var38 * var38) / var17;
                        float var41 = ((1.0F - var40 * var40) * 0.5F + 0.5F) * var2;
                        var20.set(var22, var32, var21);
                        int var42 = var4.getLightBrightnessForSkyBlocks(var20.getX(), var20.getY(), var20.getZ(), 0);
                        int var43 = var42 >> 16 & 65535;
                        int var44 = var42 & 65535;
                        int var45 = tint(var41);
                        int var46 = var45 >> 16 & 0xFF;
                        int var47 = var45 >> 8 & 0xFF;
                        int var48 = var45 & 0xFF;
                        int var49 = var45 >>> 24 & 0xFF;
                        var9.pos(var22 - var24 + 0.5, var30, var21 - var26 + 0.5)
                           .tex(0.0, var30 * 0.25 + var34)
                           .color(var46, var47, var48, var49)
                           .lightmap(var43, var44)
                           .endVertex();
                        var9.pos(var22 + var24 + 0.5, var30, var21 + var26 + 0.5)
                           .tex(1.0, var30 * 0.25 + var34)
                           .color(var46, var47, var48, var49)
                           .lightmap(var43, var44)
                           .endVertex();
                        var9.pos(var22 + var24 + 0.5, var31, var21 + var26 + 0.5)
                           .tex(1.0, var31 * 0.25 + var34)
                           .color(var46, var47, var48, var49)
                           .lightmap(var43, var44)
                           .endVertex();
                        var9.pos(var22 - var24 + 0.5, var31, var21 - var26 + 0.5)
                           .tex(0.0, var31 * 0.25 + var34)
                           .color(var46, var47, var48, var49)
                           .lightmap(var43, var44)
                           .endVertex();
                     } else {
                        if (var18 != 1) {
                           if (var18 >= 0) {
                              var8.draw();
                           }

                           var18 = 1;
                           var1.getTextureManager().bindTexture(SNOW);
                           var9.begin(7, DefaultVertexFormats.PARTICLE_POSITION_TEX_COLOR_LMAP);
                        }

                        double var50 = ((ticks & 511) + var0) / 512.0F;
                        double var51 = RANDOM.nextDouble() + var19 * 0.01 * (float)RANDOM.nextGaussian();
                        double var52 = RANDOM.nextDouble() + var19 * (float)RANDOM.nextGaussian() * 0.001;
                        double var53 = var22 + 0.5F - var3.posX;
                        double var54 = var21 + 0.5F - var3.posZ;
                        float var55 = MathHelper.sqrt_double(var53 * var53 + var54 * var54) / var17;
                        float var56 = ((1.0F - var55 * var55) * 0.3F + 0.5F) * var2;
                        var20.set(var22, var32, var21);
                        int var57 = (var4.getLightBrightnessForSkyBlocks(var20.getX(), var20.getY(), var20.getZ(), 0) * 3 + 15728880) / 4;
                        int var58 = var57 >> 16 & 65535;
                        int var59 = var57 & 65535;
                        var9.pos(var22 - var24 + 0.5, var30, var21 - var26 + 0.5)
                           .tex(0.0 + var51, var30 * 0.25 + var50 + var52)
                           .color(1.0F, 1.0F, 1.0F, var56)
                           .lightmap(var58, var59)
                           .endVertex();
                        var9.pos(var22 + var24 + 0.5, var30, var21 + var26 + 0.5)
                           .tex(1.0 + var51, var30 * 0.25 + var50 + var52)
                           .color(1.0F, 1.0F, 1.0F, var56)
                           .lightmap(var58, var59)
                           .endVertex();
                        var9.pos(var22 + var24 + 0.5, var31, var21 + var26 + 0.5)
                           .tex(1.0 + var51, var31 * 0.25 + var50 + var52)
                           .color(1.0F, 1.0F, 1.0F, var56)
                           .lightmap(var58, var59)
                           .endVertex();
                        var9.pos(var22 - var24 + 0.5, var31, var21 - var26 + 0.5)
                           .tex(0.0 + var51, var31 * 0.25 + var50 + var52)
                           .color(1.0F, 1.0F, 1.0F, var56)
                           .lightmap(var58, var59)
                           .endVertex();
                     }
                  }
               }
            }
         }

         if (var18 >= 0) {
            var8.draw();
         }

         var9.setTranslation(0.0, 0.0, 0.0);
         GlStateManager.enableCull();
         GlStateManager.disableBlend();
         GlStateManager.alphaFunc(516, 0.1F);
         Draw.resetColor();
         var1.entityRenderer.disableLightmap(0.0);
      }
   }

   static {
      for (int var0 = 0; var0 < 32; var0++) {
         for (int var1 = 0; var1 < 32; var1++) {
            float var2 = var1 - 16;
            float var3 = var0 - 16;
            float var4 = MathHelper.sqrt_float(var2 * var2 + var3 * var3);
            RAIN_X[var0 << 5 | var1] = -var3 / var4;
            RAIN_Y[var0 << 5 | var1] = var2 / var4;
         }
      }

      RENDERER = new IRenderHandler() {
         public void render(float var1, WorldClient var2, Minecraft var3) {
            try {
               LyricsRain.frame();
               LyricsRain.draw(var1, var3);
            } catch (Throwable var5) {
               KangetsuLyrics.LOG.debug("Rain drawing failed", var5);
               LyricsDebug.note("Rain drawing failed: " + var5);
            }
         }
      };
   }
}
