package com.kangetsulyrics.gui;

public final class Txt {
   public final String text;
   public final int font;
   private float width = -1.0F;

   public Txt(String var1, int var2) {
      this.text = var1 == null ? "" : var1;
      this.font = var2;
   }

   public float width() {
      if (this.width < 0.0F) {
         this.width = Fonts.width(this.font, this.text);
      }

      return this.width;
   }

   public void draw(float var1, float var2, int var3, boolean var4) {
      Fonts.draw(this.font, this.text, var1, var2, var3, var4);
   }
}
