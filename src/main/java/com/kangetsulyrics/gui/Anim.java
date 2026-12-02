package com.kangetsulyrics.gui;

import com.kangetsulyrics.Fx;

public final class Anim {
   private static float dt = 0.016666668F;
   private static double time;

   private Anim() {
   }

   public static void tick(float var0) {
      dt = var0;
      time += var0;
   }

   public static float dt() {
      return dt;
   }

   public static float time() {
      return (float)time;
   }

   public static boolean on() {
      return Fx.animations();
   }

   public static float k(float var0) {
      return !on() ? 1.0F : 1.0F - (float)Math.exp(-var0 * dt * Fx.animationSpeed());
   }

   public static float to(float var0, float var1, float var2) {
      float var3 = var0 + (var1 - var0) * k(var2);
      return Math.abs(var1 - var3) < 5.0E-4F ? var1 : var3;
   }

   public static float clamp01(float var0) {
      return var0 < 0.0F ? 0.0F : (var0 > 1.0F ? 1.0F : var0);
   }

   public static float easeOutCubic(float var0) {
      var0 = clamp01(var0);
      float var1 = 1.0F - var0;
      return 1.0F - var1 * var1 * var1;
   }

   public static float easeInOutCubic(float var0) {
      var0 = clamp01(var0);
      return var0 < 0.5F ? 4.0F * var0 * var0 * var0 : 1.0F - (float)Math.pow(-2.0F * var0 + 2.0F, 3.0) / 2.0F;
   }

   public static float easeOutBack(float var0) {
      var0 = clamp01(var0);
      float var1 = 1.70158F;
      float var2 = var1 + 1.0F;
      return 1.0F + var2 * (float)Math.pow(var0 - 1.0F, 3.0) + var1 * (float)Math.pow(var0 - 1.0F, 2.0);
   }

   public static final class Spring {
      public float value;
      public float velocity;
      public float target;
      private final float stiffness;
      private final float damping;

      public Spring(float var1, float var2, float var3) {
         this.value = this.target = var1;
         this.stiffness = var2;
         this.damping = var3;
      }

      public Spring(float var1) {
         this(var1, 170.0F, 22.0F);
      }

      public float update() {
         if (!Anim.on()) {
            this.value = this.target;
            this.velocity = 0.0F;
            return this.value;
         } else {
            float var1 = Anim.dt * Fx.animationSpeed();
            int var2 = Math.max(1, (int)Math.ceil(var1 / 0.008F));
            float var3 = var1 / var2;

            for (int var4 = 0; var4 < var2; var4++) {
               float var5 = (this.target - this.value) * this.stiffness - this.velocity * this.damping;
               this.velocity += var5 * var3;
               this.value = this.value + this.velocity * var3;
            }

            if (Math.abs(this.target - this.value) < 0.01F && Math.abs(this.velocity) < 0.01F) {
               this.value = this.target;
               this.velocity = 0.0F;
            }

            return this.value;
         }
      }

      public void snap(float var1) {
         this.value = this.target = var1;
         this.velocity = 0.0F;
      }

      public boolean settled() {
         return this.value == this.target && this.velocity == 0.0F;
      }
   }
}
