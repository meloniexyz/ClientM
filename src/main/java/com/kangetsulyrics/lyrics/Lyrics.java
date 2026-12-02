package com.kangetsulyrics.lyrics;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Lyrics {
   public final List<Lyrics.Line> lines;
   public final long beatMs;
   public final long beatOrigin;
   public final boolean estimated;
   private static final Pattern TIME = Pattern.compile("\\[(\\d+):(\\d+(?:[.:]\\d+)?)]");
   private static final Pattern WORD_TIME = Pattern.compile("<(\\d+):(\\d+(?:[.:]\\d+)?)>");

   private Lyrics(List<Lyrics.Line> var1) {
      this(var1, false);
   }

   private Lyrics(List<Lyrics.Line> var1, boolean var2) {
      this.lines = var1;
      this.estimated = var2;
      ArrayList var3 = new ArrayList();
      long var4 = -1L;
      long var6 = -1L;

      for (Lyrics.Line var9 : var1) {
         for (Lyrics.Word var11 : var9.words()) {
            if (var4 < 0L) {
               var4 = var11.start();
            }

            if (var6 >= 0L) {
               long var12 = var11.start() - var6;
               if (var12 >= 120L && var12 <= 1500L) {
                  var3.add(var12);
               }
            }

            var6 = var11.start();
         }
      }

      long var14 = 500L;
      if (var3.size() >= 8) {
         Collections.sort(var3);
         var14 = (Long)var3.get(var3.size() / 2);

         while (var14 < 400L) {
            var14 *= 2L;
         }

         while (var14 > 900L) {
            var14 /= 2L;
         }
      }

      this.beatMs = var14;
      this.beatOrigin = Math.max(0L, var4);
   }

   public float beat(long var1) {
      if (var1 < this.beatOrigin) {
         return 0.0F;
      } else {
         float var3 = (float)((var1 - this.beatOrigin) % this.beatMs) / (float)this.beatMs;
         return (float)Math.exp(-var3 * 7.0F);
      }
   }

   private static long ms(String var0, String var1) {
      return Long.parseLong(var0) * 60000L + Math.round(Double.parseDouble(var1.replace(':', '.')) * 1000.0);
   }

   public static Lyrics parse(String var0) {
      ArrayList var1 = new ArrayList();

      for (String var5 : var0.split("\\r?\\n")) {
         Matcher var6 = TIME.matcher(var5);
         ArrayList var7 = new ArrayList();

         int var8;
         for (var8 = 0; var6.find() && var6.start() == var8; var8 = var6.end()) {
            var7.add(ms(var6.group(1), var6.group(2)));
         }

         if (!var7.isEmpty()) {
            String var9 = var5.substring(var8).trim();

            for (long var11 : (java.lang.Iterable<Long>) var7) {
               var1.add(new Lyrics.Raw(var11, var9));
            }
         }
      }

      Collections.sort(var1, new Comparator<Lyrics.Raw>() {
         public int compare(Lyrics.Raw var1, Lyrics.Raw var2) {
            return Long.compare(var1.t, var2.t);
         }
      });
      ArrayList var13 = new ArrayList();

      for (int var14 = 0; var14 < var1.size(); var14++) {
         Lyrics.Raw var15 = (Lyrics.Raw)var1.get(var14);
         long var16 = var14 + 1 < var1.size() ? ((Lyrics.Raw)var1.get(var14 + 1)).t : var15.t + 5000L;
         String var17 = WORD_TIME.matcher(var15.body).replaceAll("").replaceAll("\\s+", " ").trim();
         if (!var17.isEmpty()) {
            var13.add(new Lyrics.Line(var15.t, var16, var17, words(var15.body, var17, var15.t, var16)));
         }
      }

      return new Lyrics(var13);
   }

   public static Lyrics fromPlain(String var0, long var1) {
      ArrayList var3 = new ArrayList();

      for (String var7 : var0.split("\\r?\\n")) {
         String var8 = var7.replaceAll("\\s+", " ").trim();
         if (!var8.matches("^[\\[(][^\\])]*[\\])]$")) {
            var3.add(var8);
         }
      }

      while (!var3.isEmpty() && ((String)var3.get(0)).isEmpty()) {
         var3.remove(0);
      }

      while (!var3.isEmpty() && ((String)var3.get(var3.size() - 1)).isEmpty()) {
         var3.remove(var3.size() - 1);
      }

      int var24 = 0;

      for (String var27 : (java.lang.Iterable<String>) var3) {
         if (!var27.isEmpty()) {
            var24++;
         }
      }

      if (var24 == 0) {
         return new Lyrics(new ArrayList<>(), true);
      } else {
         long var26 = var1 > 30000L ? var1 : 210000L;
         long var28 = Math.max(4000L, Math.min(18000L, var26 * 7L / 100L));
         long var9 = var26 - Math.max(5000L, Math.min(22000L, var26 * 8L / 100L));
         if (var9 - var28 < var24 * 1200L) {
            var28 = 500L;
            var9 = var26;
         }

         double var11 = 0.0;

         for (String var14 : (java.lang.Iterable<String>) var3) {
            var11 += var14.isEmpty() ? 3.0 : var14.split(" ").length + 2;
         }

         ArrayList var29 = new ArrayList();
         double var30 = var28;

         for (String var17 : (java.lang.Iterable<String>) var3) {
            double var18 = (var9 - var28) * (var17.isEmpty() ? 3 : var17.split(" ").length + 2) / var11;
            if (!var17.isEmpty()) {
               long var20 = Math.round(var30);
               long var22 = Math.round(var30 + var18);
               var29.add(new Lyrics.Line(var20, var22, var17, words(var17, var17, var20, var22)));
            }

            var30 += var18;
         }

         return new Lyrics(var29, true);
      }
   }

   private static boolean blank(String var0) {
      return var0.trim().isEmpty();
   }

   private static List<Lyrics.Word> words(String var0, String var1, long var2, long var4) {
      ArrayList var6 = new ArrayList();
      Matcher var7 = WORD_TIME.matcher(var0);
      if (var7.find()) {
         ArrayList var8 = new ArrayList();
         ArrayList var9 = new ArrayList();
         var7.reset();

         int var10;
         for (var10 = -1; var7.find(); var10 = var7.end()) {
            if (var10 >= 0) {
               var9.add(var0.substring(var10, var7.start()).trim());
            } else if (var7.start() > 0 && !blank(var0.substring(0, var7.start()))) {
               var9.add(var0.substring(0, var7.start()).trim());
               var8.add(new long[]{var2});
            }

            long var11 = ms(var7.group(1), var7.group(2));
            var8.add(new long[]{var11});
         }

         var9.add(var0.substring(Math.max(0, var10)).trim());

         for (int var13 = 0; var13 < var8.size() && var13 < var9.size(); var13++) {
            String var14 = (String)var9.get(var13);
            if (!var14.isEmpty()) {
               long var15 = ((long[])var8.get(var13))[0];
               long var17 = var13 + 1 < var8.size() ? ((long[])var8.get(var13 + 1))[0] : Math.min(var4, var15 + 800L);

               for (String var22 : var14.split(" ")) {
                  if (!var22.isEmpty()) {
                     var6.add(new Lyrics.Word(var22, var15, var17));
                  }
               }
            }
         }

         if (!var6.isEmpty()) {
            return var6;
         }
      }

      String[] var23 = var1.split(" ");
      int var24 = 0;

      for (String var29 : var23) {
         var24 += var29.length() + 1;
      }

      long var26 = Math.min((long)((var4 - var2) * 0.9), var24 * 85L + 350L);
      long var28 = var2;

      for (String var32 : var23) {
         long var18 = Math.round((double)(var26 * (var32.length() + 1)) / Math.max(1, var24));
         var6.add(new Lyrics.Word(var32, var28, var28 + var18));
         var28 += var18;
      }

      return var6;
   }

   public Lyrics chunked(int var1) {
      if (var1 <= 0) {
         return this;
      } else {
         ArrayList var2 = new ArrayList();

         for (Lyrics.Line var4 : this.lines) {
            int var5 = var4.words().size();
            if (var5 <= var1) {
               var2.add(var4);
            } else {
               int var6 = (var5 + var1 - 1) / var1;
               int var7 = 0;

               for (int var8 = 0; var8 < var6; var8++) {
                  int var9 = (var5 - var7) / (var6 - var8) + ((var5 - var7) % (var6 - var8) > 0 ? 1 : 0);
                  ArrayList var10 = new ArrayList<>(var4.words().subList(var7, var7 + var9));
                  long var11 = var8 == 0 ? var4.start() : ((Lyrics.Word)var10.get(0)).start();
                  long var13 = var8 == var6 - 1 ? var4.end() : var4.words().get(var7 + var9).start();
                  StringBuilder var15 = new StringBuilder();

                  for (Lyrics.Word var17 : (java.lang.Iterable<Lyrics.Word>) var10) {
                     var15.append(var15.length() == 0 ? "" : " ").append(var17.text());
                  }

                  var2.add(new Lyrics.Line(var11, var13, var15.toString(), var10));
                  var7 += var9;
               }
            }
         }

         return new Lyrics(var2, this.estimated);
      }
   }

   public int indexAt(long var1) {
      int var3 = -1;
      int var4 = 0;

      while (var4 < this.lines.size() && this.lines.get(var4).start <= var1) {
         var3 = var4++;
      }

      return var3;
   }

   public static final class Line {
      private final long start;
      private final long end;
      private final String text;
      private final List<Lyrics.Word> words;

      public Line(long var1, long var3, String var5, List<Lyrics.Word> var6) {
         this.start = var1;
         this.end = var3;
         this.text = var5;
         this.words = var6;
      }

      public long start() {
         return this.start;
      }

      public long end() {
         return this.end;
      }

      public String text() {
         return this.text;
      }

      public List<Lyrics.Word> words() {
         return this.words;
      }
   }

   private static final class Raw {
      final long t;
      final String body;

      Raw(long var1, String var3) {
         this.t = var1;
         this.body = var3;
      }
   }

   public static final class Word {
      private final String text;
      private final long start;
      private final long end;

      public Word(String var1, long var2, long var4) {
         this.text = var1;
         this.start = var2;
         this.end = var4;
      }

      public String text() {
         return this.text;
      }

      public long start() {
         return this.start;
      }

      public long end() {
         return this.end;
      }
   }
}
