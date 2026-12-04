package com.kangetsulyrics.gui;

import com.kangetsulyrics.lyrics.LyricsService;
import com.kangetsulyrics.lyrics.SpotifySource;
import java.io.IOException;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import org.lwjgl.input.Keyboard;

public class SpotifySetupScreen extends GuiScreen {
   private final GuiScreen parent;
   private GuiTextField box;

   public SpotifySetupScreen(GuiScreen var1) {
      this.parent = var1;
   }

   public void initGui() {
      Keyboard.enableRepeatEvents(true);
      int var1 = Math.min(300, this.width - 40);
      int var2 = (this.width - var1) / 2;
      int var3 = this.height / 2 + 10;
      String var4 = this.box == null ? "" : this.box.getText();
      //#if MC189
      //$$ this.box = new GuiTextField(0, this.fontRendererObj, var2, var3, var1, 20);
      //#else
      this.box = new GuiTextField(this.fontRendererObj, var2, var3, var1, 20);
      //#endif
      this.box.setMaxStringLength(64);
      this.box.setText(var4);
      this.box.setFocused(true);
      this.buttonList.clear();
      this.buttonList.add(new GuiButton(1, var2, var3 + 28, var1 / 2 - 2, 20, "Save and log in"));
      this.buttonList.add(new GuiButton(2, var2 + var1 / 2 + 2, var3 + 28, var1 / 2 - 2, 20, "Cancel"));
   }

   protected void actionPerformed(GuiButton var1) {
      if (var1.id == 1) {
         SpotifySource var2 = LyricsService.INSTANCE.spotify;
         var2.setClientId(this.box.getText());
         if (var2.hasClientId()) {
            var2.beginLogin();
         }

         this.close();
      } else if (var1.id == 2) {
         this.close();
      }
   }

   public void updateScreen() {
      this.box.updateCursorCounter();
   }

   protected void keyTyped(char var1, int var2) {
      if (var2 == 1) {
         this.close();
      } else {
         this.box.textboxKeyTyped(var1, var2);
      }
   }

   protected void mouseClicked(int var1, int var2, int var3) {
      super.mouseClicked(var1, var2, var3);
      this.box.mouseClicked(var1, var2, var3);
   }

   public void drawScreen(int var1, int var2, float var3) {
      this.drawDefaultBackground();
      int var4 = this.width / 2;
      int var5 = this.height / 2 - 92;
      Draw.textCentered("Connect Spotify", var4, var5, -1, 2.0F, true);
      String[] var6 = new String[]{
         "1. Open developer.spotify.com/dashboard and create an app (free).",
         "2. Add this Redirect URI:  http://127.0.0.1:19542/callback",
         "3. Tick \"Web API\", save, then copy the app's Client ID.",
         "4. Paste it below. Your browser opens to approve the login.",
         "No password or secret is stored, only a login token on your PC."
      };

      for (int var7 = 0; var7 < var6.length; var7++) {
         Draw.textCentered(var6[var7], var4, var5 + 26 + var7 * 12, var7 == 4 ? -6645085 : -2698274, 1.0F, false);
      }

      this.box.drawTextBox();
      if (this.box.getText().isEmpty() && !this.box.isFocused()) {
         this.fontRendererObj.drawStringWithShadow("Paste your Client ID here", this.box.xPosition + 4, this.box.yPosition + 6, -9408400);
      } else if (this.box.getText().isEmpty()) {
         this.fontRendererObj.drawString("Paste your Client ID here", this.box.xPosition + 4, this.box.yPosition + 6, -9408400);
      }

      super.drawScreen(var1, var2, var3);
   }

   public void onGuiClosed() {
      Keyboard.enableRepeatEvents(false);
   }

   private void close() {
      this.mc.displayGuiScreen(this.parent);
   }
}
