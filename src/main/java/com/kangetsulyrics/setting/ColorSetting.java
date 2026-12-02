package com.kangetsulyrics.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

public class ColorSetting extends Setting<Integer> {
   public static final int[] PRESETS = new int[]{-4883457, -3561729, -7359233, -34150, -42396, -19620, -12470, -9444394, -9120662, -921608};

   public ColorSetting(String var1, int var2) {
      super(var1, var2);
   }

   public int argb() {
      return this.value;
   }

   @Override
   public JsonElement save() {
      return new JsonPrimitive(String.format("#%08X", this.value));
   }

   @Override
   public void load(JsonElement var1) {
      if (var1 != null && var1.isJsonPrimitive()) {
         try {
            String var2 = var1.getAsString().replace("#", "");
            this.value = (int)Long.parseLong(var2, 16);
         } catch (NumberFormatException var3) {
         }
      }
   }
}
