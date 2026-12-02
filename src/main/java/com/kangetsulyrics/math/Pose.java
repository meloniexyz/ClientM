package com.kangetsulyrics.math;

import java.util.ArrayList;
import java.util.List;

public final class Pose {
   private final List<Mat4> stack = new ArrayList<>();
   private int top;

   public Pose() {
      this.stack.add(new Mat4());
   }

   public Mat4 last() {
      return this.stack.get(this.top);
   }

   public void reset() {
      this.top = 0;
      this.stack.get(0).identity();
   }

   public void pushPose() {
      Mat4 var1 = this.stack.get(this.top);
      this.top++;
      if (this.top >= this.stack.size()) {
         this.stack.add(new Mat4());
      }

      this.stack.get(this.top).set(var1);
   }

   public void popPose() {
      if (this.top > 0) {
         this.top--;
      }
   }

   public void translate(float var1, float var2, float var3) {
      this.last().translate(var1, var2, var3);
   }

   public void scale(float var1, float var2, float var3) {
      this.last().scale(var1, var2, var3);
   }

   public void rotateX(float var1) {
      this.last().rotateX(var1);
   }

   public void rotateY(float var1) {
      this.last().rotateY(var1);
   }

   public void rotateZ(float var1) {
      this.last().rotateZ(var1);
   }

   public void rotateZDeg(float var1) {
      this.last().rotateZ((float)Math.toRadians(var1));
   }
}
