package com.kangetsulyrics.math;

import java.nio.Buffer;
import java.nio.FloatBuffer;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

public final class Mat4 {
   public final float[] m = new float[16];
   private static final FloatBuffer BUF = BufferUtils.createFloatBuffer(16);

   public Mat4() {
      this.identity();
   }

   public Mat4(Mat4 var1) {
      this.set(var1);
   }

   public Mat4 identity() {
      for (int var1 = 0; var1 < 16; var1++) {
         this.m[var1] = 0.0F;
      }

      this.m[0] = this.m[5] = this.m[10] = this.m[15] = 1.0F;
      return this;
   }

   public Mat4 set(Mat4 var1) {
      System.arraycopy(var1.m, 0, this.m, 0, 16);
      return this;
   }

   public Mat4 set(float[] var1) {
      System.arraycopy(var1, 0, this.m, 0, 16);
      return this;
   }

   public Mat4 mul(Mat4 var1) {
      float[] var2 = this.m;
      float[] var3 = var1.m;
      float[] var4 = new float[16];

      for (int var5 = 0; var5 < 4; var5++) {
         for (int var6 = 0; var6 < 4; var6++) {
            var4[var5 * 4 + var6] = var2[var6] * var3[var5 * 4]
               + var2[4 + var6] * var3[var5 * 4 + 1]
               + var2[8 + var6] * var3[var5 * 4 + 2]
               + var2[12 + var6] * var3[var5 * 4 + 3];
         }
      }

      System.arraycopy(var4, 0, this.m, 0, 16);
      return this;
   }

   public Mat4 translate(float var1, float var2, float var3) {
      this.m[12] = this.m[12] + (this.m[0] * var1 + this.m[4] * var2 + this.m[8] * var3);
      this.m[13] = this.m[13] + (this.m[1] * var1 + this.m[5] * var2 + this.m[9] * var3);
      this.m[14] = this.m[14] + (this.m[2] * var1 + this.m[6] * var2 + this.m[10] * var3);
      this.m[15] = this.m[15] + (this.m[3] * var1 + this.m[7] * var2 + this.m[11] * var3);
      return this;
   }

   public Mat4 scale(float var1, float var2, float var3) {
      for (int var4 = 0; var4 < 4; var4++) {
         this.m[var4] = this.m[var4] * var1;
         this.m[4 + var4] = this.m[4 + var4] * var2;
         this.m[8 + var4] = this.m[8 + var4] * var3;
      }

      return this;
   }

   public Mat4 rotateX(float var1) {
      Mat4 var2 = new Mat4();
      float var3 = (float)Math.cos(var1);
      float var4 = (float)Math.sin(var1);
      var2.m[5] = var3;
      var2.m[6] = var4;
      var2.m[9] = -var4;
      var2.m[10] = var3;
      return this.mul(var2);
   }

   public Mat4 rotateY(float var1) {
      Mat4 var2 = new Mat4();
      float var3 = (float)Math.cos(var1);
      float var4 = (float)Math.sin(var1);
      var2.m[0] = var3;
      var2.m[2] = -var4;
      var2.m[8] = var4;
      var2.m[10] = var3;
      return this.mul(var2);
   }

   public Mat4 rotateZ(float var1) {
      Mat4 var2 = new Mat4();
      float var3 = (float)Math.cos(var1);
      float var4 = (float)Math.sin(var1);
      var2.m[0] = var3;
      var2.m[1] = var4;
      var2.m[4] = -var4;
      var2.m[5] = var3;
      return this.mul(var2);
   }

   public void transform(float var1, float var2, float var3, float var4, float[] var5) {
      var5[0] = this.m[0] * var1 + this.m[4] * var2 + this.m[8] * var3 + this.m[12] * var4;
      var5[1] = this.m[1] * var1 + this.m[5] * var2 + this.m[9] * var3 + this.m[13] * var4;
      var5[2] = this.m[2] * var1 + this.m[6] * var2 + this.m[10] * var3 + this.m[14] * var4;
      var5[3] = this.m[3] * var1 + this.m[7] * var2 + this.m[11] * var3 + this.m[15] * var4;
   }

   public void glMul() {
      ((Buffer)BUF).clear();
      BUF.put(this.m);
      ((Buffer)BUF).flip();
      GL11.glMultMatrix(BUF);
   }

   public Mat4 fromGl(int var1) {
      ((Buffer)BUF).clear();
      GL11.glGetFloat(var1, BUF);
      BUF.get(this.m);
      ((Buffer)BUF).clear();
      return this;
   }
}
