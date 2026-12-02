package com.kangetsulyrics.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

public class NumberSetting extends Setting<Double> {
   public final double min;
   public final double max;
   public final double step;
   public final String unit;

   public NumberSetting(String var1, double var2, double var4, double var6, double var8, String var10) {
      super(var1, var2);
      this.min = var4;
      this.max = var6;
      this.step = var8;
      this.unit = var10;
   }

   public float f() {
      return this.value.floatValue();
   }

   public int i() {
      return (int)Math.round(this.value);
   }

   public float fraction() {
      return (float)((this.value - this.min) / (this.max - this.min));
   }

   public void setFraction(double var1) {
      double var3 = this.min + Math.max(0.0, Math.min(1.0, var1)) * (this.max - this.min);
      double var5 = Math.round(var3 / this.step) * this.step;
      this.value = Math.max(this.min, Math.min(this.max, Math.round(var5 * 1000.0) / 1000.0));
   }

   public String display() {
      String var1 = this.step < 1.0 ? String.format("%.1f", this.value) : String.valueOf(Math.round(this.value));
      return var1 + this.unit;
   }

   @Override
   public JsonElement save() {
      return new JsonPrimitive(this.value);
   }

   @Override
   public void load(JsonElement var1) {
      if (var1 != null && var1.isJsonPrimitive()) {
         this.value = Math.max(this.min, Math.min(this.max, var1.getAsDouble()));
      }
   }
}
