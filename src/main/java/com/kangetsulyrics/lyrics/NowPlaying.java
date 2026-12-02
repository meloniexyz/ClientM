package com.kangetsulyrics.lyrics;

public final class NowPlaying {
   private final String title;
   private final String artist;
   private final String album;
   private final String source;
   private final String artUrl;
   private final long durationMs;
   private final long progressMs;
   private final long sampledAtNanos;
   private final boolean playing;
   /** playback speed: 1 normal, below 1 slowed down, above 1 sped up */
   private final double rate;

   public NowPlaying(String var1, String var2, String var3, long var4, long var6, boolean var8, long var9, String var11, String var12) {
      this(var1, var2, var3, var4, var6, var8, var9, var11, var12, 1.0);
   }

   public NowPlaying(String var1, String var2, String var3, long var4, long var6, boolean var8, long var9, String var11, String var12, double rate) {
      this.rate = rate > 0.0 ? rate : 1.0;
      this.title = var1 == null ? "" : var1;
      this.artist = var2 == null ? "" : var2;
      this.album = var3 == null ? "" : var3;
      this.durationMs = var4;
      this.progressMs = var6;
      this.playing = var8;
      this.sampledAtNanos = var9;
      this.source = var11 == null ? "" : var11;
      this.artUrl = var12 == null ? "" : var12;
   }

   public NowPlaying(String var1, String var2, String var3, long var4, long var6, boolean var8, long var9, String var11) {
      this(var1, var2, var3, var4, var6, var8, var9, var11, "");
   }

   public String title() {
      return this.title;
   }

   public String artist() {
      return this.artist;
   }

   public String album() {
      return this.album;
   }

   public long durationMs() {
      return this.durationMs;
   }

   public long progressMs() {
      return this.progressMs;
   }

   public boolean playing() {
      return this.playing;
   }

   public double rate() {
      return this.rate;
   }

   public String source() {
      return this.source;
   }

   public String artUrl() {
      return this.artUrl;
   }

   public long positionMs() {
      if (!this.playing) {
         return this.progressMs;
      } else {
         long var1 = (long)((System.nanoTime() - this.sampledAtNanos) / 1000000L * this.rate);
         return Math.min(this.durationMs > 0L ? this.durationMs : Long.MAX_VALUE, this.progressMs + var1);
      }
   }

   public String key() {
      return (this.artist + " - " + this.title).toLowerCase();
   }
}
