package com.kangetsulyrics.gui;

import com.kangetsulyrics.KangetsuLyrics;
import com.kangetsulyrics.LyricsSettings;
import com.kangetsulyrics.setting.ActionSetting;
import com.kangetsulyrics.setting.BoolSetting;
import com.kangetsulyrics.setting.ColorSetting;
import com.kangetsulyrics.setting.ModeSetting;
import com.kangetsulyrics.setting.NumberSetting;
import com.kangetsulyrics.setting.RangeSetting;
import com.kangetsulyrics.setting.Setting;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;

public class LyricsScreen extends GuiScreen {
   private static final int BW = 150;
   private static final int BH = 20;
   private static final int GAP = 10;
   private static final int ROW = 24;
   private final GuiScreen parent;
   private final LyricsScreen.Page page;
   private final List<Runnable> refresh = new ArrayList<>();
   /** the Reset button's label goes back from "Click again" on its own, so it is refreshed every frame */
   private Runnable resetLabel = () -> {};
   private int top;
   private int nextId;

   public LyricsScreen(GuiScreen var1) {
      this(var1, LyricsScreen.Page.MAIN);
   }

   public LyricsScreen(GuiScreen var1, LyricsScreen.Page var2) {
      this.parent = var1;
      this.page = var2;
   }

   private static LyricsSettings s() {
      return KangetsuLyrics.SETTINGS;
   }

   public boolean doesGuiPauseGame() {
      return false;
   }

   public void initGui() {
      this.refresh.clear();
      this.buttonList.clear();
      this.nextId = 0;
      LyricsSettings var1 = s();
      List var2;
      switch (this.page) {
         case ANIMATION:
            var2 = Arrays.asList(
               var1.style,
               var1.intensity,
               var1.lyricFont,
               var1.maxWords,
               var1.linger,
               var1.size,
               var1.offset,
               var1.beatPulse,
               var1.titleCard,
               var1.nextLine,
               var1.smoothFont
            );
            break;
         case PLACEMENT:
            var2 = Arrays.asList(
               var1.follow,
               var1.battle,
               var1.distance,
               var1.smartPlace,
               var1.keepUp,
               var1.moveWith,
               var1.moveSpeed,
               var1.faceYou,
               var1.floor,
               var1.seeThrough,
               var1.orbit,
               var1.orbitSpeed,
               var1.cloudStyle,
               var1.cloudDrift,
               var1.cloudTint
            );
            break;
         case EFFECTS:
            var2 = Arrays.asList(
               var1.colorMode,
               var1.color,
               var1.color2,
               var1.glow,
               var1.chroma,
               var1.sparkles,
               var1.impact,
               var1.beatZoom,
               var1.readable,
               var1.albumRain,
               var1.topBar,
               var1.cinematic,
               var1.shaderMode
            );
            break;
         case SPOTIFY:
            var2 = Arrays.asList(this.action("Client ID"), this.action("Login"), var1.source);
            break;
         case SKY:
            var2 = Arrays.asList(
               var1.skyLyrics,
               var1.skyLyricsSize,
               var1.skyLyricsDistance,
               var1.skyLyricsHeight,
               var1.skyLyricsShadow,
               var1.skyLyricsFont,
               var1.skyOn,
               var1.skyMode,
               var1.skyOnlyPlaying,
               var1.skyStrength,
               var1.skySpeed,
               var1.skyQuality,
               var1.skyDims,
               var1.skyColors,
               var1.skyColor1,
               var1.skyColor2,
               var1.skyColor3,
               var1.skyHue,
               var1.skyVibrance,
               var1.skyContrast,
               var1.skyBrightness,
               var1.skyBlacks
            );
            break;
         default:
            var2 = Arrays.asList(var1.preset, var1.source, var1.plainLyrics, var1.debug, this.action("Copy debug"));
      }

      int var3 = (var2.size() + 1) / 2 + (this.page == LyricsScreen.Page.MAIN ? 4 : 0);
      boolean var4 = this.page == LyricsScreen.Page.MAIN || this.page == LyricsScreen.Page.SPOTIFY;
      this.top = Math.max(var4 ? 46 : 32, Math.min(this.height / 6 + (var4 ? 10 : 0), this.height - 40 - var3 * 24 - 24));
      int var5 = this.width / 2 - 150 - 5;
      int var6 = this.width / 2 + 5;
      int var7 = 0;
      if (this.page == LyricsScreen.Page.MAIN) {
         LyricsScreen.Btn var8 = new LyricsScreen.Btn(this.nextId++, var5, this.top, 150, 20, "", () -> {
            var1.setEnabled(!var1.isEnabled());
            var1.save();
         });
         this.refresh.add(() -> var8.displayString = "Lyrics: " + (var1.isEnabled() ? "ON" : "OFF"));
         this.buttonList.add(var8);
         ActionSetting var9 = this.action("Demo");
         LyricsScreen.Btn var10 = new LyricsScreen.Btn(this.nextId++, var6, this.top, 150, 20, "", var9.action);
         this.refresh.add(() -> var10.displayString = var9.label.get());
         this.buttonList.add(var10);
         var7 = 2;
      }

      for (Setting var15 : (java.lang.Iterable<Setting>) var2) {
         int var17 = var7 % 2 == 0 ? var5 : var6;
         int var11 = this.top + var7 / 2 * 24;
         this.buttonList.add(this.widget(var15, var17, var11, 150));
         var7++;
      }

      if (this.page == LyricsScreen.Page.MAIN) {
         if (var7 % 2 == 1) {
            var7++;
         }

         int var13 = this.top + var7 / 2 * 24 + 8;
         this.buttonList.add(this.sub(LyricsScreen.Page.ANIMATION, "Animation...", var5, var13));
         this.buttonList.add(this.sub(LyricsScreen.Page.PLACEMENT, "Placement...", var6, var13));
         this.buttonList.add(this.sub(LyricsScreen.Page.EFFECTS, "Colours and effects...", var5, var13 + 24));
         this.buttonList.add(this.sub(LyricsScreen.Page.SPOTIFY, "Spotify...", var6, var13 + 24));
         this.buttonList.add(this.sub(LyricsScreen.Page.SKY, "Sky animation...", var5, var13 + 48));
      }

      this.buttonList.add(new LyricsScreen.Btn(this.nextId++, this.width / 2 - 155, this.height - 27, 100, 20, "Style: Glass", () -> {
         var1.guiStyle.set(1);
         var1.save();
         this.mc.displayGuiScreen(new GlassLyricsScreen(this.rootParent()));
      }));
      ActionSetting var18 = this.action("Reset");
      LyricsScreen.Btn var19 = new LyricsScreen.Btn(this.nextId++, this.width / 2 - 50, this.height - 27, 100, 20, "", var18.action);
      this.resetLabel = () -> var19.displayString = var18.label.get();
      this.refresh.add(this.resetLabel);
      this.buttonList.add(var19);
      this.buttonList.add(new LyricsScreen.Btn(this.nextId++, this.width / 2 + 55, this.height - 27, 100, 20, "Done", this::close));

      for (Runnable var16 : this.refresh) {
         var16.run();
      }
   }

   private GuiScreen rootParent() {
      GuiScreen var1 = this.parent;

      while (var1 instanceof LyricsScreen) {
         var1 = ((LyricsScreen)var1).parent;
      }

      return var1;
   }

   private ActionSetting action(String var1) {
      for (Setting var3 : s().settings) {
         if (var3 instanceof ActionSetting && var3.name.equals(var1)) {
            return (ActionSetting)var3;
         }
      }

      throw new IllegalArgumentException(var1);
   }

   private GuiButton sub(LyricsScreen.Page var1, String var2, int var3, int var4) {
      return new LyricsScreen.Btn(this.nextId++, var3, var4, 150, 20, var2, () -> this.mc.displayGuiScreen(new LyricsScreen(this, var1)));
   }

   private void changed() {
      s().tickPreset();
      s().save();

      for (Runnable var2 : this.refresh) {
         var2.run();
      }
   }

   private GuiButton widget(Setting<?> var1, int var2, int var3, int var4) {
      if (var1 instanceof NumberSetting) {
         LyricsScreen.Slider var7 = new LyricsScreen.Slider(this.nextId++, var2, var3, var4, 20, (NumberSetting)var1);
         this.refresh.add(var7::update);
         return var7;
      } else {
         Runnable var5 = () -> {
            if (var1 instanceof BoolSetting) {
               ((BoolSetting)var1).toggle();
            } else if (var1 instanceof ModeSetting) {
               ((ModeSetting)var1).cycle(1);
            } else if (var1 instanceof ColorSetting) {
               ((ColorSetting)var1).set(nextColor(((ColorSetting)var1).argb()));
            } else if (var1 instanceof ActionSetting) {
               ((ActionSetting)var1).action.run();
            }

            this.changed();
         };
         GuiButton var6 = var1 instanceof ColorSetting
            ? (GuiButton) new LyricsScreen.ColorBtn(this.nextId++, var2, var3, var4, 20, (ColorSetting)var1, var5)
            : new LyricsScreen.Btn(this.nextId++, var2, var3, var4, 20, "", var5);
         this.refresh.add(() -> var6.displayString = label(var1));
         return (GuiButton)var6;
      }
   }

   private static int nextColor(int var0) {
      int[] var1 = ColorSetting.PRESETS;

      for (int var2 = 0; var2 < var1.length; var2++) {
         if (var1[var2] == var0) {
            return var1[(var2 + 1) % var1.length];
         }
      }

      return var1[0];
   }

   private static String label(Setting<?> var0) {
      if (var0 instanceof BoolSetting) {
         return var0.name + ": " + (((BoolSetting)var0).on() ? "ON" : "OFF");
      } else if (var0 instanceof ModeSetting) {
         return var0.name + ": " + ((ModeSetting)var0).current();
      } else if (var0 instanceof ColorSetting) {
         return var0.name + ":";
      } else {
         return var0 instanceof ActionSetting ? ((ActionSetting)var0).label.get() : var0.name;
      }
   }

   protected void actionPerformed(GuiButton var1) {
      if (var1 instanceof LyricsScreen.Btn) {
         ((LyricsScreen.Btn)var1).press.run();

         for (Runnable var3 : this.refresh) {
            var3.run();
         }
      }
   }

   public void drawScreen(int var1, int var2, float var3) {
      this.resetLabel.run();
      for (Runnable var5 : this.refresh) {
         var5.run();
      }

      this.drawDefaultBackground();
      super.drawScreen(var1, var2, var3);
      this.drawCenteredString(this.fontRendererObj, this.page.title, this.width / 2, 15, 16777215);
      if (this.page == LyricsScreen.Page.MAIN || this.page == LyricsScreen.Page.SPOTIFY) {
         String var6 = Draw.trim(this.action("Status").label.get(), this.width - 40);
         Draw.textCentered(var6, this.width / 2.0F, this.top - 13, -6250336, 1.0F, false);
      }

      if (this.page == LyricsScreen.Page.PLACEMENT) {
         String var7;
         switch (s().follow.get()) {
            case 3:
               var7 = "In the sky: lines float high in front of you with depth and glow";
               break;
            case 4:
               var7 = "In the clouds: words form out of cloud puffs at cloud height";
               break;
            case 5:
               var7 = "Auto: battle when fighting, sky or clouds outside, calm indoors";
               break;
            case 6:
               var7 = "Around you, moving along: scattered spots that travel and turn with you";
               break;
            default:
               var7 = "Orbit: press F5 twice to look at yourself";
         }

         Draw.textCentered(var7, this.width / 2.0F, this.height - 42, -8355712, 1.0F, false);
      }

      Draw.resetColor();
   }

   protected void keyTyped(char var1, int var2) {
      if (var2 == 1) {
         this.close();
      } else {
         super.keyTyped(var1, var2);
      }
   }

   private void close() {
      s().save();
      this.mc.displayGuiScreen(this.parent);
   }

   private static class Btn extends GuiButton {
      final Runnable press;

      Btn(int var1, int var2, int var3, int var4, int var5, String var6, Runnable var7) {
         super(var1, var2, var3, var4, var5, var6);
         this.press = var7;
      }
   }

   private static class ColorBtn extends LyricsScreen.Btn {
      final ColorSetting setting;

      ColorBtn(int var1, int var2, int var3, int var4, int var5, ColorSetting var6, Runnable var7) {
         super(var1, var2, var3, var4, var5, "", var7);
         this.setting = var6;
      }

      public void drawButton(Minecraft var1, int var2, int var3) {
         super.drawButton(var1, var2, var3);
         if (this.visible) {
            int var4 = var1.fontRenderer.getStringWidth(this.displayString);
            int var5 = this.xPosition + (this.width + var4) / 2 + 4;
            int var6 = this.yPosition + (this.height - 8) / 2;
            Gui.drawRect(var5 - 1, var6 - 1, var5 + 19, var6 + 9, -16777216);
            Gui.drawRect(var5, var6, var5 + 18, var6 + 8, this.setting.argb() | 0xFF000000);
         }
      }
   }

   public static enum Page {
      MAIN("観月 Lyrics"),
      ANIMATION("Animation"),
      PLACEMENT("Placement"),
      EFFECTS("Colours and effects"),
      SPOTIFY("Spotify"),
      SKY("Sky animation");

      final String title;

      private Page(String nullxx) {
         this.title = nullxx;
      }
   }

   private class Slider extends GuiButton {
      final NumberSetting setting;
      boolean dragging;

      Slider(int nullx, int nullxx, int nullxxx, int nullxxxx, int nullxxxxx, NumberSetting nullxxxxxx) {
         super(nullx, nullxx, nullxxx, nullxxxx, nullxxxxx, "");
         this.setting = nullxxxxxx;
         this.update();
      }

      void update() {
         this.displayString = this.setting.name + ": " + this.setting.display();
      }

      public int getHoverState(boolean var1) {
         return 0;
      }

      private void set(int var1) {
         this.setting.setFraction((double)(var1 - (this.xPosition + 4)) / (this.width - 8));
         LyricsScreen.s().tickPreset();
         this.update();
      }

      protected void mouseDragged(Minecraft var1, int var2, int var3) {
         if (this.visible) {
            if (this.dragging) {
               this.set(var2);
            }

            Draw.resetColor();
            int var4 = this.xPosition + Math.round(this.setting.fraction() * (this.width - 8));
            this.drawTexturedModalRect(var4, this.yPosition, 0, 66, 4, 20);
            this.drawTexturedModalRect(var4 + 4, this.yPosition, 196, 66, 4, 20);
            if (this.setting instanceof RangeSetting) {
               int var5 = this.xPosition + Math.round(((RangeSetting)this.setting).hiFraction() * (this.width - 8));
               this.drawTexturedModalRect(var5, this.yPosition, 0, 66, 4, 20);
               this.drawTexturedModalRect(var5 + 4, this.yPosition, 196, 66, 4, 20);
            }
         }
      }

      public boolean mousePressed(Minecraft var1, int var2, int var3) {
         if (super.mousePressed(var1, var2, var3)) {
            if (this.setting instanceof RangeSetting) {
               ((RangeSetting)this.setting).pickHandle((double)(var2 - (this.xPosition + 4)) / (this.width - 8));
            }

            this.set(var2);
            this.dragging = true;
            return true;
         } else {
            return false;
         }
      }

      public void mouseReleased(int var1, int var2) {
         if (this.dragging) {
            LyricsScreen.s().save();
         }

         this.dragging = false;
      }
   }
}
