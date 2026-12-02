package com.kangetsulyrics.lyrics;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.kangetsulyrics.KangetsuLyrics;
import com.sun.net.httpserver.HttpServer;
import java.io.File;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;

public final class SpotifySource {
   public static final int PORT = 19542;
   public static final String REDIRECT = "http://127.0.0.1:19542/callback";
   private static final String SCOPES = "user-read-currently-playing user-read-playback-state";
   private String clientId = "";
   private String refreshToken = "";
   private String accessToken = "";
   private long accessExpiresAt;
   private volatile String status = "Not connected";
   private HttpServer server;
   private String verifier;

   private static File file() {
      return new File(KangetsuLyrics.configDir(), "kangetsulyrics-spotify.json");
   }

   public SpotifySource() {
      this.load();
   }

   public String status() {
      return this.status;
   }

   public boolean hasClientId() {
      return !this.clientId.trim().isEmpty();
   }

   public boolean loggedIn() {
      return !this.refreshToken.trim().isEmpty();
   }

   public void setClientId(String var1) {
      this.clientId = var1.trim();
      this.save();
      this.status = this.hasClientId() ? "Client ID saved, now log in" : "Paste a Client ID first";
   }

   public void logout() {
      this.refreshToken = "";
      this.accessToken = "";
      this.save();
      this.status = "Logged out";
   }

   public synchronized void beginLogin() {
      if (!this.hasClientId()) {
         this.status = "Paste your Spotify Client ID first";
      } else {
         try {
            if (this.server != null) {
               this.server.stop(0);
            }

            this.verifier = randomString(64);
            String var1 = base64Url(MessageDigest.getInstance("SHA-256").digest(this.verifier.getBytes(StandardCharsets.US_ASCII)));
            this.server = HttpServer.create(new InetSocketAddress("127.0.0.1", 19542), 0);
            this.server
               .createContext(
                  "/callback",
                  var1x -> {
                     String var2x = var1x.getRequestURI().getRawQuery();
                     String var3x = param(var2x, "code");
                     String var4 = param(var2x, "error");
                     boolean var5 = var3x != null && this.exchange(var3x);
                     String var6 = "<html><body style='font-family:sans-serif;background:#111;color:#eee;text-align:center;padding-top:80px'>"
                        + (
                           var5
                              ? "<h2>Connected to Spotify</h2><p>You can close this tab and go back to Minecraft.</p>"
                              : "<h2>Couldn't connect</h2><p>" + (var4 == null ? "Try logging in again from the client." : var4) + "</p>"
                        )
                        + "</body></html>";
                     byte[] var7 = var6.getBytes(StandardCharsets.UTF_8);
                     var1x.getResponseHeaders().add("Content-Type", "text/html; charset=utf-8");
                     var1x.sendResponseHeaders(200, var7.length);
                     OutputStream var8 = var1x.getResponseBody();

                     try {
                        var8.write(var7);
                     } catch (Throwable var12) {
                        if (var8 != null) {
                           try {
                              var8.close();
                           } catch (Throwable var11) {
                              var12.addSuppressed(var11);
                           }
                        }

                        throw var12;
                     }

                     if (var8 != null) {
                        var8.close();
                     }

                     Thread var13 = new Thread(() -> {
                        try {
                           Thread.sleep(500L);
                        } catch (InterruptedException var4x) {
                        }

                        synchronized (this) {
                           if (this.server != null) {
                              this.server.stop(0);
                           }

                           this.server = null;
                        }
                     }, "Kangetsu Spotify login");
                     var13.setDaemon(true);
                     var13.start();
                  }
               );
            this.server.start();
            String var2 = "https://accounts.spotify.com/authorize?response_type=code&client_id="
               + enc(this.clientId)
               + "&scope="
               + enc("user-read-currently-playing user-read-playback-state")
               + "&redirect_uri="
               + enc("http://127.0.0.1:19542/callback")
               + "&code_challenge_method=S256&code_challenge="
               + var1;
            KangetsuLyrics.openUrl(var2);
            this.status = "Finish logging in in your browser";
         } catch (Exception var3) {
            this.status = "Login failed: " + var3.getMessage();
            KangetsuLyrics.LOG.warn("Spotify login failed", var3);
         }
      }
   }

   private boolean exchange(String var1) {
      JsonObject var2 = this.tokenRequest(
         "grant_type=authorization_code&code="
            + enc(var1)
            + "&redirect_uri="
            + enc("http://127.0.0.1:19542/callback")
            + "&client_id="
            + enc(this.clientId)
            + "&code_verifier="
            + enc(this.verifier)
      );
      if (var2 != null && var2.has("access_token")) {
         this.apply(var2);
         this.status = "Connected";
         return true;
      } else {
         this.status = "Spotify refused the login";
         return false;
      }
   }

   private boolean refresh() {
      if (!this.loggedIn()) {
         return false;
      } else {
         JsonObject var1 = this.tokenRequest("grant_type=refresh_token&refresh_token=" + enc(this.refreshToken) + "&client_id=" + enc(this.clientId));
         if (var1 != null && var1.has("access_token")) {
            this.apply(var1);
            return true;
         } else {
            this.status = "Session expired, log in again";
            return false;
         }
      }
   }

   private void apply(JsonObject var1) {
      this.accessToken = var1.get("access_token").getAsString();
      this.accessExpiresAt = System.currentTimeMillis() + var1.get("expires_in").getAsLong() * 1000L - 30000L;
      if (var1.has("refresh_token")) {
         this.refreshToken = var1.get("refresh_token").getAsString();
      }

      this.save();
   }

   private JsonObject tokenRequest(String var1) {
      try {
         HashMap var2 = new HashMap();
         var2.put("Content-Type", "application/x-www-form-urlencoded");
         Http.Response var3 = Http.request("POST", "https://accounts.spotify.com/api/token", var2, var1, 8000);
         return new JsonParser().parse(var3.text()).getAsJsonObject();
      } catch (Exception var4) {
         KangetsuLyrics.LOG.debug("Spotify token request failed", var4);
         return null;
      }
   }

   public NowPlaying poll() {
      if (!this.loggedIn()) {
         return null;
      } else if (System.currentTimeMillis() > this.accessExpiresAt && !this.refresh()) {
         return null;
      } else {
         try {
            HashMap var1 = new HashMap();
            var1.put("Authorization", "Bearer " + this.accessToken);
            long var2 = System.nanoTime();
            Http.Response var4 = Http.get("https://api.spotify.com/v1/me/player/currently-playing", var1, 6000);
            if (var4.code == 401) {
               this.accessExpiresAt = 0L;
               return null;
            } else if (var4.code != 204 && !var4.text().trim().isEmpty()) {
               JsonObject var5 = new JsonParser().parse(var4.text()).getAsJsonObject();
               if (var5.has("item") && !var5.get("item").isJsonNull()) {
                  JsonObject var6 = var5.getAsJsonObject("item");
                  StringBuilder var7 = new StringBuilder();
                  if (var6.has("artists")) {
                     JsonArray var8 = var6.getAsJsonArray("artists");

                     for (int var9 = 0; var9 < var8.size(); var9++) {
                        if (var9 > 0) {
                           var7.append(", ");
                        }

                        var7.append(var8.get(var9).getAsJsonObject().get("name").getAsString());
                     }
                  }

                  String var14 = var6.has("album") ? var6.getAsJsonObject("album").get("name").getAsString() : "";
                  String var15 = "";

                  try {
                     JsonArray var10 = var6.getAsJsonObject("album").getAsJsonArray("images");
                     if (var10 != null && var10.size() > 0) {
                        var15 = var10.get(var10.size() - 1).getAsJsonObject().get("url").getAsString();
                     }
                  } catch (Exception var12) {
                  }

                  this.status = "Connected";
                  long var16 = var2 + (System.nanoTime() - var2) / 2L;
                  return new NowPlaying(
                     var6.get("name").getAsString(),
                     var7.toString(),
                     var14,
                     var6.get("duration_ms").getAsLong(),
                     var5.get("progress_ms").getAsLong(),
                     var5.get("is_playing").getAsBoolean(),
                     var16,
                     "Spotify",
                     var15
                  );
               } else {
                  return null;
               }
            } else {
               this.status = "Connected · nothing playing";
               return null;
            }
         } catch (Exception var13) {
            this.status = "Can't reach Spotify";
            return null;
         }
      }
   }

   private void load() {
      try {
         File var1 = file();
         if (!var1.exists()) {
            return;
         }

         JsonObject var2 = new JsonParser().parse(new String(Files.readAllBytes(var1.toPath()), StandardCharsets.UTF_8)).getAsJsonObject();
         this.clientId = var2.has("clientId") ? var2.get("clientId").getAsString() : "";
         this.refreshToken = var2.has("refreshToken") ? var2.get("refreshToken").getAsString() : "";
         if (this.loggedIn()) {
            this.status = "Connected";
         }
      } catch (Exception var3) {
         KangetsuLyrics.LOG.warn("Couldn't read Spotify settings", var3);
      }
   }

   private void save() {
      try {
         JsonObject var1 = new JsonObject();
         var1.addProperty("clientId", this.clientId);
         var1.addProperty("refreshToken", this.refreshToken);
         File var2 = file();
         var2.getParentFile().mkdirs();
         Files.write(var2.toPath(), var1.toString().getBytes(StandardCharsets.UTF_8));
      } catch (Exception var3) {
         KangetsuLyrics.LOG.warn("Couldn't save Spotify settings", var3);
      }
   }

   private static String enc(String var0) {
      return Http.enc(var0);
   }

   private static String param(String var0, String var1) {
      if (var0 == null) {
         return null;
      } else {
         for (String var5 : var0.split("&")) {
            int var6 = var5.indexOf(61);
            if (var6 > 0 && var5.substring(0, var6).equals(var1)) {
               return decode(var5.substring(var6 + 1));
            }
         }

         return null;
      }
   }

   private static String decode(String var0) {
      try {
         return URLDecoder.decode(var0, "UTF-8");
      } catch (Exception var2) {
         return var0;
      }
   }

   private static String randomString(int var0) {
      String var1 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~";
      SecureRandom var2 = new SecureRandom();
      StringBuilder var3 = new StringBuilder();

      for (int var4 = 0; var4 < var0; var4++) {
         var3.append(var1.charAt(var2.nextInt(var1.length())));
      }

      return var3.toString();
   }

   private static String base64Url(byte[] var0) {
      return Base64.getUrlEncoder().withoutPadding().encodeToString(var0);
   }
}
