package com.kangetsulyrics.lyrics;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.kangetsulyrics.KangetsuLyrics;
import java.text.Normalizer;
import java.text.Normalizer.Form;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

final class LyricsFinder {
   private static final String UA = "Kangetsu Lyrics (Minecraft client mod)";
   private static final Pattern BRACKETS = Pattern.compile("\\s*[(\\[{【（][^)\\]}】）]*[)\\]}】）]");
   private static final Pattern FEAT = Pattern.compile("(?i)\\s+(feat\\.?|ft\\.?|featuring)\\s+.*$");
   private static final Pattern DASH_TAIL = Pattern.compile(
      "(?i)\\s+[-–—]\\s+.*\\b(remaster(ed)?|version|edit|mix|mono|stereo|live|deluxe|bonus|single|demo|acoustic|instrumental|sped up|slowed|from|soundtrack|anniversary)\\b.*$"
   );
   private static final Pattern NOISE = Pattern.compile(
      "(?i)\\b(official\\s+(music\\s+)?(video|audio|lyric video|visualizer)|lyrics?\\s+video|lyrics?|audio|hd|hq|4k|mv|m/v|explicit|clean)\\b"
   );
   private static final Pattern CREDIT = Pattern.compile(
      "^\\s*(作词|作曲|编曲|制作人|制作|混音|母带|和声|吉他|贝斯|鼓|录音|监制|出品|发行|统筹|词|曲|lyrics by|composed by|produced by|written by|arranged by|mixed by|mastered by|composer|lyricist|producer)\\s*[:：].*",
      2
   );
   boolean reached;

   private static boolean isBlank(String var0) {
      return var0 == null || var0.trim().isEmpty();
   }

   LyricsFinder.Result find(NowPlaying var1, boolean var2) {
      this.reached = false;
      long var3 = var1.durationMs();
      List var5 = queries(var1);
      String var6 = null;
      boolean var7 = false;
      LyricsFinder.Query var8 = (LyricsFinder.Query)var5.get(0);
      JsonElement var9 = this.get(
         "https://lrclib.net/api/get?track_name="
            + enc(var8.title())
            + "&artist_name="
            + enc(var8.artist())
            + (isBlank(var1.album()) ? "" : "&album_name=" + enc(var1.album()))
            + (var3 > 0L ? "&duration=" + Math.round(var3 / 1000.0) : ""),
         false
      );
      if (var9 != null && var9.isJsonObject()) {
         JsonObject var10 = var9.getAsJsonObject();
         Lyrics var11 = synced(var10);
         if (var11 != null) {
            return new LyricsFinder.Result(var11, "Synced lyrics");
         }

         if (bool(var10, "instrumental")) {
            var7 = true;
         }

         if (var6 == null) {
            var6 = str(var10, "plainLyrics");
         }
      }

      for (LyricsFinder.Query var18 : (java.lang.Iterable<LyricsFinder.Query>) var5) {
         JsonElement var12 = this.get(
            "https://lrclib.net/api/search?track_name=" + enc(var18.title()) + (isBlank(var18.artist()) ? "" : "&artist_name=" + enc(var18.artist())), false
         );
         LyricsFinder.Pick var13 = pickLrclib(var12, var18, var3);
         if (var13.synced != null) {
            return new LyricsFinder.Result(var13.synced, "Synced lyrics");
         }

         if (var6 == null) {
            var6 = var13.plain;
         }

         var7 |= var13.instrumental;
      }

      LyricsFinder.Query var17 = (LyricsFinder.Query)var5.get(var5.size() > 1 ? 1 : 0);
      JsonElement var19 = this.get("https://lrclib.net/api/search?q=" + enc((var17.artist() + " " + var17.title()).trim()), false);
      LyricsFinder.Pick var20 = pickLrclib(var19, var17, var3);
      if (var20.synced != null) {
         return new LyricsFinder.Result(var20.synced, "Synced lyrics");
      } else {
         if (var6 == null) {
            var6 = var20.plain;
         }

         if (!var7) {
            for (LyricsFinder.Query var14 : (java.lang.Iterable<LyricsFinder.Query>) var5) {
               Lyrics var15 = this.netease(var14, var3);
               if (var15 != null) {
                  return new LyricsFinder.Result(var15, "Synced lyrics (NetEase)");
               }
            }
         }

         if (var7) {
            return new LyricsFinder.Result(null, "Instrumental");
         } else {
            if (var2 && var6 != null && !isBlank(var6)) {
               Lyrics var22 = Lyrics.fromPlain(var6, var3);
               if (!var22.lines.isEmpty()) {
                  return new LyricsFinder.Result(var22, "Lyrics (timing estimated)");
               }
            }

            return null;
         }
      }
   }

   private static List<LyricsFinder.Query> queries(NowPlaying var0) {
      String var1 = var0.title().trim();
      String var2 = mainArtist(var0.artist());
      String var3 = var0.artist() == null ? "" : var0.artist().split(",")[0].trim();
      LinkedHashSet var4 = new LinkedHashSet();
      var4.add(new LyricsFinder.Query(var1, var3));
      var4.add(new LyricsFinder.Query(cleanTitle(var1), var2));
      if (!var3.equals(var2)) {
         var4.add(new LyricsFinder.Query(cleanTitle(var1), var3));
      }

      String[] var5 = var1.split("\\s+[-–—|]\\s+", 2);
      if (var5.length == 2 && !var0.source().toLowerCase(Locale.ROOT).contains("spotify")) {
         var4.add(new LyricsFinder.Query(cleanTitle(var5[1]), mainArtist(cleanTitle(var5[0]))));
         var4.add(new LyricsFinder.Query(cleanTitle(var5[0]), mainArtist(cleanTitle(var5[1]))));
      }

      Iterator var6 = var4.iterator();

      while (var6.hasNext()) {
         if (isBlank(((LyricsFinder.Query)var6.next()).title())) {
            var6.remove();
         }
      }

      if (var4.isEmpty()) {
         var4.add(new LyricsFinder.Query(var1, var2));
      }

      return new ArrayList<>(var4);
   }

   private static String cleanTitle(String var0) {
      String var1 = FEAT.matcher(var0).replaceAll("");
      var1 = DASH_TAIL.matcher(var1).replaceAll("");
      var1 = BRACKETS.matcher(var1).replaceAll("");
      var1 = NOISE.matcher(var1).replaceAll("");
      var1 = var1.replaceAll("\\s{2,}", " ").replaceAll("[\\s\\-–—|]+$", "").trim();
      return var1.isEmpty() ? var0.trim() : var1;
   }

   private static String mainArtist(String var0) {
      String var1 = var0 == null ? "" : var0;
      var1 = var1.split("\\s*(,|;|&|/|\\s+x\\s+|\\s+feat\\.?\\s+|\\s+ft\\.?\\s+|\\s+and\\s+)\\s*", 2)[0];
      var1 = var1.replaceAll("(?i)\\s*-\\s*topic$", "").replaceAll("(?i)vevo$", "").replaceAll("(?i)\\s+official$", "");
      return var1.trim();
   }

   private static String norm(String var0) {
      String var1 = Normalizer.normalize(cleanTitle(var0), Form.NFKD).replaceAll("\\p{M}", "");
      return var1.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
   }

   private static boolean titleMatches(String var0, String var1) {
      String var2 = norm(var0);
      String var3 = norm(var1);
      if (var2.isEmpty() || var3.isEmpty()) {
         return false;
      } else if (var2.equals(var3)) {
         return true;
      } else {
         String var4 = var2.length() < var3.length() ? var2 : var3;
         String var5 = var4 == var2 ? var3 : var2;
         return var4.length() >= 4 && var5.contains(var4) && var4.length() >= var5.length() * 0.55;
      }
   }

   private static boolean artistMatches(String var0, String var1) {
      String var2 = norm(var1);
      if (var2.isEmpty()) {
         return true;
      } else {
         String var3 = norm(var0);
         if (var3.isEmpty()) {
            return false;
         } else if (!var3.contains(var2) && !var2.contains(var3)) {
            for (String var7 : var2.split(" ")) {
               if (var7.length() >= 3 && var3.contains(var7)) {
                  return true;
               }
            }

            return false;
         } else {
            return true;
         }
      }
   }

   private static LyricsFinder.Pick pickLrclib(JsonElement var0, LyricsFinder.Query var1, long var2) {
      LyricsFinder.Pick var4 = new LyricsFinder.Pick();
      if (var0 != null && var0.isJsonArray()) {
         JsonArray var5 = var0.getAsJsonArray();
         double var6 = Double.MAX_VALUE;
         double var8 = Double.MAX_VALUE;

         for (JsonElement var11 : var5) {
            if (var11.isJsonObject()) {
               JsonObject var12 = var11.getAsJsonObject();
               if (titleMatches(str(var12, "trackName", ""), var1.title()) && artistMatches(str(var12, "artistName", ""), var1.artist())) {
                  double var13 = var2 > 0L && var12.has("duration") && !var12.get("duration").isJsonNull()
                     ? Math.abs(var12.get("duration").getAsDouble() - var2 / 1000.0)
                     : 0.0;
                  if (!(var13 > 5.0)) {
                     if (bool(var12, "instrumental") && var13 < 2.0) {
                        var4.instrumental = true;
                     }

                     String var15 = str(var12, "syncedLyrics");
                     if (var15 != null && var13 < var6) {
                        Lyrics var16 = Lyrics.parse(var15);
                        if (!var16.lines.isEmpty()) {
                           var4.synced = var16;
                           var6 = var13;
                        }
                     }

                     String var17 = str(var12, "plainLyrics");
                     if (var17 != null && !isBlank(var17) && var13 < var8) {
                        var4.plain = var17;
                        var8 = var13;
                     }
                  }
               }
            }
         }

         return var4;
      } else {
         return var4;
      }
   }

   private static Lyrics synced(JsonObject var0) {
      String var1 = str(var0, "syncedLyrics");
      if (var1 == null) {
         return null;
      } else {
         Lyrics var2 = Lyrics.parse(var1);
         return var2.lines.isEmpty() ? null : var2;
      }
   }

   private Lyrics netease(LyricsFinder.Query var1, long var2) {
      JsonElement var4 = this.get(
         "https://music.163.com/api/search/get/web?type=1&offset=0&limit=10&s=" + enc((var1.title() + " " + var1.artist()).trim()), true
      );
      if (var4 != null && var4.isJsonObject()) {
         JsonObject var5 = var4.getAsJsonObject();
         if (var5.has("result") && var5.get("result").isJsonObject()) {
            JsonObject var6 = var5.getAsJsonObject("result");
            if (var6.has("songs") && var6.get("songs").isJsonArray()) {
               for (JsonElement var8 : var6.getAsJsonArray("songs")) {
                  if (var8.isJsonObject()) {
                     JsonObject var9 = var8.getAsJsonObject();
                     if (titleMatches(str(var9, "name", ""), var1.title())) {
                        StringBuilder var10 = new StringBuilder();
                        if (var9.has("artists") && var9.get("artists").isJsonArray()) {
                           for (JsonElement var12 : var9.getAsJsonArray("artists")) {
                              if (var12.isJsonObject()) {
                                 var10.append(str(var12.getAsJsonObject(), "name", "")).append(' ');
                              }
                           }
                        }

                        if (artistMatches(var10.toString(), var1.artist())
                           && (var2 <= 0L || !var9.has("duration") || Math.abs(var9.get("duration").getAsLong() - var2) <= 4000L)
                           && var9.has("id")) {
                           JsonElement var20 = this.get("https://music.163.com/api/song/lyric?id=" + var9.get("id").getAsLong() + "&lv=1&kv=1&tv=-1", true);
                           if (var20 != null && var20.isJsonObject()) {
                              JsonObject var21 = var20.getAsJsonObject();
                              if (var21.has("lrc") && var21.get("lrc").isJsonObject()) {
                                 String var13 = str(var21.getAsJsonObject("lrc"), "lyric");
                                 if (var13 != null && !isBlank(var13)) {
                                    StringBuilder var14 = new StringBuilder();

                                    for (String var18 : var13.split("\\r?\\n")) {
                                       String var19 = var18.replaceAll("^(\\[[^\\]]*])+", "");
                                       if (!CREDIT.matcher(var19).matches() && !var19.contains("纯音乐")) {
                                          var14.append(var18).append('\n');
                                       }
                                    }

                                    Lyrics var22 = Lyrics.parse(var14.toString());
                                    if (var22.lines.size() >= 3) {
                                       return var22;
                                    }
                                 }
                              }
                           }
                        }
                     }
                  }
               }

               return null;
            } else {
               return null;
            }
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   private JsonElement get(String var1, boolean var2) {
      try {
         HashMap var3 = new HashMap();
         if (var2) {
            var3.put("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Kangetsu Lyrics (Minecraft client mod)");
            var3.put("Referer", "https://music.163.com/");
         } else {
            var3.put("User-Agent", "Kangetsu Lyrics (Minecraft client mod)");
         }

         Http.Response var4 = Http.get(var1, var3, 8000);
         this.reached = true;
         return var4.code != 200 ? null : new JsonParser().parse(var4.text());
      } catch (Exception var5) {
         KangetsuLyrics.LOG.debug("Lyrics request failed: " + var1, var5);
         return null;
      }
   }

   private static String str(JsonObject var0, String var1) {
      return var0.has(var1) && var0.get(var1).isJsonPrimitive() ? var0.get(var1).getAsString() : null;
   }

   private static String str(JsonObject var0, String var1, String var2) {
      String var3 = str(var0, var1);
      return var3 == null ? var2 : var3;
   }

   private static boolean bool(JsonObject var0, String var1) {
      return var0.has(var1) && var0.get(var1).isJsonPrimitive() && var0.get(var1).getAsBoolean();
   }

   private static String enc(String var0) {
      return Http.enc(var0);
   }

   private static final class Pick {
      Lyrics synced;
      String plain;
      boolean instrumental;

      private Pick() {
      }
   }

   private static final class Query {
      private final String title;
      private final String artist;

      Query(String var1, String var2) {
         this.title = var1;
         this.artist = var2;
      }

      String title() {
         return this.title;
      }

      String artist() {
         return this.artist;
      }

      @Override
      public boolean equals(Object var1) {
         return var1 instanceof LyricsFinder.Query
            && ((LyricsFinder.Query)var1).title.equals(this.title)
            && ((LyricsFinder.Query)var1).artist.equals(this.artist);
      }

      @Override
      public int hashCode() {
         return this.title.hashCode() * 31 + this.artist.hashCode();
      }
   }

   static final class Result {
      private final Lyrics lyrics;
      private final String status;

      Result(Lyrics var1, String var2) {
         this.lyrics = var1;
         this.status = var2;
      }

      Lyrics lyrics() {
         return this.lyrics;
      }

      String status() {
         return this.status;
      }
   }
}
