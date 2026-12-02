package com.kangetsulyrics.lyrics;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.kangetsulyrics.KangetsuLyrics;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

public final class SystemMediaSource {
   private Process process;
   private Thread reader;
   private volatile NowPlaying latest;
   private volatile String status = "Not started";
   private long startedAt;
   private long retryAt;
   private int quickDeaths;
   private boolean gaveUp;
   private static final String OS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
   private static final boolean WINDOWS = OS.startsWith("windows");
   private static final boolean MAC = OS.contains("mac") || OS.contains("darwin");
   private static final boolean LINUX = !WINDOWS && !MAC && (OS.contains("linux") || OS.contains("bsd") || OS.contains("nux"));
   private Thread poller;
   private volatile boolean polling;
   private volatile int pollGen;
   private static final String MAC_SPOTIFY = String.join(
      "\n",
      "tell application \"Spotify\"",
      "if player state is stopped then return \"\"",
      "set t to current track",
      "return (name of t) & tab & (artist of t) & tab & (album of t) & tab & (duration of t) & tab & ((player position * 1000) as integer) & tab & (player state as string) & tab & (artwork url of t)",
      "end tell"
   );
   private static final String MAC_MUSIC = String.join(
      "\n",
      "tell application \"Music\"",
      "if player state is stopped then return \"\"",
      "set t to current track",
      "return (name of t) & tab & (artist of t) & tab & (album of t) & tab & (((duration of t) * 1000) as integer) & tab & ((player position * 1000) as integer) & tab & (player state as string) & tab & \"\"",
      "end tell"
   );

   public static boolean supported() {
      return WINDOWS || MAC || LINUX;
   }

   private synchronized void startPolling() {
      if (!this.polling) {
         this.polling = true;
         int var1 = ++this.pollGen;
         this.status = "Listening to system media";
         this.poller = new Thread(() -> {
            while (this.polling && var1 == this.pollGen) {
               try {
                  this.latest = MAC ? this.pollMac() : this.pollLinux();
                  if (this.latest != null) {
                     this.status = "Listening to " + this.latest.source();
                  } else if (!this.status.startsWith("Linux") && !this.status.startsWith("Mac")) {
                     this.status = "Nothing playing";
                  }
               } catch (Exception var4) {
                  KangetsuLyrics.LOG.debug("System media poll failed", var4);
               }

               try {
                  Thread.sleep(700L);
               } catch (InterruptedException var3) {
                  return;
               }
            }
         }, "Kangetsu system media");
         this.poller.setDaemon(true);
         this.poller.start();
      }
   }

   private static String run(String... var0) throws IOException {
      Process var1 = new ProcessBuilder(var0).redirectErrorStream(false).start();

      try {
         byte[] var2 = Http.readAll(var1.getInputStream());
         if (!var1.waitFor(2L, TimeUnit.SECONDS)) {
            var1.destroyForcibly();
            return null;
         } else {
            return var1.exitValue() != 0 ? null : new String(var2, StandardCharsets.UTF_8).trim();
         }
      } catch (InterruptedException var3) {
         var1.destroyForcibly();
         Thread.currentThread().interrupt();
         return null;
      }
   }

   private static long num(String var0) {
      try {
         return Math.round(Double.parseDouble(var0.trim().replace(',', '.')));
      } catch (Exception var2) {
         return 0L;
      }
   }

   private NowPlaying pollMac() throws IOException {
      String[][] var1 = new String[][]{{"Spotify", MAC_SPOTIFY, "Spotify app"}, {"Music", MAC_MUSIC, "Apple Music"}};
      NowPlaying var2 = null;

      for (String[] var6 : var1) {
         if (run("pgrep", "-x", var6[0]) != null) {
            String var7 = run("osascript", "-e", var6[1]);
            if (var7 != null && !var7.isEmpty()) {
               String[] var8 = var7.split("\t", -1);
               if (var8.length >= 6 && !var8[0].trim().isEmpty()) {
                  boolean var9 = var8[5].trim().equalsIgnoreCase("playing");
                  NowPlaying var10 = new NowPlaying(
                     var8[0], var8[1], var8[2], num(var8[3]), num(var8[4]), var9, System.nanoTime(), var6[2], var8.length > 6 ? var8[6].trim() : ""
                  );
                  if (var9) {
                     return var10;
                  }

                  if (var2 == null) {
                     var2 = var10;
                  }
               }
            }
         }
      }

      return var2;
   }

   private NowPlaying pollLinux() {
      String var1;
      try {
         var1 = run(
            "playerctl",
            "-p",
            "spotify,%any",
            "metadata",
            "--format",
            "{{status}}\t{{xesam:title}}\t{{xesam:artist}}\t{{xesam:album}}\t{{mpris:length}}\t{{position}}\t{{playerName}}\t{{mpris:artUrl}}"
         );
      } catch (IOException var5) {
         this.status = "Linux: install playerctl for the system player (e.g. sudo apt install playerctl)";
         return null;
      }

      if (this.status.startsWith("Linux")) {
         this.status = "Listening to system media";
      }

      if (var1 != null && !var1.isEmpty()) {
         String[] var2 = var1.split("\t", -1);
         if (var2.length >= 7 && !var2[1].trim().isEmpty() && !var2[0].equalsIgnoreCase("Stopped")) {
            boolean var3 = var2[0].equalsIgnoreCase("Playing");
            String var4 = var2[6].toLowerCase(Locale.ROOT).contains("spotify") ? "Spotify app" : "System";
            return new NowPlaying(
               var2[1], var2[2], var2[3], num(var2[4]) / 1000L, num(var2[5]) / 1000L, var3, System.nanoTime(), var4, var2.length > 7 ? var2[7].trim() : ""
            );
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   public String status() {
      return this.status;
   }

   public NowPlaying latest() {
      return this.latest;
   }

   public synchronized void start() {
      if (!MAC && !LINUX) {
         if (supported() && !this.gaveUp && (this.process == null || !this.process.isAlive())) {
            long var1 = System.currentTimeMillis();
            if (this.process != null) {
               if (var1 - this.startedAt < 15000L) {
                  this.quickDeaths++;
               } else {
                  this.quickDeaths = 0;
               }

               this.process = null;
               if (this.quickDeaths >= 3) {
                  this.gaveUp = true;
                  this.status = "System media helper keeps getting stopped (antivirus?). Use Spotify login instead";
                  KangetsuLyrics.LOG.warn("System media helper was stopped 3 times in a row; not starting it again this session");
                  return;
               }

               this.retryAt = var1 + 20000L * this.quickDeaths;
            }

            if (var1 >= this.retryAt) {
               try {
                  InputStream var3 = SystemMediaSource.class.getResourceAsStream("/kangetsulyrics/media.ps1");

                  label115: {
                     try {
                        if (var3 == null) {
                           this.status = "Helper script missing";
                           break label115;
                        }

                        String var4 = new String(Http.readAll(var3), StandardCharsets.UTF_8).replace("\r\n", "\n").replace("\n}\n", "\n}\n\n");
                        Process var5 = new ProcessBuilder("powershell.exe", "-NoLogo", "-NoProfile", "-NonInteractive", "-Command", "-")
                           .redirectErrorStream(true)
                           .start();
                        OutputStreamWriter var6 = new OutputStreamWriter(var5.getOutputStream(), StandardCharsets.UTF_8);

                        try {
                           var6.write(var4);
                           var6.write("\n\n");
                        } catch (Throwable var11) {
                           try {
                              var6.close();
                           } catch (Throwable var10) {
                              var11.addSuppressed(var10);
                           }

                           throw var11;
                        }

                        var6.close();
                        this.process = var5;
                        this.startedAt = var1;
                        this.status = "Listening to system media";
                        this.reader = new Thread(this::readLoop, "Kangetsu system media");
                        this.reader.setDaemon(true);
                        this.reader.start();
                     } catch (Throwable var12) {
                        if (var3 != null) {
                           try {
                              var3.close();
                           } catch (Throwable var9) {
                              var12.addSuppressed(var9);
                           }
                        }

                        throw var12;
                     }

                     if (var3 != null) {
                        var3.close();
                     }

                     return;
                  }

                  if (var3 != null) {
                     var3.close();
                  }
               } catch (Exception var13) {
                  this.status = "Couldn't start: " + var13.getMessage();
                  KangetsuLyrics.LOG.warn("System media helper failed", var13);
                  this.retryAt = var1 + 60000L;
               }
            }
         }
      } else {
         this.startPolling();
      }
   }

   public synchronized void stop() {
      this.polling = false;
      if (this.poller != null) {
         this.poller.interrupt();
      }

      this.poller = null;
      if (this.process != null) {
         this.process.destroy();
      }

      this.retryAt = 0L;
      this.quickDeaths = 0;
      this.process = null;
      this.latest = null;
   }

   private void readLoop() {
      Process var1 = this.process;
      if (var1 != null) {
         try {
            BufferedReader var2 = new BufferedReader(new InputStreamReader(var1.getInputStream(), StandardCharsets.UTF_8));

            String var3;
            try {
               while ((var3 = var2.readLine()) != null) {
                  var3 = var3.trim();
                  if (var3.startsWith("{")) {
                     try {
                        JsonObject var4 = new JsonParser().parse(var3).getAsJsonObject();
                        if (var4.has("title") && !var4.get("title").getAsString().trim().isEmpty()) {
                           boolean var5 = var4.get("playing").getAsBoolean();
                           long var6 = var4.get("pos").getAsLong();
                           if (var5 && var4.has("updated") && var4.get("updated").getAsLong() > 0L) {
                              var6 += Math.max(0L, var4.get("now").getAsLong() - var4.get("updated").getAsLong());
                           }

                           String var8 = var4.has("app") ? var4.get("app").getAsString() : "System";
                           this.latest = new NowPlaying(
                              var4.get("title").getAsString(),
                              var4.get("artist").getAsString(),
                              var4.get("album").getAsString(),
                              var4.get("dur").getAsLong(),
                              var6,
                              var5,
                              System.nanoTime(),
                              var8.toLowerCase(Locale.ROOT).contains("spotify") ? "Spotify app" : "System"
                           );
                           this.status = "Listening to " + this.latest.source();
                        } else {
                           this.latest = null;
                           this.status = "Nothing playing";
                        }
                     } catch (Exception var10) {
                     }
                  }
               }
            } catch (Throwable var11) {
               try {
                  var2.close();
               } catch (Throwable var9) {
                  var11.addSuppressed(var9);
               }

               throw var11;
            }

            var2.close();
         } catch (Exception var12) {
         }

         this.status = "System media helper stopped";
      }
   }
}
