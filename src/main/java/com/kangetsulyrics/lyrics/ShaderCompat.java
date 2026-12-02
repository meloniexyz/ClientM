package com.kangetsulyrics.lyrics;

import com.kangetsulyrics.KangetsuLyrics;
import com.kangetsulyrics.LyricsSettings;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

public final class ShaderCompat {
   private static Method isShaders;
   private static Field packLoaded;
   private static boolean looked;
   private static boolean broken;
   private static long nextCheck;
   private static boolean cached;

   private ShaderCompat() {
   }

   private static void look() {
      looked = true;

      for (String var3 : new String[]{"Config", "net.optifine.Config"}) {
         try {
            isShaders = Class.forName(var3).getMethod("isShaders");
            return;
         } catch (Throwable var6) {
         }
      }

      for (String var10 : new String[]{"shadersmod.client.Shaders", "net.optifine.shaders.Shaders"}) {
         try {
            packLoaded = Class.forName(var10).getField("shaderPackLoaded");
            return;
         } catch (Throwable var5) {
         }
      }
   }

   public static boolean optifine() {
      if (!looked) {
         look();
      }

      return isShaders != null || packLoaded != null;
   }

   public static boolean shaderPackOn() {
      if (!looked) {
         look();
      }

      if (!broken && (isShaders != null || packLoaded != null)) {
         long var0 = System.currentTimeMillis();
         if (var0 < nextCheck) {
            return cached;
         } else {
            nextCheck = var0 + 500L;

            try {
               cached = isShaders != null ? (Boolean)isShaders.invoke(null) : packLoaded.getBoolean(null);
            } catch (Throwable var3) {
               broken = true;
               cached = false;
               KangetsuLyrics.LOG.debug("Couldn't ask OptiFine whether a shader pack is on", var3);
            }

            return cached;
         }
      } else {
         return false;
      }
   }

   public static boolean hudMode(LyricsSettings var0) {
      switch (var0.shaderMode.get()) {
         case 1:
            return true;
         case 2:
            return false;
         default:
            return shaderPackOn();
      }
   }
}
