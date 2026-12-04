package com.kangetsulyrics;

import com.kangetsulyrics.gui.Draw;
import com.kangetsulyrics.gui.GlassLyricsScreen;
import com.kangetsulyrics.gui.LyricsScreen;
import com.kangetsulyrics.lyrics.HudLyrics;
import com.kangetsulyrics.lyrics.LyricsHud;
import com.kangetsulyrics.lyrics.LyricsRain;
import com.kangetsulyrics.lyrics.LyricsRenderer;
import com.kangetsulyrics.lyrics.LyricsService;
import java.awt.Desktop;
import java.awt.Desktop.Action;
import java.io.File;
import java.net.URI;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.client.event.FOVUpdateEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent.ElementType;
import net.minecraftforge.client.event.RenderGameOverlayEvent.Pre;
import net.minecraftforge.common.MinecraftForge;
import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.Mod.EventHandler;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent.ClientTickEvent;
import cpw.mods.fml.common.gameevent.TickEvent.Phase;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.Sys;

@Mod(
   modid = "kangetsulyrics",
   name = "Kangetsu Lyrics",
   //#if MC189
   //$$ version = "1.3.0+1.8.9",
   //$$ acceptedMinecraftVersions = "[1.8.9]",
   //$$ clientSideOnly = true,
   //#else
   version = "1.3.0+1.7.10",
   acceptedMinecraftVersions = "[1.7.10]",
   //#endif
   acceptableRemoteVersions = "*"
)
public class KangetsuLyrics {
   public static final String ID = "kangetsulyrics";
   public static final String VERSION = "1.3.0+1.7.10";
   public static final String NAME = "観月 Lyrics";
   public static final String ASCII_NAME = "Kangetsu Lyrics";
   public static final Logger LOG = LogManager.getLogger("Kangetsu Lyrics");
   public static LyricsSettings SETTINGS;
   public static KeyBinding OPEN_KEY;
   private static File configDir = new File("config");

   public static File configDir() {
      return configDir;
   }

   @EventHandler
   public void preInit(FMLPreInitializationEvent var1) {
      if (var1.getModConfigurationDirectory() != null) {
         configDir = var1.getModConfigurationDirectory();
      }
   }

   @EventHandler
   public void init(FMLInitializationEvent var1) {
      SETTINGS = new LyricsSettings();
      SETTINGS.load();
      // no key of its own: the settings live in ClientM's Right Shift menu (Visual → Kangetsu Lyrics)
      MinecraftForge.EVENT_BUS.register(this);
      cpw.mods.fml.common.FMLCommonHandler.instance().bus().register(this);
      if (SETTINGS.isEnabled()) {
         LyricsService.INSTANCE.setSource(SETTINGS.sourceMode());
         LyricsService.INSTANCE.start();
      }

      Runtime.getRuntime().addShutdownHook(new Thread(() -> {
         LyricsService.INSTANCE.stop();
         SETTINGS.save();
      }, "Kangetsu Lyrics shutdown"));
      LOG.info("{} {} loaded", new Object[]{"Kangetsu Lyrics", "1.3.0+1.7.10"});
   }

   public static GuiScreen settingsScreen(GuiScreen var0) {
      return (GuiScreen)(SETTINGS.guiStyle.get() == 1 ? new GlassLyricsScreen(var0) : new LyricsScreen(var0));
   }

   @SubscribeEvent
   public void onTick(ClientTickEvent var1) {
      if (var1.phase == Phase.END) {
         Minecraft var2 = Minecraft.getMinecraft();


         // switched off, the mod does no work at all: the menus check presets themselves when something changes
         if (SETTINGS.isEnabled()) {
            SETTINGS.tickPreset();
            SETTINGS.onTick(var2);
            LyricsRenderer.tick(var2);
         }

         LyricsRain.tick(var2);
      }
   }

   @SubscribeEvent
   public void onRenderWorld(RenderWorldLastEvent var1) {
      if (SETTINGS == null || !SETTINGS.isEnabled()) {
         return;
      }

      // with "Lyrics display: On the sky" the lyrics are drawn as Negusify's lyrics view on the sky instead
      if (!com.kangetsulyrics.render.SkyRenderer.lyricsOnSky(SETTINGS)) {
         LyricsRenderer.render(var1.partialTicks);
      }
   }

   /** the first HUD failure is logged as a warning so it shows up without debug logging */
   private static boolean hudFailLogged;

   @SubscribeEvent
   public void onOverlay(Pre var1) {
      if (var1.type == ElementType.ALL && SETTINGS != null && SETTINGS.isEnabled()) {

         int var2 = var1.resolution.getScaledWidth();
         int var3 = var1.resolution.getScaledHeight();

         try {
            HudLyrics.render(var2, var3);
            LyricsHud.render(var2, var3);
         } catch (Throwable var5) {
            if (!hudFailLogged) {
               hudFailLogged = true;
               LOG.warn("Lyrics HUD failed", var5);
            } else {
               LOG.debug("Lyrics HUD failed", var5);
            }
         }

         Draw.resetColor();
      }
   }

   @SubscribeEvent
   public void onFov(FOVUpdateEvent var1) {
      var1.newfov = var1.newfov * LyricsRenderer.fovKick();
   }

   public static void openUrl(String var0) {
      try {
         if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Action.BROWSE)) {
            Desktop.getDesktop().browse(new URI(var0));
            return;
         }
      } catch (Throwable var4) {
      }

      try {
         Sys.openURL(var0);
      } catch (Throwable var3) {
         try {
            String var1 = System.getProperty("os.name", "").toLowerCase();
            if (var1.contains("win")) {
               new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", var0).start();
            } else if (var1.contains("mac")) {
               new ProcessBuilder("open", var0).start();
            } else {
               new ProcessBuilder("xdg-open", var0).start();
            }
         } catch (Throwable var2) {
            LOG.warn("Couldn't open " + var0, var2);
         }
      }
   }
}
