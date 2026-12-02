package com.kangetsulyrics.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

public class BoolSetting extends Setting<Boolean> {
   public BoolSetting(String var1, boolean var2) {
      super(var1, var2);
   }

   public boolean on() {
      return this.value;
   }

   public void toggle() {
      this.value = !this.value;
   }

   @Override
   public JsonElement save() {
      return new JsonPrimitive(this.value);
   }

   @Override
   public void load(JsonElement var1) {
      if (var1 != null && var1.isJsonPrimitive()) {
         this.value = var1.getAsBoolean();
      }
   }
}
