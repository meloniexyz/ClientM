package com.kangetsulyrics.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Random;

/** A NumberSetting with two handles: {@link #get()} is the low end, {@link #hi()} the high end. */
public class RangeSetting extends NumberSetting {
   private double hi;
   private final double defaultHi;
   /** Which handle the last {@link #pickHandle} chose, so a drag keeps moving the same one. */
   private boolean movingHi;

   public RangeSetting(String name, double lo, double hi, double min, double max, double step, String unit) {
      super(name, lo, min, max, step, unit);
      this.hi = hi;
      this.defaultHi = hi;
   }

   public double lo() {
      return this.value;
   }

   public double hi() {
      return this.hi;
   }

   public float hiFraction() {
      return (float)((this.hi - this.min) / (this.max - this.min));
   }

   /** Random distance in [lo, hi]. */
   public double pick(Random rng) {
      return this.value + rng.nextDouble() * (this.hi - this.value);
   }

   /** Choose the handle nearest the click; when both sit together, pick by which side was clicked. */
   public void pickHandle(double fraction) {
      double dl = Math.abs(fraction - this.fraction());
      double dh = Math.abs(fraction - this.hiFraction());
      this.movingHi = dh < dl || dh == dl && fraction > this.hiFraction();
   }

   @Override
   public void setFraction(double f) {
      double v = this.snap(f);
      if (this.movingHi) {
         this.hi = Math.max(this.value, v);
      } else {
         this.value = Math.min(this.hi, v);
      }
   }

   private double snap(double f) {
      double v = this.min + Math.max(0.0, Math.min(1.0, f)) * (this.max - this.min);
      v = Math.round(v / this.step) * this.step;
      return Math.max(this.min, Math.min(this.max, Math.round(v * 1000.0) / 1000.0));
   }

   @Override
   public String display() {
      return this.fmt(this.value) + "–" + this.fmt(this.hi) + this.unit;
   }

   private String fmt(double v) {
      return this.step < 1.0 ? String.format("%.1f", v) : String.valueOf(Math.round(v));
   }

   @Override
   public void set(Double v) {
      super.set(v);
      this.hi = Math.max(this.hi, v);
   }

   @Override
   public void reset() {
      this.value = this.defaultValue;
      this.hi = this.defaultHi;
   }

   @Override
   public JsonElement save() {
      JsonObject o = new JsonObject();
      o.addProperty("lo", this.value);
      o.addProperty("hi", this.hi);
      return o;
   }

   @Override
   public void load(JsonElement e) {
      if (e == null) {
         return;
      }
      if (e.isJsonPrimitive()) {
         // settings saved before the range existed hold one distance: use it for both ends
         double v = Math.max(this.min, Math.min(this.max, e.getAsDouble()));
         this.value = v;
         this.hi = v;
      } else if (e.isJsonObject()) {
         JsonObject o = e.getAsJsonObject();
         double lo = o.has("lo") ? o.get("lo").getAsDouble() : this.defaultValue;
         double hi = o.has("hi") ? o.get("hi").getAsDouble() : this.defaultHi;
         this.value = Math.max(this.min, Math.min(this.max, Math.min(lo, hi)));
         this.hi = Math.max(this.min, Math.min(this.max, Math.max(lo, hi)));
      }
   }
}
