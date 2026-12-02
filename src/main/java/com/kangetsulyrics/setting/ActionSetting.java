package com.kangetsulyrics.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import java.util.function.Supplier;

public class ActionSetting extends Setting<Boolean> {
   public final Supplier<String> label;
   public final Runnable action;

   public ActionSetting(String var1, Supplier<String> var2, Runnable var3) {
      super(var1, false);
      this.label = var2;
      this.action = var3;
   }

   @Override
   public JsonElement save() {
      return JsonNull.INSTANCE;
   }

   @Override
   public void load(JsonElement var1) {
   }
}
