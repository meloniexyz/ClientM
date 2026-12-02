package com.kangetsulyrics.setting;

import com.google.gson.JsonElement;

public abstract class Setting<T> {
   public final String name;
   protected T value;
   public final T defaultValue;

   protected Setting(String var1, T var2) {
      this.name = var1;
      this.value = (T)var2;
      this.defaultValue = (T)var2;
   }

   public T get() {
      return this.value;
   }

   public void set(T var1) {
      this.value = (T)var1;
   }

   /** back to the value it was created with */
   public void reset() {
      this.value = this.defaultValue;
   }

   public abstract JsonElement save();

   public abstract void load(JsonElement var1);
}
