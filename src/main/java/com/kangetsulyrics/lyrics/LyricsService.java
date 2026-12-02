package com.kangetsulyrics.lyrics;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.kangetsulyrics.KangetsuLyrics;
import com.kangetsulyrics.gui.Draw;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;

public final class LyricsService {
   public static final LyricsService INSTANCE = new LyricsService();
   public final SpotifySource spotify = new SpotifySource();
   public final SystemMediaSource system = new SystemMediaSource();
   public final NegusifySource negusify = new NegusifySource();
   private final ScheduledExecutorService exec = Executors.newSingleThreadScheduledExecutor(var0 -> {
      Thread var1 = new Thread(var0, "KangetsuVisuals lyrics");
      var1.setDaemon(true);
      return var1;
   });
   private final Map<String, LyricsFinder.Result> cache = Collections.synchronizedMap(new HashMap<>());
   private ScheduledFuture<?> task;
   private volatile NowPlaying now;
   private volatile Lyrics lyrics;
   private volatile String lyricsStatus = "";
   private volatile String loadingKey = "";
   private volatile LyricsService.Source source = LyricsService.Source.AUTO;
   private volatile int albumColor;
   private volatile String artKey = "";
   /** the cover just downloaded, for the sky animation to pick up on the render thread */
   private volatile BufferedImage pendingArt;
   private volatile String pendingArtKey = "";
   /** set when a new song has no cover, so the sky stops showing the last song's */
   private volatile boolean pendingNoArt;
   private volatile NowPlaying demoNow;
   private volatile Lyrics demoLyrics;
   private static final String DEMO_LRC = "[00:01.20]Late night, the city's glowing\n[00:04.60]Neon running through my veins\n[00:08.00]We don't stop, we keep on going\n[00:11.40]Dancing in the pouring rain\n[00:14.80]Turn it UP!\n[00:16.60]Feel the bass drop\n[00:18.40]Every heartbeat on the beat\n[00:21.80]Lights out, never stopping\n[00:25.20]This is where we come alive\n[00:28.80]\n[00:32.20]One more time!\n[00:34.60]\n";

   private LyricsService() {
   }

   public NowPlaying now() {
      NowPlaying var1 = this.demoNow;
      if (var1 != null) {
         if (var1.positionMs() < var1.durationMs()) {
            return var1;
         }

         this.demoNow = null;
      }

      return this.now;
   }

   /** The cover downloaded since the last call, or null. */
   public BufferedImage takePendingArt() {
      BufferedImage var1 = this.pendingArt;
      this.pendingArt = null;
      return var1;
   }

   public String pendingArtKey() {
      return this.pendingArtKey;
   }

   /** True once after a song turned out to have no cover. */
   public boolean takeNoArt() {
      boolean var1 = this.pendingNoArt;
      this.pendingNoArt = false;
      return var1;
   }

   public int albumColor() {
      return this.demoPlaying() ? -28729 : this.albumColor;
   }

   public Lyrics lyrics() {
      return this.demoNow != null ? this.demoLyrics : this.lyrics;
   }

   public boolean demoPlaying() {
      NowPlaying var1 = this.demoNow;
      return var1 != null && var1.positionMs() < var1.durationMs();
   }

   public void startDemo() {
      this.demoLyrics = Lyrics.parse(
         "[00:01.20]Late night, the city's glowing\n[00:04.60]Neon running through my veins\n[00:08.00]We don't stop, we keep on going\n[00:11.40]Dancing in the pouring rain\n[00:14.80]Turn it UP!\n[00:16.60]Feel the bass drop\n[00:18.40]Every heartbeat on the beat\n[00:21.80]Lights out, never stopping\n[00:25.20]This is where we come alive\n[00:28.80]\n[00:32.20]One more time!\n[00:34.60]\n"
      );
      this.demoNow = new NowPlaying("Neon Rain", "観月 Visuals demo", "", 37000L, 0L, true, System.nanoTime(), "demo");
   }

   public void stopDemo() {
      this.demoNow = null;
   }

   public String lyricsStatus() {
      return this.demoPlaying() ? "Demo song" : this.lyricsStatus;
   }

   public void setSource(LyricsService.Source var1) {
      this.source = var1;
   }

   public synchronized void start() {
      if (this.task == null) {
         this.task = this.exec.scheduleWithFixedDelay(this::poll, 0L, 1200L, TimeUnit.MILLISECONDS);
      }
   }

   public synchronized void stop() {
      if (this.task != null) {
         this.task.cancel(false);
      }

      this.task = null;
      this.system.stop();
      this.now = null;
   }

   private void poll() {
      try {
         if (this.source == LyricsService.Source.NEGUSIFY || this.source == LyricsService.Source.AUTO) {
            NowPlaying var5 = this.negusify.poll();
            if (var5 != null || this.source == LyricsService.Source.NEGUSIFY) {
               this.system.stop();
               this.update(var5);
               return;
            }
         }

         NowPlaying var1 = null;
         boolean var2 = this.source != LyricsService.Source.SYSTEM && this.spotify.loggedIn();
         boolean var3 = this.source == LyricsService.Source.SYSTEM || this.source == LyricsService.Source.AUTO && !this.spotify.loggedIn();
         if (var2) {
            var1 = this.spotify.poll();
         }

         if (var1 == null && this.source == LyricsService.Source.AUTO && SystemMediaSource.supported()) {
            var3 = true;
         }

         if (var3 && SystemMediaSource.supported()) {
            this.system.start();
            if (var1 == null) {
               var1 = this.system.latest();
            }
         } else if (!var3) {
            this.system.stop();
         }

         this.update(var1);
      } catch (Exception var4) {
         KangetsuLyrics.LOG.debug("Lyrics poll failed", var4);
      }
   }

   private void update(NowPlaying var1) {
      NowPlaying var2 = this.now;
      if (var1 == null) {
         this.now = null;
      } else if (var2 == null || !var2.key().equals(var1.key()) || var2.playing() != var1.playing() || var2.rate() != var1.rate() || Math.abs(var2.positionMs() - var1.progressMs()) >= 350L) {
         this.now = var1;
         if (var2 == null || !var2.key().equals(var1.key())) {
            this.fetchLyrics(var1);
            this.fetchArt(var1);
         }
      }

      // a different lyrics version or timing shift picked in Negusify mid-song
      if (var1 != null && "Negusify".equals(var1.source())) {
         Lyrics var3 = this.negusify.lyricsFor(var1);
         if (var3 != null && var3 != this.lyrics) {
            this.loadingKey = var1.key() + "|negusify";
            this.lyrics = var3;
            this.lyricsStatus = "Lyrics from Negusify";
         } else if (var3 == null && "Lyrics from Negusify".equals(this.lyricsStatus)) {
            this.fetchLyrics(var1);
         }
      }
   }

   public void refetch() {
      this.exec.execute(() -> {
         NowPlaying var1 = this.now;
         if (var1 != null) {
            this.fetchLyrics(var1);
         }
      });
   }

   private void fetchLyrics(NowPlaying var1) {
      Lyrics var5 = this.negusify.lyricsFor(var1);
      if (var5 != null) {
         this.loadingKey = var1.key() + "|negusify";
         this.lyrics = var5;
         this.lyricsStatus = "Lyrics from Negusify";
         return;
      }

      boolean var2 = KangetsuLyrics.SETTINGS == null || KangetsuLyrics.SETTINGS.plainLyrics.on();
      String var3 = var1.key() + (var2 ? "|plain" : "");
      this.loadingKey = var3;
      LyricsFinder.Result var4 = this.cache.get(var3);
      if (var4 != null) {
         this.lyrics = var4.lyrics();
         this.lyricsStatus = var4.status();
      } else {
         this.lyrics = null;
         this.lyricsStatus = "Finding lyrics...";
         this.exec.execute(() -> this.lookup(var1, var3, var2, 0));
      }
   }

   private void lookup(NowPlaying var1, String var2, boolean var3, int var4) {
      if (var2.equals(this.loadingKey)) {
         LyricsFinder var5 = new LyricsFinder();
         LyricsFinder.Result var6 = null;

         try {
            var6 = var5.find(var1, var3);
         } catch (Exception var8) {
            KangetsuLyrics.LOG.debug("Lyrics lookup failed", var8);
            LyricsDebug.note("Lyrics lookup failed: " + var8);
         }

         if (var6 == null && !var5.reached && var4 < 4) {
            this.lyricsStatus = "Can't reach the lyrics sites, trying again...";
            this.exec.schedule(() -> this.lookup(var1, var2, var3, var4 + 1), 10L << var4, TimeUnit.SECONDS);
         } else {
            if (var6 == null) {
               var6 = new LyricsFinder.Result(null, "No lyrics found for this song");
            }

            if (var6.lyrics() != null && var6.lyrics().lines.isEmpty()) {
               var6 = new LyricsFinder.Result(null, "No lyrics found for this song");
            }

            this.cache.put(var2, var6);
            if (var2.equals(this.loadingKey)) {
               this.lyrics = var6.lyrics();
               this.lyricsStatus = var6.status();
            }
         }
      }
   }

   private void fetchArt(NowPlaying var1) {
      this.albumColor = 0;
      String var2 = var1.artUrl();
      this.artKey = var1.key();
      String var3 = var1.key();
      this.exec.execute(() -> {
         int var4 = 0;

         try {
            String var5 = var2 != null && (var2.startsWith("https://") || var2.startsWith("http://127.0.0.1:")) ? var2 : itunesArt(var1);
            if (var5 == null || !var3.equals(this.artKey)) {
               if (var5 == null && var3.equals(this.artKey)) {
                  this.pendingArt = null;
                  this.pendingNoArt = true;
               }

               return;
            }

            byte[] var6 = Http.get(var5, null, 8000).body;
            BufferedImage var7 = ImageIO.read(new ByteArrayInputStream(var6));
            if (var7 != null) {
               var4 = mainColor(var7);
               if (var3.equals(this.artKey)) {
                  this.pendingArtKey = var3;
                  this.pendingArt = var7;
               }
            }
         } catch (Throwable var8) {
            KangetsuLyrics.LOG.debug("Album colour failed", var8);
            LyricsDebug.note("Album colour failed: " + var8);
         }

         if (var3.equals(this.artKey)) {
            this.albumColor = var4;
         }
      });
   }

   private static String itunesArt(NowPlaying var0) {
      String var1 = var0.artist() == null ? "" : var0.artist().split(",")[0].trim();
      String var2 = var0.title();
      if (var2 != null && !var2.trim().isEmpty()) {
         JsonElement var3 = get("https://itunes.apple.com/search?media=music&entity=song&limit=5&term=" + enc((var1 + " " + var2).trim()));
         if (var3 != null && var3.isJsonObject() && var3.getAsJsonObject().has("results")) {
            String var4 = var2.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");

            for (JsonElement var6 : var3.getAsJsonObject().getAsJsonArray("results")) {
               if (var6.isJsonObject()) {
                  JsonObject var7 = var6.getAsJsonObject();
                  if (var7.has("artworkUrl100") && var7.get("artworkUrl100").isJsonPrimitive()) {
                     String var8 = var7.get("artworkUrl100").getAsString().replace("100x100", "300x300");
                     if (var8.startsWith("https://")) {
                        String var9 = var7.has("trackName") && var7.get("trackName").isJsonPrimitive() ? var7.get("trackName").getAsString() : "";
                        String var10 = var9.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
                        if (!var10.isEmpty() && (var10.contains(var4) || var4.contains(var10))) {
                           return var8;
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
   }

   private static int mainColor(BufferedImage var0) {
      double var1 = 0.0;
      double var3 = 0.0;
      double var5 = 0.0;
      double var7 = 0.0;
      int var9 = Math.max(1, Math.min(var0.getWidth(), var0.getHeight()) / 32);

      for (int var10 = 0; var10 < var0.getHeight(); var10 += var9) {
         for (int var11 = 0; var11 < var0.getWidth(); var11 += var9) {
            int var12 = var0.getRGB(var11, var10);
            float[] var13 = hsv(var12 >> 16 & 0xFF, var12 >> 8 & 0xFF, var12 & 0xFF);
            double var14 = 0.05 + var13[1] * var13[1] * var13[2];
            var1 += (var12 >> 16 & 0xFF) * var14;
            var3 += (var12 >> 8 & 0xFF) * var14;
            var5 += (var12 & 0xFF) * var14;
            var7 += var14;
         }
      }

      if (var7 <= 0.0) {
         return 0;
      } else {
         float[] var16 = hsv((int)(var1 / var7), (int)(var3 / var7), (int)(var5 / var7));
         float var17 = var16[1] < 0.12F ? var16[1] : Math.max(0.45F, Math.min(0.8F, var16[1] * 1.3F));
         return 0xFF000000 | Draw.hsvToRgb(var16[0], var17, Math.max(0.88F, var16[2])) & 16777215;
      }
   }

   private static float[] hsv(int var0, int var1, int var2) {
      int var3 = Math.max(var0, Math.max(var1, var2));
      int var4 = Math.min(var0, Math.min(var1, var2));
      float var5 = var3 - var4;
      float var6 = 0.0F;
      if (var5 > 0.0F) {
         if (var3 == var0) {
            var6 = (var1 - var2) / var5 % 6.0F;
         } else if (var3 == var1) {
            var6 = (var2 - var0) / var5 + 2.0F;
         } else {
            var6 = (var0 - var1) / var5 + 4.0F;
         }

         var6 /= 6.0F;
         if (var6 < 0.0F) {
            var6++;
         }
      }

      return new float[]{var6, var3 == 0 ? 0.0F : var5 / var3, var3 / 255.0F};
   }

   private static JsonElement get(String var0) {
      HashMap var1 = new HashMap();
      var1.put("User-Agent", "Kangetsu Lyrics (Minecraft client mod)");
      return Http.json(var0, var1);
   }

   private static String enc(String var0) {
      return Http.enc(var0);
   }

   public static enum Source {
      AUTO,
      SPOTIFY,
      SYSTEM,
      NEGUSIFY;
   }
}
