package com.kangetsulyrics;

import com.kangetsulyrics.setting.ModeSetting;

public final class LyricsPresets {
   public static final String[] NAMES = new String[]{
      "Custom", "Music edit", "Chill", "Hype", "Minimal", "Neon", "Retro", "Bouncy", "Dreamy", "Sky", "Battle", "Album"
   };
   private static final LyricsPresets.P[] PRESETS = new LyricsPresets.P[]{
      null,
      new LyricsPresets.P("Edit", "Normal", "Smooth", "Gradient", -9444394, -3561729, true, true, true, true, true, true),
      new LyricsPresets.P("Rise", "Chill", "Elegant", "Gradient", -7359233, -3561729, true, false, false, false, false, true),
      new LyricsPresets.P("Edit", "Hype", "Impact", "Rainbow", -42396, -12470, true, true, true, true, true, true),
      new LyricsPresets.P("Karaoke", "Chill", "Smooth", "Single", -921608, -921608, false, false, false, false, false, false),
      new LyricsPresets.P("Glitch", "Normal", "Smooth", "Gradient", -4883457, -9444394, true, true, true, true, false, false),
      new LyricsPresets.P("Typewriter", "Normal", "Pixel", "Single", -12470, -19620, true, false, false, false, false, true),
      new LyricsPresets.P("Drop", "Normal", "Impact", "Gradient", -34150, -19620, true, false, true, true, true, false),
      new LyricsPresets.P("Zoom", "Chill", "Elegant", "Gradient", -3561729, -7359233, true, false, true, false, false, true),
      new LyricsPresets.P("Rise", "Chill", "Elegant", "Gradient", -921608, -3561729, true, false, true, false, false, false),
      new LyricsPresets.P("Edit", "Hype", "Impact", "Gradient", -9444394, -921608, true, true, true, true, true, false),
      new LyricsPresets.P("Edit", "Normal", "Smooth", "Album", -921608, -3561729, true, true, true, true, true, true)
   };

   private LyricsPresets() {
   }

   private static void mode(ModeSetting var0, String var1) {
      int var2 = var0.options.indexOf(var1);
      if (var2 >= 0) {
         var0.set(var2);
      }
   }

   public static void apply(LyricsSettings var0, int var1) {
      if (var1 > 0 && var1 < PRESETS.length) {
         LyricsPresets.P var2 = PRESETS[var1];
         mode(var0.style, var2.style);
         mode(var0.intensity, var2.intensity);
         mode(var0.lyricFont, var2.font);
         mode(var0.colorMode, var2.colorMode);
         var0.color.set(var2.color);
         var0.color2.set(var2.color2);
         var0.glow.set(var2.glow);
         var0.chroma.set(var2.chroma);
         var0.sparkles.set(var2.sparkles);
         var0.impact.set(var2.impact);
         var0.beatZoom.set(var2.beatZoom);
         var0.cinematic.set(var2.cinematic);
      }
   }

   private static final class P {
      final String style;
      final String intensity;
      final String font;
      final String colorMode;
      final int color;
      final int color2;
      final boolean glow;
      final boolean chroma;
      final boolean sparkles;
      final boolean impact;
      final boolean beatZoom;
      final boolean cinematic;

      P(
         String var1,
         String var2,
         String var3,
         String var4,
         int var5,
         int var6,
         boolean var7,
         boolean var8,
         boolean var9,
         boolean var10,
         boolean var11,
         boolean var12
      ) {
         this.style = var1;
         this.intensity = var2;
         this.font = var3;
         this.colorMode = var4;
         this.color = var5;
         this.color2 = var6;
         this.glow = var7;
         this.chroma = var8;
         this.sparkles = var9;
         this.impact = var10;
         this.beatZoom = var11;
         this.cinematic = var12;
      }
   }
}
