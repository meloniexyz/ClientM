package com.kangetsulyrics.lyrics;

import com.kangetsulyrics.KangetsuLyrics;
import com.kangetsulyrics.LyricsSettings;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import cpw.mods.fml.common.Loader;

public final class LyricsDebug {
   public static final int OK = 0;
   public static final int WARN = 1;
   public static final int BAD = 2;
   public static final int INFO = 3;
   static long lastRender;
   static boolean hud;
   static boolean raining;
   static String placement = "?";
   /** Move with you: what share of the camera's movement the lyrics got in the last frame */
   static String moveWith = "off";
   static int line = -1;
   static int lines;
   static int worldPieces;
   static int behindWalls;
   static long pos;
   static int hudRecorded;
   static int hudDrawn;
   static int hudSteep;
   static int hudOff;
   private static int wp;
   private static int bw;
   private static final Deque<String> ERRORS = new ArrayDeque<>();

   private LyricsDebug() {
   }

   static void frame() {
      lastRender = System.nanoTime();
      worldPieces = wp;
      behindWalls = bw;
      wp = 0;
      bw = 0;
   }

   static void worldPiece() {
      wp++;
   }

   static void behindWall() {
      bw++;
   }

   public static synchronized void note(String var0) {
      String var1 = String.format(Locale.ROOT, "%tT %s", System.currentTimeMillis(), var0);
      if (ERRORS.isEmpty() || !ERRORS.peekLast().endsWith(var0)) {
         ERRORS.addLast(var1);

         while (ERRORS.size() > 4) {
            ERRORS.removeFirst();
         }
      }
   }

   private static synchronized List<String> errors() {
      return new ArrayList<>(ERRORS);
   }

   private static String mmss(long var0) {
      long var2 = Math.max(0L, var0) / 1000L;
      return var2 / 60L + ":" + (var2 % 60L < 10L ? "0" : "") + var2 % 60L;
   }

   public static List<LyricsDebug.Row> rows() {
      ArrayList var0 = new ArrayList();
      LyricsSettings var1 = KangetsuLyrics.SETTINGS;
      LyricsService var2 = LyricsService.INSTANCE;
      if (var1 == null) {
         var0.add(new LyricsDebug.Row(2, "Likely cause", "Settings didn't load"));
         return var0;
      } else {
         NowPlaying var3 = var2.now();
         Lyrics var4 = var2.lyrics();
         String var5 = var2.lyricsStatus();
         String var6 = var1.source.options.get(var1.source.get());
         boolean var7 = System.nanoTime() - lastRender < 1000000000L;
         boolean var8 = Loader.isModLoaded("kangetsuvisuals");
         byte var10 = 2;
         String var11 = var2.system.status();
         String var9;
         if (!var1.isEnabled()) {
            var9 = "Lyrics are switched off (Lyrics: ON on the main page)";
         } else if (var3 == null) {
            if (var1.source.get() == 1 && !var2.spotify.loggedIn()) {
               var9 = "Source is Spotify login, but you're not logged in";
            } else if (var1.source.get() == 2 && !SystemMediaSource.supported()) {
               var9 = "The system player doesn't work on this OS; use Spotify login";
            } else if (var11.contains("playerctl")) {
               var9 = "Linux needs playerctl installed for the system player";
            } else if (var11.contains("antivirus") || var11.contains("keeps getting stopped")) {
               var9 = "Something (antivirus?) keeps stopping the Windows media helper; use Spotify login";
            } else if (var11.startsWith("Couldn't start")) {
               var9 = "The system media helper couldn't start: " + var11;
            } else {
               var9 = "No music found: start a song in Spotify or your player (" + var6 + ")";
            }
         } else if (var4 == null) {
            if (var5.startsWith("Finding")) {
               var9 = "Still looking up the lyrics...";
               var10 = 1;
            } else if (var5.startsWith("Can't reach")) {
               var9 = "Can't reach the lyrics sites: check your internet / firewall";
            } else if (var5.startsWith("Instrumental")) {
               var9 = "This song is instrumental (no lyrics)";
               var10 = 1;
            } else {
               var9 = "No lyrics for this song on LRCLIB or NetEase" + (var1.plainLyrics.on() ? "" : " (try \"Unsynced lyrics fallback\")");
            }
         } else if (!var3.playing()) {
            var9 = "The music is paused";
            var10 = 1;
         } else if (!var7) {
            var9 = "The world isn't being drawn (in a menu or loading?)";
         } else if (line < 0 && !var4.lines.isEmpty() && pos < var4.lines.get(0).start()) {
            var9 = "Intro: the first line comes at " + mmss(var4.lines.get(0).start());
            var10 = 1;
         } else if (hud && hudRecorded > 0 && hudDrawn == 0 && behindWalls > 0) {
            var9 = "The lyrics are behind blocks (move, or turn on \"Show through walls\")";
         } else if (hud && hudRecorded > 0 && hudDrawn == 0 && hudOff > 0) {
            var9 = "The lyrics are off screen or behind you: turn around or use Follow view";
         } else if (!hud && worldPieces == 0 && line >= 0) {
            var9 = "Between lines (instrumental part)";
            var10 = 1;
         } else if (var4.estimated) {
            var9 = "Plain lyrics: the timing is guessed, use \"Timing offset\" to line it up";
            var10 = 1;
         } else if (var8) {
            var9 = "観月 Visuals is installed too: turn off its Spotify Lyrics module or you'll get two sets";
            var10 = 1;
         } else {
            var9 = "Everything looks fine";
            var10 = 0;
         }

         var0.add(new LyricsDebug.Row(var10, "Likely cause", var9));
         var0.add(new LyricsDebug.Row(var1.isEnabled() ? 0 : 2, "Lyrics", var1.isEnabled() ? "ON" : "OFF"));
         String var12 = var2.spotify.loggedIn() ? "logged in" : (var2.spotify.hasClientId() ? "not logged in" : "not set up");
         var0.add(new LyricsDebug.Row(3, "Source", var6 + " · Spotify " + var12));
         var0.add(new LyricsDebug.Row(3, "System player", SystemMediaSource.supported() ? var11 : "not on this OS"));
         if (var3 == null) {
            var0.add(new LyricsDebug.Row(2, "Now playing", "nothing"));
         } else {
            var0.add(new LyricsDebug.Row(0, "Now playing", var3.title() + " · " + var3.artist()));
            var0.add(
               new LyricsDebug.Row(
                  var3.playing() ? 0 : 1,
                  "Player",
                  var3.source() + " · " + (var3.playing() ? "playing" : "paused") + " · " + mmss(var3.positionMs()) + " / " + mmss(var3.durationMs())
               )
            );
         }

         var0.add(new LyricsDebug.Row(var4 != null ? (var4.estimated ? 1 : 0) : (var3 == null ? 3 : 2), "Lyrics found", var5.isEmpty() ? "-" : var5));
         if (var4 != null) {
            long var13 = Math.round(var1.offset.get());
            var0.add(
               new LyricsDebug.Row(3, "Timing", "line " + (line + 1) + " / " + lines + " · at " + mmss(pos) + (var13 != 0L ? " · offset " + var13 + " ms" : ""))
            );
         }

         boolean var20 = ShaderCompat.shaderPackOn();
         var0.add(
            new LyricsDebug.Row(
               3,
               "Shaders",
               (var20 ? "shader pack ON" : "no shader pack")
                  + " · drawing "
                  + (hud ? "on the HUD" : "in the world")
                  + " (Shader support: "
                  + var1.shaderMode.options.get(var1.shaderMode.get())
                  + ")"
            )
         );
         var0.add(new LyricsDebug.Row(var7 ? 0 : 1, "Placement", placement));
         var0.add(new LyricsDebug.Row(0, "Move with you", moveWith));
         if (hud) {
            int var14 = hudRecorded > 0 && hudDrawn == 0 ? 2 : 0;
            var0.add(
               new LyricsDebug.Row(
                  var14,
                  "Drawn",
                  hudDrawn
                     + " of "
                     + hudRecorded
                     + " pieces · "
                     + hudSteep
                     + " faded (steep angle) · "
                     + hudOff
                     + " off screen · "
                     + behindWalls
                     + " spots behind blocks"
               )
            );
         } else {
            var0.add(new LyricsDebug.Row(3, "Drawn", worldPieces + " pieces in the world"));
         }

         long var21 = (System.nanoTime() - LyricsRain.lastFrame()) / 1000000L;
         String var16 = !var1.albumRain.on()
            ? "off"
            : (
               !raining
                  ? "on (not raining)"
                  : (
                     var21 < 2000L
                        ? "tinting rain (" + Math.round(LyricsRain.strength() * 100.0F) + "%)"
                        : "rain hook isn't running (another mod changes the rain?)"
                  )
            );
         var0.add(new LyricsDebug.Row(var1.albumRain.on() && raining && var21 >= 2000L ? 1 : 3, "Album colour rain", var16));
         int var17 = var2.albumColor();
         var0.add(new LyricsDebug.Row(3, "Album colour", var17 == 0 ? "none (no cover found)" : String.format(Locale.ROOT, "#%06X", var17 & 16777215)));
         if (var8) {
            var0.add(new LyricsDebug.Row(1, "Other mods", "観月 Visuals is installed (two sets of lyrics if both are on)"));
         }

         for (String var19 : errors()) {
            var0.add(new LyricsDebug.Row(1, "Recent problem", var19));
         }

         return var0;
      }
   }

   public static String report() {
      StringBuilder var0 = new StringBuilder("Kangetsu Lyrics debug\n");
      var0.append("Mod version: ")
         .append("1.3.0+1.8.9")
         .append(" (Forge 1.8.9)")
         .append(" · OS: ")
         .append(System.getProperty("os.name"))
         .append(" · Java ")
         .append(System.getProperty("java.version"))
         .append('\n');

      for (LyricsDebug.Row var2 : rows()) {
         String var3 = var2.level() == 0 ? "[ok]  " : (var2.level() == 1 ? "[!]   " : (var2.level() == 2 ? "[X]   " : "      "));
         var0.append(var3).append(var2.label()).append(": ").append(var2.value()).append('\n');
      }

      return var0.toString();
   }

   public static final class Row {
      private final int level;
      private final String label;
      private final String value;

      public Row(int var1, String var2, String var3) {
         this.level = var1;
         this.label = var2;
         this.value = var3;
      }

      public int level() {
         return this.level;
      }

      public String label() {
         return this.label;
      }

      public String value() {
         return this.value;
      }
   }
}
