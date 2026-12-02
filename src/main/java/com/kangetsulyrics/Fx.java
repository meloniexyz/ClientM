package com.kangetsulyrics;

public final class Fx {
   private Fx() {
   }

   public static boolean animations() {
      return true;
   }

   public static float animationSpeed() {
      return 1.0F;
   }

   public static boolean smoothFont() {
      return KangetsuLyrics.SETTINGS == null || KangetsuLyrics.SETTINGS.smoothFont.on();
   }
}
