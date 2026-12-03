package com.kangetsulyrics;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.kangetsulyrics.gui.Draw;
import com.kangetsulyrics.gui.SpotifySetupScreen;
import com.kangetsulyrics.lyrics.LyricsDebug;
import com.kangetsulyrics.lyrics.LyricsService;
import com.kangetsulyrics.lyrics.NowPlaying;
import com.kangetsulyrics.lyrics.SpotifySource;
import com.kangetsulyrics.lyrics.SystemMediaSource;
import com.kangetsulyrics.setting.ActionSetting;
import com.kangetsulyrics.setting.BoolSetting;
import com.kangetsulyrics.setting.ColorSetting;
import com.kangetsulyrics.setting.ModeSetting;
import com.kangetsulyrics.setting.NumberSetting;
import com.kangetsulyrics.setting.RangeSetting;
import com.kangetsulyrics.setting.Setting;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;

public class LyricsSettings {
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
   public final List<Setting<?>> settings = new ArrayList<>();
   private boolean enabled = true;
   public final ModeSetting preset;
   public final ModeSetting source;
   public final ModeSetting follow;
   public final ModeSetting style;
   public final ModeSetting intensity;
   public final ModeSetting colorMode;
   public final ModeSetting cloudStyle;
   public final ModeSetting lyricFont;
   public final ModeSetting guiStyle;
   public final ModeSetting shaderMode;
   public final RangeSetting distance;
   public final NumberSetting size;
   public final NumberSetting offset;
   public final NumberSetting linger;
   public final NumberSetting maxWords;
   public final NumberSetting orbitSpeed;
   public final BoolSetting smoothFont;
   public final BoolSetting faceYou;
   public final BoolSetting floor;
   public final BoolSetting glow;
   public final BoolSetting chroma;
   public final BoolSetting sparkles;
   public final BoolSetting impact;
   public final BoolSetting cinematic;
   public final BoolSetting beatZoom;
   public final BoolSetting nextLine;
   public final BoolSetting titleCard;
   public final BoolSetting seeThrough;
   public final BoolSetting smartPlace;
   public final BoolSetting orbit;
   public final BoolSetting cloudDrift;
   public final BoolSetting cloudTint;
   public final BoolSetting battle;
   public final BoolSetting readable;
   public final BoolSetting topBar;
   public final BoolSetting beatPulse;
   public final BoolSetting albumRain;
   public final BoolSetting plainLyrics;
   public final BoolSetting keepUp;
   public final BoolSetting moveWith;
   public final NumberSetting moveSpeed;
   public final BoolSetting debug;
   public final ColorSetting color;
   public final ColorSetting color2;
   public final ModeSetting skyLyrics;
   public final NumberSetting skyLyricsSize;
   public final NumberSetting skyLyricsDistance;
   public final NumberSetting skyLyricsHeight;
   public final BoolSetting skyLyricsShadow;
   public final ModeSetting skyLyricsFont;
   public final BoolSetting skyOn;
   public final ModeSetting skyMode;
   public final BoolSetting skyOnlyPlaying;
   public final NumberSetting skyStrength;
   public final ModeSetting skyQuality;
   public final BoolSetting skyDims;
   public final NumberSetting skySpeed;
   public final ModeSetting skyColors;
   public final ColorSetting skyColor1;
   public final ColorSetting skyColor2;
   public final ColorSetting skyColor3;
   public final NumberSetting skyHue;
   public final NumberSetting skyVibrance;
   public final NumberSetting skyContrast;
   public final NumberSetting skyBrightness;
   public final NumberSetting skyBlacks;
   public static final int SCATTER = 0;
   public static final int AHEAD = 1;
   public static final int FOLLOW = 2;
   public static final int SKY = 3;
   public static final int CLOUDS = 4;
   public static final int AUTO = 5;
   public static final int DRIFT = 6;
   public static final int COLOR_ALBUM = 3;
   private Boolean lastPlain;
   private int appliedPreset = -1;
   private String presetSnapshot = "";

   private static File file() {
      return new File(KangetsuLyrics.configDir(), "kangetsulyrics.json");
   }

   private <T extends Setting<?>> T add(T var1) {
      this.settings.add(var1);
      return (T)var1;
   }

   public boolean isEnabled() {
      return this.enabled;
   }

   public void setEnabled(boolean var1) {
      if (var1 != this.enabled) {
         this.enabled = var1;
         if (var1) {
            this.onEnable();
         } else {
            this.onDisable();
         }
      }
   }

   public void load() {
      try {
         File var1 = file();
         if (!var1.exists()) {
            return;
         }

         JsonObject var2 = new JsonParser().parse(new String(Files.readAllBytes(var1.toPath()), StandardCharsets.UTF_8)).getAsJsonObject();
         if (var2.has("enabled")) {
            this.enabled = var2.get("enabled").getAsBoolean();
         }

         JsonObject var3 = var2.has("settings") ? var2.getAsJsonObject("settings") : new JsonObject();

         for (Setting var5 : this.settings) {
            var5.load(var3.get(var5.name));
         }

         if (!var3.has(this.lyricFont.name) && !this.smoothFont.on()) {
            this.lyricFont.set(3);
         }
      } catch (Exception var6) {
         KangetsuLyrics.LOG.warn("Couldn't read " + file(), var6);
      }
   }

   public void save() {
      try {
         JsonObject var1 = new JsonObject();
         var1.addProperty("enabled", this.enabled);
         JsonObject var2 = new JsonObject();

         for (Setting var4 : this.settings) {
            var2.add(var4.name, var4.save());
         }

         var1.add("settings", var2);
         File var6 = file();
         var6.getParentFile().mkdirs();
         Files.write(var6.toPath(), GSON.toJson(var1).getBytes(StandardCharsets.UTF_8));
      } catch (Exception var5) {
         KangetsuLyrics.LOG.warn("Couldn't save " + file(), var5);
      }
   }

   public LyricsSettings() {
      this.add(new ActionSetting("Demo", () -> LyricsService.INSTANCE.demoPlaying() ? "Stop demo song" : "Play demo song", () -> {
         LyricsService var1 = LyricsService.INSTANCE;
         if (var1.demoPlaying()) {
            var1.stopDemo();
         } else {
            if (!this.isEnabled()) {
               this.setEnabled(true);
            }

            var1.startDemo();
         }
      }));
      this.preset = this.add(new ModeSetting("Preset", 0, LyricsPresets.NAMES));
      this.source = this.add(new ModeSetting("Source", 0, "Auto", "Spotify login", "System player", "Negusify"));
      this.plainLyrics = this.add(new BoolSetting("Unsynced lyrics fallback", true));
      this.debug = this.add(new BoolSetting("Debug overlay", false));
      this.add(new ActionSetting("Copy debug", () -> "Copy debug info", () -> {
         String var0 = LyricsDebug.report();
         GuiScreen.setClipboardString(var0);
      }));
      this.style = this.add(new ModeSetting("Animation", 0, "Edit", "Karaoke", "Typewriter", "Wave", "Drop", "Glitch", "Rise", "Zoom"));
      this.intensity = this.add(new ModeSetting("Intensity", 1, "Chill", "Normal", "Hype"));
      this.lyricFont = this.add(new ModeSetting("Lyrics font", 0, Draw.LYRIC_FONTS));
      this.follow = this.add(
         new ModeSetting(
            "Placement", 0, "Scattered around you", "Straight ahead", "Follow view", "In the sky", "In the clouds", "Auto", "Around you, moving along"
         )
      );
      this.battle = this.add(new BoolSetting("Battle words when fighting", true));
      this.cloudStyle = this.add(new ModeSetting("Cloud style", 0, "Puffs", "Skywriting", "Carved"));
      this.cloudDrift = this.add(new BoolSetting("Drift with the clouds", true));
      this.cloudTint = this.add(new BoolSetting("Clouds follow time of day", true));
      this.smartPlace = this.add(new BoolSetting("Smart placement", true));
      this.keepUp = this.add(new BoolSetting("Keep up when running", true));
      this.moveWith = this.add(new BoolSetting("Move with you", false));
      this.moveSpeed = this.add(new NumberSetting("Move speed", 100.0, 0.0, 100.0, 5.0, "%"));
      this.orbit = this.add(new BoolSetting("Orbit you in F5 front view", true));
      this.orbitSpeed = this.add(new NumberSetting("Orbit speed", 100.0, 10.0, 500.0, 10.0, "%"));
      this.maxWords = this.add(new NumberSetting("Words per line", 5.0, 1.0, 20.0, 1.0, ""));
      this.floor = this.add(new BoolSetting("Words on the floor", true));
      this.linger = this.add(new NumberSetting("Lines stay for", 4.0, 0.0, 30.0, 0.5, "s"));
      this.faceYou = this.add(new BoolSetting("Turn to face you", true));
      this.distance = this.add(new RangeSetting("Distance", 3.0, 5.0, 1.0, 20.0, 0.5, " blocks"));
      this.size = this.add(new NumberSetting("Size", 100.0, 25.0, 500.0, 5.0, "%"));
      this.colorMode = this.add(new ModeSetting("Colour mode", 1, "Single", "Gradient", "Rainbow", "Album"));
      this.color = this.add(new ColorSetting("Colour", -9444394));
      this.color2 = this.add(new ColorSetting("Second colour", -3561729));
      this.glow = this.add(new BoolSetting("Glow", true));
      this.chroma = this.add(new BoolSetting("Chromatic split", true));
      this.sparkles = this.add(new BoolSetting("Sparkles", true));
      this.impact = this.add(new BoolSetting("Impact shake + flash", true));
      this.beatZoom = this.add(new BoolSetting("Beat zoom", true));
      this.beatPulse = this.add(new BoolSetting("Beat pulse", true));
      this.readable = this.add(new BoolSetting("Auto readability", true));
      this.albumRain = this.add(new BoolSetting("Album colour rain", true));
      this.shaderMode = this.add(new ModeSetting("Shader support", 0, "Auto", "Always", "Off"));
      // the sky animation: Negusify's flowing blurred cover (or your own colours) as the sky
      this.skyLyrics = this.add(new ModeSetting("Lyrics display", 0, "Popping in the world", "On the sky"));
      this.skyLyricsSize = this.add(new NumberSetting("Sky lyrics size", 100.0, 25.0, 300.0, 5.0, "%"));
      this.skyLyricsDistance = this.add(new NumberSetting("Sky lyrics distance", 60.0, 10.0, 120.0, 5.0, " blocks"));
      this.skyLyricsHeight = this.add(new NumberSetting("Sky lyrics height", 24.0, 0.0, 80.0, 1.0, "°"));
      this.skyLyricsShadow = this.add(new BoolSetting("Sky lyrics shadow", false));
      this.skyLyricsFont = this.add(new ModeSetting("Sky lyrics font", 0, "Montserrat", "Smooth", "Smooth bold", "Elegant", "Impact", "Pixel"));
      this.skyOn = this.add(new BoolSetting("Sky animation", true));
      this.skyMode = this.add(new ModeSetting("Sky view", 1, "Free", "Fixed"));
      this.skyOnlyPlaying = this.add(new BoolSetting("Sky only while playing", true));
      this.skyStrength = this.add(new NumberSetting("Sky strength", 100.0, 0.0, 100.0, 5.0, "%"));
      this.skyQuality = this.add(new ModeSetting("Sky quality", 1, "Low", "Normal", "High"));
      this.skyDims = this.add(new BoolSetting("Sky dims at night", true));
      this.skySpeed = this.add(new NumberSetting("Sky speed", 100.0, 0.0, 400.0, 10.0, "%"));
      this.skyColors = this.add(new ModeSetting("Sky colours", 0, "Cover art", "Custom", "Off"));
      this.skyColor1 = this.add(new ColorSetting("Sky colour 1", -9444394));
      this.skyColor2 = this.add(new ColorSetting("Sky colour 2", -3561729));
      this.skyColor3 = this.add(new ColorSetting("Sky colour 3", -7359233));
      this.skyHue = this.add(new NumberSetting("Sky hue", 0.0, -180.0, 180.0, 5.0, "°"));
      this.skyVibrance = this.add(new NumberSetting("Sky digital vibrance", 100.0, 0.0, 200.0, 5.0, "%"));
      this.skyContrast = this.add(new NumberSetting("Sky contrast", 100.0, 0.0, 200.0, 5.0, "%"));
      this.skyBrightness = this.add(new NumberSetting("Sky brightness", 100.0, 0.0, 200.0, 5.0, "%"));
      this.skyBlacks = this.add(new NumberSetting("Sky blacks", 100.0, 0.0, 200.0, 5.0, "%"));
      this.topBar = this.add(new BoolSetting("Karaoke bar", true));
      this.cinematic = this.add(new BoolSetting("Cinematic bars", true));
      this.nextLine = this.add(new BoolSetting("Show next line", true));
      this.titleCard = this.add(new BoolSetting("Song title intro", true));
      this.seeThrough = this.add(new BoolSetting("Show through walls", false));
      this.smoothFont = this.add(new BoolSetting("Smooth font", true));
      this.guiStyle = this.add(new ModeSetting("Settings style", 0, "Vanilla", "Glass"));
      this.offset = this.add(new NumberSetting("Timing offset", 0.0, -5000.0, 5000.0, 50.0, "ms"));
      this.add(new ActionSetting("Status", this::statusLine, () -> {}));
      this.add(new ActionSetting("Client ID", () -> LyricsService.INSTANCE.spotify.hasClientId() ? "Change Spotify app" : "Set up Spotify", () -> {
         Minecraft var0 = Minecraft.getMinecraft();
         var0.displayGuiScreen(new SpotifySetupScreen(var0.currentScreen));
      }));
      this.add(new ActionSetting("Login", () -> LyricsService.INSTANCE.spotify.loggedIn() ? "Log out of Spotify" : "Log in with Spotify", () -> {
         SpotifySource var0 = LyricsService.INSTANCE.spotify;
         if (var0.loggedIn()) {
            var0.logout();
         } else {
            var0.beginLogin();
         }
      }));
      this.add(new ActionSetting("Reset", () -> System.currentTimeMillis() < this.resetArmedUntil ? "Click again to reset" : "Reset all settings", () -> {
         if (System.currentTimeMillis() < this.resetArmedUntil) {
            this.resetArmedUntil = 0L;
            this.resetAll();
         } else {
            this.resetArmedUntil = System.currentTimeMillis() + 3000L;
         }
      }));
   }

   /** Set when "Reset all settings" is clicked once; a second click within three seconds resets. */
   private long resetArmedUntil;

   /** Every setting back to its default, except the menu style. Spotify login and app are kept (they aren't settings). */
   public void resetAll() {
      for (Setting var2 : this.settings) {
         if (var2 != this.guiStyle) {
            var2.reset();
         }
      }

      this.appliedPreset = this.preset.get();
      this.presetSnapshot = this.snapshot();
      this.save();
      if (this.isEnabled()) {
         LyricsService.INSTANCE.setSource(this.sourceMode());
      }

      // rebuild the open settings screen so every button and slider shows its new value
      net.minecraft.client.Minecraft var3 = net.minecraft.client.Minecraft.getMinecraft();
      if (var3.currentScreen instanceof com.kangetsulyrics.gui.LyricsScreen || var3.currentScreen instanceof com.kangetsulyrics.gui.GlassLyricsScreen) {
         var3.currentScreen.setWorldAndResolution(var3, var3.currentScreen.width, var3.currentScreen.height);
      }
   }

   public float intensityFactor() {
      switch (this.intensity.get()) {
         case 0:
            return 0.45F;
         case 2:
            return 1.7F;
         default:
            return 1.0F;
      }
   }

   private String statusLine() {
      LyricsService var1 = LyricsService.INSTANCE;
      NowPlaying var2 = var1.now();
      if (var2 != null) {
         return var2.title() + " · " + var1.lyricsStatus() + (var2.rate() != 1.0 ? String.format(java.util.Locale.ROOT, " · %.2fx", var2.rate()) : "");
      } else if (this.source.get() == 3) {
         return var1.negusify.status();
      } else if (this.source.get() == 2 && !SystemMediaSource.supported()) {
         return "System player needs Windows, macOS or Linux";
      } else {
         return this.source.get() == 2 ? var1.system.status() : var1.spotify.status();
      }
   }

   public LyricsService.Source sourceMode() {
      switch (this.source.get()) {
         case 1:
            return LyricsService.Source.SPOTIFY;
         case 2:
            return LyricsService.Source.SYSTEM;
         case 3:
            return LyricsService.Source.NEGUSIFY;
         default:
            return LyricsService.Source.AUTO;
      }
   }

   protected void onEnable() {
      LyricsService.INSTANCE.setSource(this.sourceMode());
      LyricsService.INSTANCE.start();
   }

   protected void onDisable() {
      LyricsService.INSTANCE.stop();
   }

   public void onTick(Minecraft var1) {
      LyricsService.INSTANCE.setSource(this.sourceMode());
      boolean var2 = this.plainLyrics.on();
      if (this.lastPlain != null && this.lastPlain != var2) {
         LyricsService.INSTANCE.refetch();
      }

      this.lastPlain = var2;
   }

   public List<Setting<?>> presetControlled() {
      return Arrays.asList(
         this.style,
         this.intensity,
         this.lyricFont,
         this.colorMode,
         this.color,
         this.color2,
         this.glow,
         this.chroma,
         this.sparkles,
         this.impact,
         this.beatZoom,
         this.cinematic
      );
   }

   private String snapshot() {
      StringBuilder var1 = new StringBuilder();

      for (Setting var3 : this.presetControlled()) {
         var1.append(var3.save()).append('|');
      }

      return var1.toString();
   }

   public boolean tickPreset() {
      int var1 = this.preset.get();
      if (this.appliedPreset == -1) {
         this.appliedPreset = var1;
         this.presetSnapshot = this.snapshot();
         return false;
      } else if (var1 != this.appliedPreset) {
         if (var1 != 0) {
            LyricsPresets.apply(this, var1);
         }

         this.appliedPreset = var1;
         this.presetSnapshot = this.snapshot();
         this.save();
         return true;
      } else if (var1 != 0 && !this.snapshot().equals(this.presetSnapshot)) {
         this.preset.set(0);
         this.appliedPreset = 0;
         this.presetSnapshot = this.snapshot();
         this.save();
         return true;
      } else {
         return false;
      }
   }
}
