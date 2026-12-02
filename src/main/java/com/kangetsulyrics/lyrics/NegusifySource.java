package com.kangetsulyrics.lyrics;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.kangetsulyrics.KangetsuLyrics;
import java.util.Locale;

/**
 * Reads what Negusify is playing from its Minecraft bridge (Negusify → Settings → Minecraft lyrics), a read-only
 * endpoint on 127.0.0.1. Negusify reports the song, its position with the clock time it was taken, the playback
 * speed from its Speed panel, and the lyrics version and timing shift picked in its lyrics view.
 */
public final class NegusifySource {
   private static final int[] PORTS = new int[]{47824, 47825, 47826};
   private int port = -1;
   private long retryAt;
   private volatile String status = "Not connected";
   private volatile Lyrics lyrics;
   private String lyricsKey = "";
   private volatile String lyricsFor = "";

   public String status() {
      return this.status;
   }

   /** Lyrics Negusify sent for the song with this key, or null to look them up as usual. */
   public Lyrics lyricsFor(NowPlaying now) {
      return now != null && now.key().equals(this.lyricsFor) ? this.lyrics : null;
   }

   /** The song Negusify is playing, or null when it isn't open, the bridge is off or nothing plays. */
   public NowPlaying poll() {
      long wall = System.currentTimeMillis();
      if (wall < this.retryAt) {
         return null;
      }

      JsonObject reply = this.fetch();
      if (reply == null) {
         this.status = "Negusify isn't open, or Minecraft lyrics is off in its Settings";
         this.retryAt = wall + 3000L;
         return null;
      }

      JsonElement songEl = reply.get("song");
      if (songEl == null || !songEl.isJsonObject()) {
         this.status = "Nothing playing in Negusify";
         return null;
      }

      JsonObject song = songEl.getAsJsonObject();
      long received = System.nanoTime();
      double rate = num(song, "rate", 1.0);
      if (!(rate > 0.0) || rate > 8.0) {
         rate = 1.0;
      }

      boolean playing = song.has("playing") && song.get("playing").getAsBoolean();
      long duration = (long)num(song, "durationMs", 0.0);
      long position = (long)num(song, "positionMs", 0.0);
      if (playing) {
         // the position was taken at sampledAtMs; carry it to now at the song's speed
         long late = (long)num(reply, "serverNowMs", wall) - (long)num(song, "sampledAtMs", wall);
         position += (long)(Math.max(0L, late) * rate);
      }

      if (duration > 0L) {
         position = Math.min(position, duration);
      }

      String art = str(song, "artUrl");
      if (art.startsWith("/")) {
         art = "http://127.0.0.1:" + this.port + art;
      }

      NowPlaying now = new NowPlaying(
         str(song, "title"), str(song, "artist"), str(song, "album"), duration, Math.max(0L, position), playing, received, "Negusify", art, rate
      );
      this.readLyrics(now, song);
      this.status = rate == 1.0 ? "Listening to Negusify" : String.format(Locale.ROOT, "Listening to Negusify at %.2fx", rate);
      return now;
   }

   private JsonObject fetch() {
      if (this.port > 0) {
         JsonObject got = this.fetch(this.port);
         if (got != null) {
            return got;
         }
      }

      for (int p : PORTS) {
         if (p != this.port) {
            JsonObject got = this.fetch(p);
            if (got != null) {
               this.port = p;
               return got;
            }
         }
      }

      this.port = -1;
      return null;
   }

   private JsonObject fetch(int p) {
      try {
         Http.Response res = Http.request("GET", "http://127.0.0.1:" + p + "/v1/now", null, null, 1500);
         if (res.code != 200) {
            return null;
         }

         JsonElement el = new JsonParser().parse(res.text());
         return el.isJsonObject() && el.getAsJsonObject().has("serverNowMs") ? el.getAsJsonObject() : null;
      } catch (Exception e) {
         return null;
      }
   }

   /** Turns Negusify's chosen lyrics into the mod's own, with Negusify's timing shift baked into the times. */
   private void readLyrics(NowPlaying now, JsonObject song) {
      JsonElement lyEl = song.get("lyrics");
      if (lyEl == null || !lyEl.isJsonObject()) {
         this.set(now, "", null);
         return;
      }

      JsonObject ly = lyEl.getAsJsonObject();
      long offset = (long)num(ly, "offsetMs", 0.0);
      JsonElement linesEl = ly.get("lines");
      if (linesEl != null && linesEl.isJsonArray() && linesEl.getAsJsonArray().size() > 0) {
         StringBuilder lrc = new StringBuilder();

         for (JsonElement lineEl : linesEl.getAsJsonArray()) {
            if (!lineEl.isJsonObject()) {
               continue;
            }

            JsonObject line = lineEl.getAsJsonObject();
            // Negusify shows a line once position + offset reaches its time
            lrc.append(stamp('[', (long)num(line, "t", 0.0) - offset, ']'));
            JsonElement wordsEl = line.get("words");
            if (wordsEl != null && wordsEl.isJsonArray() && wordsEl.getAsJsonArray().size() > 0) {
               JsonArray words = wordsEl.getAsJsonArray();

               for (int i = 0; i < words.size(); i++) {
                  JsonObject w = words.get(i).getAsJsonObject();
                  lrc.append(stamp('<', (long)num(w, "t", 0.0) - offset, '>')).append(str(w, "text").trim());
                  if (i + 1 < words.size()) {
                     lrc.append(' ');
                  }
               }
            } else {
               lrc.append(str(line, "text"));
            }

            lrc.append('\n');
         }

         String key = "synced|" + lrc;
         if (!key.equals(this.lyricsKey)) {
            this.set(now, key, Lyrics.parse(lrc.toString()));
         } else {
            this.lyricsFor = now.key();
         }

         return;
      }

      String plain = str(ly, "plain");
      boolean plainOk = KangetsuLyrics.SETTINGS == null || KangetsuLyrics.SETTINGS.plainLyrics.on();
      if (!plain.trim().isEmpty() && plainOk) {
         String key = "plain|" + now.durationMs() + "|" + plain;
         if (!key.equals(this.lyricsKey)) {
            this.set(now, key, Lyrics.fromPlain(plain, now.durationMs()));
         } else {
            this.lyricsFor = now.key();
         }
      } else {
         this.set(now, "", null);
      }
   }

   private void set(NowPlaying now, String key, Lyrics parsed) {
      if (parsed != null && parsed.lines.isEmpty()) {
         parsed = null;
      }

      this.lyricsKey = key;
      this.lyrics = parsed;
      this.lyricsFor = parsed == null ? "" : now.key();
   }

   private static String stamp(char open, long ms, char close) {
      ms = Math.max(0L, ms);
      return String.format(Locale.ROOT, "%c%02d:%02d.%03d%c", open, ms / 60000L, ms / 1000L % 60L, ms % 1000L, close);
   }

   private static double num(JsonObject o, String k, double fallback) {
      try {
         JsonElement e = o.get(k);
         return e != null && e.isJsonPrimitive() ? e.getAsDouble() : fallback;
      } catch (Exception e) {
         return fallback;
      }
   }

   private static String str(JsonObject o, String k) {
      JsonElement e = o.get(k);
      return e != null && e.isJsonPrimitive() ? e.getAsString() : "";
   }
}
