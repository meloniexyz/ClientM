package com.kangetsulyrics.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class ModeSetting extends Setting<Integer> {
   public final List<String> options;

   public ModeSetting(String var1, int var2, String... var3) {
      super(var1, var2);
      this.options = Collections.unmodifiableList(Arrays.asList(var3));
   }

   public String current() {
      return this.options.get(this.value);
   }

   public boolean is(String var1) {
      return this.current().equals(var1);
   }

   public void cycle(int var1) {
      this.value = Math.floorMod(this.value + var1, this.options.size());
   }

   @Override
   public JsonElement save() {
      return new JsonPrimitive(this.current());
   }

   @Override
   public void load(JsonElement var1) {
      if (var1 != null && var1.isJsonPrimitive()) {
         int var2 = this.options.indexOf(var1.getAsString());
         if (var2 >= 0) {
            this.value = var2;
         }
      }
   }
}
