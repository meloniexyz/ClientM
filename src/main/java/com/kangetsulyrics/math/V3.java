package com.kangetsulyrics.math;

import net.minecraft.util.Vec3;

public final class V3 {
   public static final V3 ZERO = new V3(0.0, 0.0, 0.0);
   public final double x;
   public final double y;
   public final double z;

   public V3(double var1, double var3, double var5) {
      this.x = var1;
      this.y = var3;
      this.z = var5;
   }

   public static V3 of(Vec3 var0) {
      return new V3(var0.xCoord, var0.yCoord, var0.zCoord);
   }

   public Vec3 mc() {
      return Vec3.createVectorHelper(this.x, this.y, this.z);
   }

   public V3 add(V3 var1) {
      return new V3(this.x + var1.x, this.y + var1.y, this.z + var1.z);
   }

   public V3 add(double var1, double var3, double var5) {
      return new V3(this.x + var1, this.y + var3, this.z + var5);
   }

   public V3 subtract(V3 var1) {
      return new V3(this.x - var1.x, this.y - var1.y, this.z - var1.z);
   }

   public V3 subtract(double var1, double var3, double var5) {
      return new V3(this.x - var1, this.y - var3, this.z - var5);
   }

   public V3 scale(double var1) {
      return new V3(this.x * var1, this.y * var1, this.z * var1);
   }

   public double lengthSqr() {
      return this.x * this.x + this.y * this.y + this.z * this.z;
   }

   public double length() {
      return Math.sqrt(this.lengthSqr());
   }

   public V3 normalize() {
      double var1 = this.length();
      return var1 < 1.0E-4 ? ZERO : new V3(this.x / var1, this.y / var1, this.z / var1);
   }

   public double dot(V3 var1) {
      return this.x * var1.x + this.y * var1.y + this.z * var1.z;
   }

   public V3 cross(V3 var1) {
      return new V3(this.y * var1.z - this.z * var1.y, this.z * var1.x - this.x * var1.z, this.x * var1.y - this.y * var1.x);
   }

   public V3 lerp(V3 var1, double var2) {
      return new V3(this.x + (var1.x - this.x) * var2, this.y + (var1.y - this.y) * var2, this.z + (var1.z - this.z) * var2);
   }

   public double distanceTo(V3 var1) {
      return Math.sqrt(this.distanceToSqr(var1));
   }

   public double distanceToSqr(V3 var1) {
      double var2 = this.x - var1.x;
      double var4 = this.y - var1.y;
      double var6 = this.z - var1.z;
      return var2 * var2 + var4 * var4 + var6 * var6;
   }
}
