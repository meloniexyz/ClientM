package com.kangetsulyrics.lyrics;

import com.kangetsulyrics.KangetsuLyrics;
import com.kangetsulyrics.LyricsSettings;
import com.kangetsulyrics.gui.Anim;
import com.kangetsulyrics.gui.Draw;
import com.kangetsulyrics.gui.Txt;
import com.kangetsulyrics.math.Mat4;
import com.kangetsulyrics.math.Pose;
import com.kangetsulyrics.math.V3;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.ActiveRenderInfo;
import com.kangetsulyrics.port.GlStateManager;
import com.kangetsulyrics.port.Tessellator;
import com.kangetsulyrics.port.WorldRenderer;
import net.minecraft.client.renderer.entity.RenderManager;
import com.kangetsulyrics.port.DefaultVertexFormats;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.AxisAlignedBB;
import com.kangetsulyrics.port.BlockPos;
import com.kangetsulyrics.port.Compat;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.util.MovingObjectPosition.MovingObjectType;
import net.minecraft.world.EnumSkyBlock;
import org.lwjgl.opengl.GL11;

public final class LyricsRenderer {
   private static final int MAX_ROW = 200;
   private static final int ROW_H = 13;
   private static final int SPACE = 4;
   private static final float BIG = 1.25F;
   private static final float PX = 0.02F;
   private static final int WHITE = -1;
   private static final int RED = -50325;
   private static final int CYAN = -12850945;
   private static final int SHADOW = -16053740;
   private static final int MAX_TRAIL = 6;
   private static final List<LyricsRenderer.Spark> SPARKS = new ArrayList<>();
   private static final List<LyricsRenderer.Mist> MIST = new ArrayList<>();
   private static final List<LyricsRenderer.BattleWord> BATTLE = new ArrayList<>();
   private static int combat;
   private static EntityLivingBase target;
   private static int cloudTint = -1;
   private static int skyTint = -7359233;
   private static float cloudGlow;
   private static float brightScene;
   private static float beat;
   private static double cloudY = 128.33;
   private static boolean outdoors = true;
   private static boolean calm;
   private static int fontIdx;
   private static int lastBattleHit = -1;
   private static int lastBattleLine = -1;
   private static int skySide = 1;
   private static float readNow;
   private static float readK;
   private static boolean hud;
   private static boolean seeThroughNow;
   private static int frameNo;
   private static V3 camNow = V3.ZERO;
   private static V3 origin = V3.ZERO;
   private static float frameDt = 0.016F;
   private static float mistTimer;
   private static final List<LyricsRenderer.Shown> TRAIL = new ArrayList<>();
   private static final Random RNG = new Random();
   /** Distance for the line on screen, picked from the Distance range when each line starts. */
   private static double lineDist = Double.NaN;
   private static LyricsRenderer.Shown current;
   private static LyricsRenderer.Place follow;
   private static LyricsRenderer.Place title;
   private static V3 followRel;
   private static float driftYaw;
   private static float runK;
   private static V3 lastCam;
   private static Lyrics lastLyrics;
   private static Lyrics chunkSource;
   private static Lyrics chunked;
   private static int chunkMax = -1;
   private static int lastSlot = -1;
   private static int lastSlot2 = -1;
   private static final Pose PS = new Pose();
   private static final float[][] SLOTS = new float[][]{
      {-30.0F, 0.75F, 4.2F, 0.0F},
      {28.0F, 0.25F, 3.8F, 0.0F},
      {-12.0F, 0.0F, 5.5F, 1.0F},
      {18.0F, 1.05F, 4.6F, 0.0F},
      {-34.0F, -0.35F, 3.6F, 0.0F},
      {16.0F, 0.0F, 6.2F, 1.0F},
      {2.0F, 1.35F, 4.8F, 0.0F},
      {34.0F, -0.25F, 4.0F, 0.0F},
      {-22.0F, 0.0F, 7.0F, 1.0F}
   };
   private static String songKey = "";
   private static float songAge = 99.0F;
   private static float gapAge;
   private static float impact;
   private static float flash;
   private static float playingFade = 1.0F;
   private static float time;
   private static double clock = -1.0;
   private static long lastNanos;
   private static int lastHit = -1;
   private static boolean active;
   private static float orbitBlend;
   private static float orbitAngle;
   private static float phaseSeed;
   private static LyricsRenderer.Place titleOrbit;
   private static final String GLITCH = "#%&@$*!?<>/\\=+";

   private LyricsRenderer() {
   }

   public static boolean active() {
      return active;
   }

   public static float flash() {
      LyricsSettings var0 = KangetsuLyrics.SETTINGS;
      return var0 != null && var0.impact.on() ? flash * var0.intensityFactor() : 0.0F;
   }

   public static long clockMs() {
      return (long)Math.max(0.0, clock);
   }

   public static float beatNow() {
      return beat;
   }

   public static boolean fighting() {
      LyricsSettings var0 = KangetsuLyrics.SETTINGS;
      return var0 != null && var0.battle.on() && combat > 0;
   }

   public static int accent() {
      LyricsSettings var0 = KangetsuLyrics.SETTINGS;
      int var1 = LyricsService.INSTANCE.albumColor();
      if (var1 != 0 && var0 != null && var0.colorMode.get() == 3) {
         return var1;
      } else {
         return var0 == null ? -4883457 : var0.color.argb();
      }
   }

   public static void tick(Minecraft var0) {
      EntityPlayerSP var1 = var0.thePlayer;
      if (var1 == null) {
         combat = 0;
         target = null;
      } else {
         if (combat > 0) {
            combat--;
         }

         if (var1.hurtTime > 0) {
            combat = 70;
            EntityLivingBase var2 = var1.getAITarget();
            if (var2 != null && var2 != var1) {
               target = var2;
            }
         }

         EntityLivingBase var3 = var1.getLastAttacker();
         if (var3 != null && var3 != var1 && var1.ticksExisted - var1.getLastAttackerTime() < 4) {
            combat = 70;
            target = var3;
         }

         if (var1.isSwingInProgress && var0.pointedEntity instanceof EntityLivingBase && var0.pointedEntity != var1 && var0.pointedEntity.isEntityAlive()) {
            combat = Math.max(combat, 50);
            target = (EntityLivingBase)var0.pointedEntity;
         }

         if (target != null && (!target.isEntityAlive() || target.getDistanceToEntity(var1) > 24.0F)) {
            target = null;
         }

         if (combat == 0) {
            target = null;
         }
      }
   }

   public static float fovKick() {
      LyricsSettings var0 = KangetsuLyrics.SETTINGS;
      return var0 != null && var0.isEnabled() && var0.beatZoom.on() ? 1.0F - impact * 0.035F * var0.intensityFactor() : 1.0F;
   }

   public static void render(float var0) {
      long var1 = System.nanoTime();
      float var3 = lastNanos == 0L ? 0.016F : Math.min(0.1F, (float)(var1 - lastNanos) / 1.0E9F);
      lastNanos = var1;
      time += var3;
      impact = impact * (float)Math.exp(-var3 * 7.0F);
      flash = flash * (float)Math.exp(-var3 * 10.0F);
      active = false;
      hud = false;
      HudLyrics.reset();
      LyricsDebug.frame();
      LyricsSettings var4 = KangetsuLyrics.SETTINGS;
      Minecraft var5 = Minecraft.getMinecraft();
      if (var4 != null && var4.isEnabled() && var5.thePlayer != null && var5.theWorld != null) {
         NowPlaying var6 = LyricsService.INSTANCE.now();
         if (var6 == null) {
            reset();
            songKey = "";
         } else {
            boolean var7 = GL11.glIsEnabled(2912);
            GlStateManager.pushMatrix();

            try {
               GlStateManager.disableFog();
               GlStateManager.disableLighting();
               GlStateManager.disableCull();
               GlStateManager.enableBlend();
               GlStateManager.blendFunc(770, 771, 1, 0);
               GlStateManager.enableAlpha();
               GlStateManager.alphaFunc(516, 0.003F);
               GlStateManager.depthMask(false);
               GlStateManager.enableTexture2D();
               var5.entityRenderer.disableLightmap(0.0);
               GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
               frame(var5, var4, var6, var3, var0);
            } catch (Throwable var12) {
               KangetsuLyrics.LOG.debug("Lyrics rendering failed", var12);
               LyricsDebug.note("Lyrics rendering failed: " + var12);
            } finally {
               GlStateManager.popMatrix();
               GlStateManager.depthMask(true);
               GlStateManager.enableDepth();
               GlStateManager.enableCull();
               GlStateManager.alphaFunc(516, 0.1F);
               GlStateManager.disableBlend();
               GlStateManager.enableTexture2D();
               Draw.resetColor();
               if (var7) {
                  GlStateManager.enableFog();
               }
            }
         }
      }
   }

   private static void frame(Minecraft var0, LyricsSettings var1, NowPlaying var2, float var3, float var4) {
      Lyrics var5 = chunk(LyricsService.INSTANCE.lyrics(), var1.maxWords.i());
      RenderManager var6 = RenderManager.instance;
      origin = new V3(var6.viewerPosX, var6.viewerPosY, var6.viewerPosZ);
      V3 var7 = origin.add(V3.of(Vec3.createVectorHelper(ActiveRenderInfo.objectX, ActiveRenderInfo.objectY, ActiveRenderInfo.objectZ)));
      fontIdx = var1.lyricFont.get();
      frameDt = var3;
      environment(var0, var7, var4);
      camNow = var7;
      frameNo++;
      seeThroughNow = var1.seeThrough.on();
      hud = ShaderCompat.hudMode(var1) && HudLyrics.begin();
      float var8 = var1.readable.on() ? Anim.clamp01((brightScene - 0.35F) / 0.4F) : 0.0F;
      readK = readK + (var8 - readK) * (1.0F - (float)Math.exp(-var3 * 1.5F));
      readNow = var1.readable.on() ? readK : -1.0F;
      int var9 = placement(var1, var0, var7);
      float var10 = var1.intensityFactor() * (calm ? 0.6F : 1.0F);
      boolean var11 = var9 != 2;
      boolean var12 = var1.faceYou.on();
      float var13 = var11 ? var1.linger.f() : 0.0F;
      boolean var14 = var1.battle.on() && combat > 0;
      V3 var15 = V3.of(var0.thePlayer.getLook(var4));
      if (Double.isNaN(lineDist) || lineDist < var1.distance.lo() || lineDist > var1.distance.hi()) {
         lineDist = var1.distance.pick(RNG);
      }

      double var16 = lineDist;
      V3 var18 = new V3(var15.x, var15.y * 0.35, var15.z).normalize();
      V3 var19 = var7.add(var18.scale(var16)).add(0.0, var1.smartPlace.on() ? 0.15 + var16 * 0.13 : 0.15, 0.0);
      if (follow == null) {
         follow = new LyricsRenderer.Place(var19);
      }

      if (followRel == null) {
         followRel = var19.subtract(var7);
      }

      followRel = followRel.lerp(var19.subtract(var7), 1.0 - Math.exp(-var3 * 5.0));
      follow.at = var7.add(followRel);
      float var20 = (float)Math.atan2(var15.x, var15.z);
      float var21 = var20 - driftYaw;

      while (var21 > Math.PI) {
         var21 -= (float) (Math.PI * 2);
      }

      while (var21 < -Math.PI) {
         var21 += (float) (Math.PI * 2);
      }

      driftYaw = driftYaw + var21 * (1.0F - (float)Math.exp(-var3 * 2.5F));
      follow.ready = false;
      if (!var2.key().equals(songKey)) {
         songKey = var2.key();
         songAge = 0.0F;
         reset();
         clock = -1.0;
         title = new LyricsRenderer.Place(var19);
      }

      if (var1.cloudDrift.on()) {
         if (current != null && current.place.kind == 2) {
            current.place.at = current.place.at.add(var3 * 0.6, 0.0, 0.0);
         }

         for (LyricsRenderer.Shown var23 : TRAIL) {
            if (var23.place.kind == 2 && (current == null || var23.place != current.place)) {
               var23.place.at = var23.place.at.add(var3 * 0.6, 0.0, 0.0);
            }
         }
      }

      if (var5 != lastLyrics) {
         lastLyrics = var5;
         current = null;
      }

      songAge += var3;
      double var42 = var2.positionMs() + var1.offset.get();
      if (!(clock < 0.0) && !(Math.abs(var42 - clock) > 1200.0)) {
         if (var2.playing()) {
            clock += var3 * 1000.0 * var2.rate();
         }

         clock = clock + (var42 - clock) * (1.0 - Math.exp(-var3 * 2.5));
      } else {
         clock = var42;
      }

      long var24 = (long)clock;
      playingFade = playingFade + ((var2.playing() ? 1.0F : 0.35F) - playingFade) * (1.0F - (float)Math.exp(-var3 * 6.0F));
      beat = var1.beatPulse.on() && var5 != null && var2.playing() ? var5.beat(var24) : 0.0F;
      int var26 = var5 == null ? -1 : var5.indexAt(var24);
      LyricsDebug.hud = hud;
      LyricsDebug.pos = var24;
      LyricsDebug.line = var26;
      LyricsDebug.lines = var5 == null ? 0 : var5.lines.size();
      LyricsDebug.placement = var1.follow.options.get(var9) + (var1.follow.get() == 5 ? " (Auto)" : "") + (orbitBlend > 0.5F ? " · orbiting you (F5)" : "");
      int var27 = current == null ? -1 : current.index;
      if (var5 != null && var26 != var27) {
         if (current != null && !current.dismissed) {
            finish(current, var13);
         }

         lineDist = var1.distance.pick(RNG);
         if (var26 >= 0) {
            LyricsRenderer.Place var28 = newPlace(var9, var0, var7, var15, var19, var1);
            current = layout(var5.lines.get(var26), var26, var28);
            if (var11) {
               settle(var0.theWorld, var7, current, var1);
               makeRoom(current, var1);
            }
         } else {
            current = null;
         }

         lastHit = -1;
      }

      carry(var7, var3, var1);
      follow.update(var7, var3, true);
      if (title != null) {
         title.update(var7, var3, var12);
      }

      if (current != null) {
         if (!var11) {
            current.place = follow;
         }

         if (current.place != follow) {
            current.place.update(var7, var3, var12);
         }

         current.age += var3;
      }

      for (LyricsRenderer.Shown var29 : TRAIL) {
         if (!var11) {
            var29.place = follow;
         }

         if (var29.place != follow && var29.place != (current == null ? null : current.place)) {
            var29.place.update(var7, var3, var12);
         }

         var29.ended += var3;
         var29.age += var3;
      }

      boolean var44 = var1.orbit.on() && var0.gameSettings.thirdPersonView == 2;
      orbitBlend = orbitBlend + ((var44 ? 1.0F : 0.0F) - orbitBlend) * (1.0F - (float)Math.exp(-var3 * 4.5));
      if (orbitBlend < 0.002F) {
         orbitBlend = 0.0F;
      }

      if (orbitBlend > 0.0F) {
         orbitAngle = orbitAngle + var3 * 0.85F * var1.orbitSpeed.f() / 100.0F;
         V3 var45 = V3.of(Compat.getPositionEyes(var0.thePlayer, var4));
         if (current != null) {
            orbit(current, var45, var7, var3, true);
         }

         for (LyricsRenderer.Shown var31 : TRAIL) {
            orbit(var31, var45, var7, var3, false);
         }

         LyricsRenderer.Place var47 = var11 && title != null ? title : follow;
         if (titleOrbit == null) {
            titleOrbit = new LyricsRenderer.Place(var47.pos());
         }

         titleOrbit.at = var47.pos().lerp(var45.add(0.0, 0.95 + Math.sin(time * 1.6) * 0.05, 0.0), Anim.easeInOutCubic(orbitBlend));
         titleOrbit.size = 0.55F + (1.0F - orbitBlend) * 0.45F;
         titleOrbit.ready = false;
         titleOrbit.update(var7, var3, true);
      }

      Pose var46 = PS;
      var46.reset();
      float var48 = 0.02F * var1.size.f() / 100.0F;
      boolean var49 = var1.seeThrough.on();
      active = var2.playing() && var5 != null;
      if (var1.titleCard.on() && songAge < 5.5F && title != null) {
         titleCard(var46, var7, var2, var1, orbitBlend > 0.0F ? titleOrbit : (var11 ? title : follow), var48, var49);
      }

      if (var5 != null) {
         if (var14) {
            for (LyricsRenderer.Shown var33 : TRAIL) {
               var33.ended = Math.max(var33.ended, var13);
            }
         }

         Iterator var50 = TRAIL.iterator();

         while (var50.hasNext()) {
            LyricsRenderer.Shown var51 = (LyricsRenderer.Shown)var50.next();
            float var34 = var51.ended - var13;
            if (var34 > 0.55F + var51.words.size() * 0.025F) {
               var50.remove();
            } else if (var34 < 0.0F) {
               float var35 = 0.9F - 0.35F * Anim.clamp01(var51.ended / Math.max(0.1F, var13));
               drawLine(var46, var7, var51, 2305843009213693951L, false, var35, var1, var48, var10, var49);
            } else if (at(var51).kind == 2) {
               drawCloudLine(var46, var7, var51, 2305843009213693951L, false, 1.0F, Anim.clamp01(var34 / 0.55F), var1, var48, var49);
            } else {
               drawLeaving(var46, var7, var51, var34, var1, var48, var10, var49);
            }
         }

         if (current != null) {
            Lyrics.Line var52 = var5.lines.get(current.index);
            long var53 = var52.words().isEmpty() ? var52.end() : var52.words().get(var52.words().size() - 1).end();
            long var36 = current.index + 1 < var5.lines.size() ? var5.lines.get(current.index + 1).start() : Long.MAX_VALUE;
            boolean var38 = (var24 > var52.end() || var24 > var53 + 2600L) && var36 - var24 > 1800L;
            if (var38 && !current.dismissed) {
               finish(current, var13);
               LyricsRenderer.Shown var39 = new LyricsRenderer.Shown(
                  current.index, current.words, current.height, newPlace(var9, var0, var7, var15, var19, var1)
               );
               if (var11) {
                  settle(var0.theWorld, var7, var39, var1);
                  makeRoom(var39, var1);
               }

               var39.dismissed = true;
               current = var39;
               gapAge = 0.0F;
            }

            if (current.dismissed) {
               gapAge += var3;
               float var54 = var36 == Long.MAX_VALUE ? 1.0F : Anim.clamp01((float)(var36 - var24) / 900.0F);
               notes(var46, var7, at(current), var1, var48, Anim.clamp01(gapAge / 0.5F) * var54, var49);
            } else if (var14) {
               battleHits(var0, var7, current, var24, var1, var10, var4);
            } else {
               drawLine(var46, var7, current, var24, true, 1.0F, var1, var48, var10, var49);
               if (var1.nextLine.on() && (var9 == 1 || var9 == 2) && current.index + 1 < var5.lines.size()) {
                  String var55 = Draw.trim(var5.lines.get(current.index + 1).text(), 260);
                  Txt var40 = Draw.seq(var55);
                  float var41 = Anim.easeOutCubic(current.age / 0.5F);
                  var46.pushPose();
                  face(var46, var7, at(current), 0.0F, var48);
                  var46.translate(0.0F, current.height / 2.0F + 9.0F + (1.0F - var41) * 6.0F, 0.0F);
                  var46.scale(0.72F, 0.72F, 1.0F);
                  text(var46, -var40.width() / 2.0F, -4.0F, var40, false, var49, Draw.alpha(-1, 0.4F * var41 * playingFade));
                  var46.popPose();
               }
            }
         } else if (!var5.lines.isEmpty() && var5.lines.get(0).start() > var24 && var5.lines.get(0).start() - var24 < 3600L) {
            countdown(
               var46,
               var7,
               orbitBlend > 0.0F && titleOrbit != null ? titleOrbit : (var11 && title != null ? title : follow),
               var1,
               var48,
               (float)(var5.lines.get(0).start() - var24) / 1000.0F,
               var49
            );
         }
      }

      battle(var46, var7, var3, var1, var48, var10, var49);
      mist(var46, var7, var3, var48);
      sparks(var46, var7, var3, var48, var49);
   }

   private static Lyrics chunk(Lyrics var0, int var1) {
      if (var0 == null) {
         return null;
      } else {
         if (var0 != chunkSource || var1 != chunkMax) {
            chunkSource = var0;
            chunkMax = var1;
            chunked = var0.chunked(var1);
         }

         return chunked;
      }
   }

   private static LyricsRenderer.Place scatterPlace(WorldClient var0, V3 var1, V3 var2, LyricsSettings var3) {
      int var5 = 0;

      int var4;
      do {
         var4 = RNG.nextInt(SLOTS.length);
         var5++;
      } while (var5 < 30 && (var4 == lastSlot || var4 == lastSlot2 || !var3.floor.on() && SLOTS[var4][3] > 0.0F));

      lastSlot2 = lastSlot;
      lastSlot = var4;
      float[] var6 = SLOTS[var4];
      double var7 = Math.toRadians(var6[0] + (RNG.nextFloat() - 0.5F) * 10.0F);
      double var9 = var6[2] * var3.distance.pick(RNG) / 3.5 + (RNG.nextFloat() - 0.5F) * 0.6;
      V3 var11 = new V3(var2.x, 0.0, var2.z);
      var11 = var11.lengthSqr() < 1.0E-4 ? new V3(0.0, 0.0, 1.0) : var11.normalize();
      V3 var12 = new V3(var11.x * Math.cos(var7) + var11.z * Math.sin(var7), 0.0, -var11.x * Math.sin(var7) + var11.z * Math.cos(var7));
      double var13 = var1.x + var12.x * var9;
      double var15 = var1.z + var12.z * var9;
      if (var6[3] > 0.0F && var0 != null) {
         double var17 = groundY(var0, var13, var1.y, var15);
         if (!Double.isNaN(var17)) {
            LyricsRenderer.Place var22 = new LyricsRenderer.Place(new V3(var13, var17 + 0.03, var15));
            var22.floor = true;
            var22.size = 1.35F;
            return var22;
         }
      }

      double var21 = var1.y + Math.max(-0.6, Math.min(0.6, var2.y)) * var9 * 0.8 + var6[1] + (RNG.nextFloat() - 0.5F) * 0.3;
      LyricsRenderer.Place var19 = new LyricsRenderer.Place(new V3(var13, var21, var15));
      var19.roll = (RNG.nextFloat() - 0.5F) * 14.0F;
      var19.size = 0.95F + RNG.nextFloat() * 0.25F;
      return var19;
   }

   private static double boxTop(WorldClient var0, BlockPos var1) {
      AxisAlignedBB var3 = var0.getBlock(var1.getX(), var1.getY(), var1.getZ()).getCollisionBoundingBoxFromPool(var0, var1.getX(), var1.getY(), var1.getZ());
      return var3 == null ? Double.NaN : var3.maxY;
   }

   private static double groundY(WorldClient var0, double var1, double var3, double var5) {
      int var7 = (int)Math.floor(var3);

      for (int var8 = var7; var8 > var7 - 6; var8--) {
         double var9 = boxTop(var0, new BlockPos((int)Math.floor(var1), var8, (int)Math.floor(var5)));
         if (!Double.isNaN(var9)) {
            return var9 > var3 - 0.2 ? Double.NaN : var9;
         }
      }

      return Double.NaN;
   }

   private static void reset() {
      SPARKS.clear();
      MIST.clear();
      BATTLE.clear();
      TRAIL.clear();
      current = null;
      titleOrbit = null;
   }

   private static boolean solid(WorldClient var0, double var1, double var3, double var5) {
      int var7 = (int)Math.floor(var3);
      double var8 = boxTop(var0, new BlockPos((int)Math.floor(var1), var7, (int)Math.floor(var5)));
      return !Double.isNaN(var8) && var3 < var8;
   }

   private static boolean blocked(WorldClient var0, V3 var1, V3 var2, double var3, double var5) {
      for (int var7 = -2; var7 <= 2; var7++) {
         double var8 = var3 * var7 / 2.0;

         for (int var10 = -1; var10 <= 1; var10++) {
            if (solid(var0, var1.x + var2.x * var8, var1.y + var5 * var10, var1.z + var2.z * var8)) {
               return true;
            }
         }
      }

      return false;
   }

   private static void settle(WorldClient var0, V3 var1, LyricsRenderer.Shown var2, LyricsSettings var3) {
      LyricsRenderer.Place var4 = var2.place;
      if (var0 != null && var3.smartPlace.on() && var4 != follow && !var4.floor && !var4.drift && var4.at != null && var4.kind == 0) {
         V3 var5 = var4.at.subtract(var1);
         double var6 = var5.length();
         if (!(var6 < 0.8)) {
            V3 var8 = var5.scale(1.0 / var6);

            for (double var9 = 0.5; var9 < var6; var9 += 0.2) {
               V3 var11 = var1.add(var8.scale(var9));
               if (solid(var0, var11.x, var11.y, var11.z)) {
                  var4.at = var1.add(var8.scale(Math.max(1.3, var9 - 0.45)));
                  break;
               }
            }

            float var18 = 0.02F * var3.size.f() / 100.0F * var4.size;
            double var10 = var2.halfWidth() * var18;
            double var12 = var2.height / 2.0F * var18;
            V3 var14 = new V3(-var8.z, 0.0, var8.x);
            var14 = var14.lengthSqr() < 1.0E-4 ? new V3(1.0, 0.0, 0.0) : var14.normalize();
            V3 var15 = var4.at;

            for (int var16 = 0; var16 < 6 && blocked(var0, var4.at, var14, var10, var12); var16++) {
               var4.at = var4.at.add(0.0, 0.25, 0.0);
            }

            if (blocked(var0, var4.at, var14, var10, var12)) {
               var4.at = var15;

               for (int var20 = 0; var20 < 8 && blocked(var0, var4.at, var14, var10, var12); var20++) {
                  V3 var17 = var4.at.subtract(var8.scale(0.3));
                  if (var17.distanceTo(var1) < 1.3) {
                     break;
                  }

                  var4.at = var17;
               }
            }
         }
      }
   }

   private static LyricsRenderer.Place at(LyricsRenderer.Shown var0) {
      return orbitBlend > 0.0F && var0.orbit != null ? var0.orbit : var0.place;
   }

   private static void orbit(LyricsRenderer.Shown var0, V3 var1, V3 var2, float var3, boolean var4) {
      float var5 = orbitAngle + var0.phase;
      float var6 = var4 ? 1.55F : 1.85F;
      double var7 = var4 ? 0.05 : (var0.index % 3 - 1) * 0.42 + 0.1;
      var7 += Math.sin(time * 1.3 + var0.phase) * 0.06;
      V3 var9 = var1.add(Math.cos(var5) * var6, var7, Math.sin(var5) * var6);
      if (var0.orbit == null) {
         var0.orbit = new LyricsRenderer.Place(var0.place.pos());
      }

      float var10 = Anim.easeInOutCubic(orbitBlend);
      V3 var11 = var0.place.pos();
      var0.orbit.at = var11.lerp(var9, var10);
      var0.orbit.size = var0.place.size + (0.42F - var0.place.size) * var10;
      var0.orbit.ready = false;
      var0.orbit.update(var2, var3, true);
   }

   private static void finish(LyricsRenderer.Shown var0, float var1) {
      var0.ended = 0.0F;
      TRAIL.add(var0);
      int var2 = 0;

      for (int var3 = TRAIL.size() - 1; var3 >= 0; var3--) {
         LyricsRenderer.Shown var4 = TRAIL.get(var3);
         if (++var2 > 6) {
            var4.ended = Math.max(var4.ended, var1);
         }
      }
   }

   private static void makeRoom(LyricsRenderer.Shown var0, LyricsSettings var1) {
      float var2 = 0.02F * var1.size.f() / 100.0F * var0.place.size;
      float var3 = (var0.height / 2.0F + 10.0F) * var2;
      if (!var0.place.floor) {
         double var4 = 1.6 * Math.max(1.0F, var0.place.size);

         for (LyricsRenderer.Shown var7 : TRAIL) {
            if (var7.place != var0.place && var7.place.at != null && !var7.place.floor && var7.place.pos().distanceTo(var0.place.at) < var4) {
               var7.place.liftTarget = var7.place.liftTarget + (var3 + var7.height / 2.0F * var2);
            }
         }

         if (title != null && title.pos().distanceTo(var0.place.at) < 1.6 && songAge < 5.5F) {
            title.liftTarget += var3;
         }
      }
   }

   private static int rgb(float var0, float var1, float var2) {
      return 0xFF000000
         | Math.round(Anim.clamp01(var0) * 255.0F) << 16
         | Math.round(Anim.clamp01(var1) * 255.0F) << 8
         | Math.round(Anim.clamp01(var2) * 255.0F);
   }

   private static void environment(Minecraft var0, V3 var1, float var2) {
      WorldClient var3 = var0.theWorld;
      if (var3 != null) {
         try {
            cloudY = var3.provider.getCloudHeight() + 0.33;
            Vec3 var4 = var3.getCloudColour(var2);
            float[] var5 = var3.provider.calcSunriseSunsetColors(var3.getCelestialAngle(var2), var2);
            Vec3 var6 = var3.getSkyColor(var0.renderViewEntity, var2);
            float var7 = var4 == null ? 1.0F : (float)(0.3 * var4.xCoord + 0.59 * var4.yCoord + 0.11 * var4.zCoord);
            float var8 = Anim.clamp01((var7 - 0.3F) / 0.55F);
            int var9 = Draw.mix(-4667137, -1, var8);
            float var10 = var5 == null ? 0.0F : Anim.clamp01(var5[3]);
            int var11 = var5 == null ? -24888 : Draw.mix(rgb(var5[0], var5[1], var5[2]), -24888, 0.55F);
            cloudTint = Draw.mix(var9, var11, var10 * 0.85F);
            cloudGlow = Math.max(1.0F - var8, var10 * 0.6F);
            if (var6 != null) {
               skyTint = rgb((float)var6.xCoord, (float)var6.yCoord, (float)var6.zCoord);
            }
         } catch (Throwable var12) {
         }

         LyricsDebug.raining = var3.isRaining();
         BlockPos var13 = new BlockPos(var1.x, var1.y, var1.z);
         outdoors = var3.getSavedLightValue(EnumSkyBlock.Sky, var13.getX(), var13.getY(), var13.getZ()) >= 12 || var3.canBlockSeeTheSky(var13.getX(), var13.getY(), var13.getZ());
         float var14 = 1.0F - var3.skylightSubtracted / 11.0F;
         brightScene = (outdoors ? 1.0F : 0.35F) * var14;
      }
   }

   private static int placement(LyricsSettings var0, Minecraft var1, V3 var2) {
      int var3 = var0.follow.get();
      calm = false;
      if (var3 != 5) {
         return var3;
      } else if (!outdoors) {
         calm = true;
         return 1;
      } else {
         return !(var2.y > cloudY - 28.0) && !(var1.thePlayer.rotationPitch < -32.0F) ? 3 : 4;
      }
   }

   private static LyricsRenderer.Place newPlace(int var0, Minecraft var1, V3 var2, V3 var3, V3 var4, LyricsSettings var5) {
      switch (var0) {
         case 0:
            return scatterPlace(var1.theWorld, var2, var3, var5);
         case 1:
         case 5:
         default:
            return new LyricsRenderer.Place(var4);
         case 2:
            return follow;
         case 3:
            return skyPlace(var2, var3, var5);
         case 4:
            return cloudPlace(var1, var2, var3);
         case 6:
            LyricsRenderer.Place var6 = scatterPlace(null, var2, var3, var5);
            var6.drift = true;
            var6.rel = var6.at.subtract(var2);
            var6.off = var6.rel;
            var6.baseYaw = driftYaw;
            return var6;
      }
   }

   private static V3 horizontal(V3 var0) {
      V3 var1 = new V3(var0.x, 0.0, var0.z);
      return var1.lengthSqr() < 1.0E-4 ? new V3(0.0, 0.0, 1.0) : var1.normalize();
   }

   private static void carry(V3 var0, float var1, LyricsSettings var2) {
      V3 var3 = lastCam == null ? null : var0.subtract(lastCam);
      lastCam = var0;
      // "Move with you": shift the lyrics by this share of the camera's movement, every frame
      float var14 = var2.moveWith.on() ? Anim.clamp01(var2.moveSpeed.f() / 100.0F) : 0.0F;
      if (var3 != null && var14 > 0.0F && var3.length() > 4.0) {
         var3 = null;
      }

      float var4 = 0.0F;
      if (var3 != null && var2.keepUp.on()) {
         double var5 = var3.length();
         double var7 = Math.sqrt(var3.x * var3.x + var3.z * var3.z) / Math.max(0.001, (double)var1);
         if (var5 > 4.0) {
            var3 = null;
         } else {
            var4 = Anim.clamp01((float)((var7 - 4.6) / 1.0));
         }
      }

      runK = runK + (var4 - runK) * (1.0F - (float)Math.exp(-var1 * 4.0F));
      Set var11 = Collections.newSetFromMap(new IdentityHashMap());
      ArrayList var6 = new ArrayList();
      if (current != null) {
         var6.add(current.place);
      }

      for (LyricsRenderer.Shown var8 : TRAIL) {
         var6.add(var8.place);
      }

      if (title != null) {
         var6.add(title);
      }

      float var13 = 1.0F - (float)Math.exp(-var1 * 7.0F);
      int var16 = 0;

      for (LyricsRenderer.Place var9 : (java.lang.Iterable<LyricsRenderer.Place>) var6) {
         if (var9 != null && var9 != follow && var11.add(var9) && var9.at != null) {
            if (var9.drift) {
               V3 var10 = turnY(var9.rel, driftYaw - var9.baseYaw);
               var9.off = var9.off.lerp(var10, var13);
               var9.at = var0.add(var9.off);
            } else if (var3 != null && Math.max(runK, var14) > 0.002F && var9.kind != 2 && (!var9.floor || var14 > 0.0F)) {
               float var15 = Math.max(runK, var14);
               var16++;
               // lyrics on the ground slide along it instead of lifting off
               var9.at = var9.at.add(var3.x * var15, var9.floor ? 0.0 : var3.y * var15, var3.z * var15);
            }
         }
      }

      LyricsDebug.moveWith = !var2.moveWith.on()
         ? "off"
         : String.format(java.util.Locale.ROOT, "%d%% · camera %.2f m/s · %d of %d lyric(s) moved", Math.round(var14 * 100.0F),
            var3 == null ? 0.0 : var3.length() / Math.max(0.001, (double)var1), var16, var6.size());
   }

   private static V3 turnY(V3 var0, double var1) {
      return new V3(var0.x * Math.cos(var1) + var0.z * Math.sin(var1), var0.y, -var0.x * Math.sin(var1) + var0.z * Math.cos(var1));
   }

   private static V3 turn(V3 var0, double var1) {
      return new V3(var0.x * Math.cos(var1) + var0.z * Math.sin(var1), 0.0, -var0.x * Math.sin(var1) + var0.z * Math.cos(var1));
   }

   private static LyricsRenderer.Place skyPlace(V3 var0, V3 var1, LyricsSettings var2) {
      skySide = -skySide;
      V3 var3 = turn(horizontal(var1), Math.toRadians(skySide * (4.0F + RNG.nextFloat() * 8.0F)));
      double var4 = 15.0 + (var2.distance.pick(RNG) - 3.5) * 2.0;
      double var6 = Math.toDegrees(Math.asin(Math.max(-1.0, Math.min(1.0, var1.y))));
      double var8 = Math.toRadians(Math.max(8.0, Math.min(50.0, var6 + 13.0 + RNG.nextFloat() * 6.0F)));
      LyricsRenderer.Place var10 = new LyricsRenderer.Place(var0.add(var3.scale(Math.cos(var8) * var4)).add(0.0, Math.sin(var8) * var4, 0.0));
      var10.kind = 1;
      var10.size = (float)(var4 / 3.5 * 1.05);
      var10.roll = (RNG.nextFloat() - 0.5F) * 6.0F;
      return var10;
   }

   private static LyricsRenderer.Place cloudPlace(Minecraft var0, V3 var1, V3 var2) {
      V3 var3 = turn(horizontal(var2), Math.toRadians((RNG.nextFloat() - 0.5F) * 40.0F));
      double var4 = cloudY + 2.0;
      double var6 = Math.max(40.0, Math.min(150.0, var0.gameSettings.renderDistanceChunks * 16 * 0.55));
      double var8 = Math.toDegrees(Math.asin(Math.max(-1.0, Math.min(1.0, var2.y))));
      LyricsRenderer.Place var10;
      if (Math.abs(var1.y - var4) < 10.0) {
         double var11 = 20.0;
         var10 = new LyricsRenderer.Place(var1.add(var3.scale(var11)).add(0.0, 1.5 + RNG.nextFloat() * 2.0F, 0.0));
         var10.size = (float)(var11 / 3.5 * 1.1);
      } else if (var1.y < var4) {
         double var23 = var4 - var1.y;
         double var13 = Math.toRadians(Math.max(28.0, Math.min(62.0, var8 + 22.0)));
         double var15 = Math.min(var23 / Math.sin(var13), var6);
         var10 = new LyricsRenderer.Place(var1.add(var3.scale(Math.cos(var13) * var15)).add(0.0, Math.sin(var13) * var15, 0.0));
         var10.size = (float)(var15 / 3.5 * 1.15);
      } else {
         double var24 = cloudY + 4.1;
         double var25 = var1.y - var24;
         double var26 = Math.toRadians(32.0);
         double var17 = var25 / Math.sin(var26);
         double var19 = Math.min(var17, var6);
         double var21 = var19 < var17 ? var1.y - Math.sin(var26) * var19 : var24;
         var10 = new LyricsRenderer.Place(var1.add(var3.scale(Math.cos(var26) * var19)).subtract(0.0, var1.y - var21, 0.0));
         var10.floor = true;
         var10.size = (float)(var19 / 3.5 * 1.15);
      }

      var10.kind = 2;
      var10.roll = (RNG.nextFloat() - 0.5F) * 5.0F;
      return var10;
   }

   private static void puff(Pose var0, float var1, float var2, float var3, int var4, float var5, float var6) {
      if (!(var5 <= 0.004F) && !(var3 <= 0.05F)) {
         if (hud) {
            HudLyrics.puff(var0.last(), var1, var2, var3, Draw.alpha(var4, var5));
         } else {
            int var7 = Draw.alpha(var4, var5);
            int var8 = Draw.alpha(var4, var5 * 0.55F);
            int var9 = var4 & 16777215;
            var0.pushPose();
            var0.translate(0.0F, 0.0F, var6);
            GlStateManager.pushMatrix();
            var0.last().glMul();
            GlStateManager.disableTexture2D();
            Tessellator var10 = Tessellator.getInstance();
            WorldRenderer var11 = var10.getWorldRenderer();
            GlStateManager.shadeModel(7425);
            var11.begin(7, DefaultVertexFormats.POSITION_COLOR);

            for (int var12 = 0; var12 < 14; var12++) {
               double var13 = var12 * Math.PI * 2.0 / 14.0;
               double var15 = (var12 + 1) * Math.PI * 2.0 / 14.0;
               float var17 = (float)Math.cos(var13);
               float var18 = (float)Math.sin(var13);
               float var19 = (float)Math.cos(var15);
               float var20 = (float)Math.sin(var15);
               float var21 = var1 + var17 * var3 * 0.5F;
               float var22 = var2 + var18 * var3 * 0.5F;
               float var23 = var1 + var19 * var3 * 0.5F;
               float var24 = var2 + var20 * var3 * 0.5F;
               float var25 = var1 + var17 * var3;
               float var26 = var2 + var18 * var3;
               float var27 = var1 + var19 * var3;
               float var28 = var2 + var20 * var3;
               vtx(var11, var1, var2, var7);
               vtx(var11, var21, var22, var8);
               vtx(var11, var23, var24, var8);
               vtx(var11, var23, var24, var8);
               vtx(var11, var23, var24, var8);
               vtx(var11, var21, var22, var8);
               vtx(var11, var25, var26, var9);
               vtx(var11, var27, var28, var9);
            }

            var10.draw();
            GlStateManager.shadeModel(7424);
            GlStateManager.enableTexture2D();
            GlStateManager.popMatrix();
            LyricsDebug.worldPiece();
            var0.popPose();
         }
      }
   }

   private static void vtx(WorldRenderer var0, float var1, float var2, int var3) {
      var0.pos(var1, var2, 0.0).color(var3 >> 16 & 0xFF, var3 >> 8 & 0xFF, var3 & 0xFF, var3 >>> 24 & 0xFF).endVertex();
   }

   private static void cloudSlab(Pose var0, float var1, float var2, int var3, float var4, float var5, float var6) {
      int var7 = Math.max(3, Math.round(var1 / 7.0F));

      for (int var8 = 0; var8 <= var7; var8++) {
         for (int var9 = 0; var9 < 2; var9++) {
            float var10 = (float)var8 / var7;
            float var11 = -var1 + var10 * 2.0F * var1 + (hash(var5 + var8 * 3.1F + var9) - 0.5F) * 6.0F + (float)Math.sin(time * 0.7F + var8 + var9) * 1.2F;
            float var12 = (var9 == 0 ? -var2 * 0.35F : var2 * 0.35F)
               + (hash(var5 * 2.0F + var8 * 1.7F + var9 * 5) - 0.5F) * 4.0F
               + (float)Math.cos(time * 0.6F + var8 * 1.3F) * 0.8F;
            float var13 = 1.0F - Math.abs(var10 * 2.0F - 1.0F);
            float var14 = var2 * (0.75F + 0.35F * hash(var5 + var8 * 7.7F + var9)) * (0.65F + 0.35F * var13) + var6 * 10.0F;
            var11 *= 1.0F + var6 * 0.6F;
            var12 -= var6 * 6.0F * hash(var8 + var9 * 3.3F);
            puff(var0, var11, var12, var14, var3, var4 * 0.42F * (1.0F - var6), -0.8F);
         }
      }
   }

   private static void drawCloudLine(
      Pose var0, V3 var1, LyricsRenderer.Shown var2, long var3, boolean var5, float var6, float var7, LyricsSettings var8, float var9, boolean var10
   ) {
      LyricsRenderer.Place var11 = at(var2);
      int var12 = var8.cloudStyle.get();
      int var13 = var2.words.size();
      float var14 = readNow;
      readNow = -1.0F;
      var0.pushPose();
      face(var0, var1, var11, 0.0F, var9);
      if (var5 && beat > 0.01F) {
         float var15 = 1.0F + 0.04F * beat;
         var0.scale(var15, var15, 1.0F);
      }

      float var40 = playingFade * var6;
      boolean var16 = var8.cloudTint.on();
      if (var12 == 2) {
         float var17 = var5 ? Anim.easeOutCubic(var2.age / 0.8F) : 1.0F;
         cloudSlab(
            var0,
            var2.halfWidth() + 10.0F,
            var2.height / 2.0F + 7.0F,
            var16 ? cloudTint : Draw.mix(-1, colorFor(var8, 0, 1), 0.25F),
            var40 * var17,
            var2.phase,
            var7
         );
      }

      for (LyricsRenderer.Placed var18 : var2.words) {
         long var19 = var3 - var18.word.start();
         if (var19 >= 0L) {
            float var21 = (float)Math.max(1L, var18.word.end() - var18.word.start());
            boolean var22 = var5 && (float)var19 < var21;
            int var23 = var16 ? cloudTint : colorFor(var8, var18.index, var13);
            float var24 = var18.index * 7.13F + var2.phase;
            float var25 = Anim.easeOutCubic(Anim.clamp01((float)var19 / 650.0F));
            float var26 = var40 * Anim.clamp01((float)var19 / 250.0F);
            float var27 = var18.sc * (0.85F + 0.15F * var25);
            float var28 = -(1.0F - var25) * 3.0F - var7 * 6.0F;
            float var29 = var8.glow.on() ? Math.min(1.0F, cloudGlow * 0.8F + (var22 ? 0.4F : 0.0F)) : 0.0F;
            if (var12 == 2) {
               int var42 = Draw.mix(var23, -7504, 0.4F);
               word(
                  var0,
                  var18.comp,
                  var18.width,
                  var18.cx,
                  var18.cy + var28,
                  var27,
                  0.0F,
                  Draw.mix(skyTint, -16777216, 0.15F),
                  var26 * var25 * (1.0F - var7),
                  Math.max(0.7F, var29),
                  0.0F,
                  var42,
                  var10
               );
            } else {
               Txt var30 = var18.comp;
               float var31 = var18.width;
               float var32 = var18.cx;
               if (var12 == 1) {
                  float var33 = Anim.clamp01((float)var19 / Math.max(260.0F, Math.min(var21, var18.text.length() * 70.0F)));
                  if (var7 > 0.0F || !var5) {
                     var33 = 1.0F;
                  }

                  int var34 = Math.max(1, (int)Math.ceil(var18.text.length() * var33));
                  var30 = Draw.lyric(var18.text.substring(0, Math.min(var34, var18.text.length())), var18.big, fontIdx);
                  var31 = var30.width();
                  float var35 = var18.cx - var18.width * var18.sc / 2.0F;
                  var32 = var35 + var31 * var18.sc / 2.0F;
                  if (var5 && var33 < 1.0F) {
                     float var36 = var35 + var31 * var18.sc;
                     puff(var0, var36, var18.cy, 2.2F, -1, 0.6F * var26, 0.2F);
                     mistTimer = mistTimer + frameDt;

                     while (mistTimer > 0.03F && MIST.size() < 160) {
                        mistTimer -= 0.03F;
                        LyricsRenderer.Mist var37 = new LyricsRenderer.Mist();
                        var37.place = var11;
                        var37.x = var36;
                        var37.y = var18.cy + (RNG.nextFloat() - 0.5F) * 3.0F;
                        var37.vx = (RNG.nextFloat() - 0.5F) * 4.0F;
                        var37.vy = (RNG.nextFloat() - 0.5F) * 2.0F;
                        var37.r = 2.2F;
                        var37.grow = 5.0F;
                        var37.life = 2.6F;
                        var37.alpha = 0.35F;
                        var37.color = var23;
                        MIST.add(var37);
                     }
                  }
               }

               int var43 = var12 == 1 ? 2 : 4;

               for (int var44 = 0; var44 < var43; var44++) {
                  float var46 = (hash(var24 + var44 * 1.9F) - 0.5F) * var31 * var27;
                  float var50 = (hash(var24 * 1.3F + var44 * 2.7F) - 0.5F) * 6.0F;
                  float var53 = (4.0F + hash(var24 + var44 * 5.1F) * 4.0F) * var18.sc * (0.6F + 0.4F * var25) + var7 * 8.0F;
                  var46 *= 1.0F + var7 * 1.5F;
                  var50 -= var7 * 5.0F * (0.5F + hash(var24 + var44));
                  puff(
                     var0,
                     var32 + var46,
                     var18.cy + var50 + (float)Math.sin(time * 0.9F + var24 + var44) * 0.6F,
                     var53,
                     var23,
                     0.16F * var26 * (1.0F - var7),
                     -0.6F
                  );
               }

               float var45 = (1.0F - var25) * 4.0F + var7 * 9.0F;

               for (int var48 = 0; var48 < 8; var48++) {
                  double var52 = var48 * Math.PI / 4.0 + var24;
                  float var38 = (float)Math.cos(var52) * (1.1F + var45);
                  float var39 = (float)Math.sin(var52) * (1.1F + var45) * 0.7F;
                  word(
                     var0,
                     var30,
                     var31,
                     var32 + var38,
                     var18.cy + var39 + var28,
                     var27 * (1.03F + var45 * 0.02F),
                     0.0F,
                     var23,
                     var26 * 0.12F * (1.0F - var7 * 0.6F),
                     0.0F,
                     0.0F,
                     var23,
                     var10
                  );
               }

               float var49 = var26 * (1.0F - var7) * (1.0F - var7);
               word(var0, var30, var31, var32, var18.cy + var28, var27, 0.0F, Draw.mix(var23, -1, 0.3F), var49, var29, 0.0F, var23, var10);
            }
         }
      }

      var0.popPose();
      readNow = var14;
   }

   private static void mist(Pose var0, V3 var1, float var2, float var3) {
      Iterator var4 = MIST.iterator();

      while (var4.hasNext()) {
         LyricsRenderer.Mist var5 = (LyricsRenderer.Mist)var4.next();
         var5.age += var2;
         if (var5.age >= var5.life) {
            var4.remove();
         } else {
            var5.x = var5.x + var5.vx * var2;
            var5.y = var5.y + var5.vy * var2;
            float var6 = var5.age / var5.life;
            float var7 = var5.alpha * (1.0F - var6) * (1.0F - var6) * playingFade * Anim.clamp01(var5.age / 0.15F);
            var0.pushPose();
            face(var0, var1, var5.place, 0.0F, var3);
            puff(var0, var5.x, var5.y, var5.r + var5.grow * var6, var5.color, var7, -0.5F);
            var0.popPose();
         }
      }
   }

   private static void battleHits(Minecraft var0, V3 var1, LyricsRenderer.Shown var2, long var3, LyricsSettings var5, float var6, float var7) {
      if (var2.index != lastBattleLine) {
         lastBattleLine = var2.index;
         lastBattleHit = -1;
      }

      int var8 = var2.words.size();

      for (LyricsRenderer.Placed var10 : var2.words) {
         long var11 = var3 - var10.word.start();
         if (var11 >= 0L && var10.index > lastBattleHit) {
            lastBattleHit = var10.index;
            if (var11 <= 600L) {
               spawnBattle(var0, var1, var10, colorFor(var5, var10.index, var8), var5, var6, var7);
            }
         }
      }
   }

   private static void spawnBattle(Minecraft var0, V3 var1, LyricsRenderer.Placed var2, int var3, LyricsSettings var4, float var5, float var6) {
      V3 var7 = V3.of(var0.thePlayer.getLook(var6));
      V3 var8 = target != null ? V3.of(Compat.getPositionEyes(target, var6)).add(0.0, -0.25, 0.0) : var1.add(var7.scale(4.5));
      V3 var9 = var8.subtract(var1);
      double var10 = var9.length();
      if (var10 < 1.5) {
         var8 = var1.add(var7.scale(3.0));
         var9 = var8.subtract(var1);
         var10 = 3.0;
      }

      V3 var12 = var9.normalize();
      V3 var13 = var12.cross(new V3(0.0, 1.0, 0.0));
      var13 = var13.lengthSqr() < 1.0E-4 ? new V3(1.0, 0.0, 0.0) : var13.normalize();
      V3 var14 = var13.cross(var12).normalize();
      int var15 = var2.index % 2 == 0 ? 1 : -1;
      if (RNG.nextFloat() < 0.25F) {
         var15 = -var15;
      }

      double var16 = Math.max(0.8, var10 / 4.5);
      V3 var18 = var8.add(var13.scale(var15 * (0.95 + RNG.nextDouble() * 1.25) * var16))
         .add(var14.scale((-0.35 + RNG.nextDouble() * 1.55) * var16))
         .subtract(var12.scale(0.8));
      double var19 = Math.cos(Math.toRadians(10.0));

      for (int var21 = 0; var21 < 8 && var18.subtract(var1).normalize().dot(var7) > var19; var21++) {
         var18 = var18.add(var13.scale(var15 * 0.45 * var16));
      }

      ArrayList var27 = new ArrayList();
      if (var0.theWorld != null) {
         for (EntityPlayer var23 : var0.theWorld.playerEntities) {
            if (var23 != var0.thePlayer) {
               var27.add(var23.boundingBox.expand(0.35, 0.35, 0.35));
            }
         }
      }

      if (target != null) {
         var27.add(target.boundingBox.expand(0.35, 0.35, 0.35));
      }

      for (int var28 = 0; var28 < 6; var28++) {
         boolean var30 = false;

         for (AxisAlignedBB var25 : (java.lang.Iterable<AxisAlignedBB>) var27) {
            if (var25.isVecInside(var18.mc())) {
               var30 = true;
            }
         }

         if (!var30) {
            break;
         }

         var18 = var18.add(var13.scale(var15 * 0.6));
      }

      LyricsRenderer.BattleWord var29 = new LyricsRenderer.BattleWord();
      var29.place = new LyricsRenderer.Place(var18);
      var29.place.size = (float)(var18.distanceTo(var1) / 3.5 * (var2.big ? 1.9 : 1.3));
      var29.comp = Draw.lyric(var2.text, true, fontIdx == 3 ? 3 : (fontIdx == 1 ? 1 : 2));
      var29.width = var29.comp.width();
      var29.life = var2.big ? 1.7F : 1.25F;
      var29.roll = var15 * (6.0F + RNG.nextFloat() * 10.0F);
      var29.color = var3;
      var29.big = var2.big;
      BATTLE.add(var29);

      while (BATTLE.size() > 9) {
         BATTLE.remove(0);
      }

      boolean var31 = var4.intensity.get() == 2;
      if (var2.big || var31) {
         impact = Math.max(impact, var2.big ? 1.0F : 0.45F);
      }

      if (var2.big) {
         flash = Math.max(flash, 0.8F);
      }

      if (var4.sparkles.on()) {
         burst(var29.place, 0.0F, 0.0F, var29.width, var3, var2.big ? Math.round(10.0F * Math.max(0.6F, var5)) : (var31 ? 4 : 2), var5);
      }
   }

   private static void battle(Pose var0, V3 var1, float var2, LyricsSettings var3, float var4, float var5, boolean var6) {
      Iterator var7 = BATTLE.iterator();

      while (var7.hasNext()) {
         LyricsRenderer.BattleWord var8 = (LyricsRenderer.BattleWord)var7.next();
         var8.age += var2;
         float var9 = var8.age - var8.life;
         if (var9 > 0.32F) {
            var7.remove();
         } else {
            var8.place.ready = false;
            var8.place.update(var1, var2, true);
            float var10 = Anim.clamp01(var8.age / 0.24F);
            float var11 = 2.6F + -1.5999999F * Anim.easeOutBack(var10);
            float var12 = var9 > 0.0F ? var9 / 0.32F : 0.0F;
            var11 *= (1.0F - 0.35F * var12) * (1.0F + 0.08F * beat * Math.min(1.4F, var5));
            float var13 = Anim.clamp01(var8.age / 0.06F) * (1.0F - var12) * playingFade;
            float var14 = var9 > 0.0F ? -var12 * var12 * 14.0F : (1.0F - Anim.easeOutCubic(var10)) * -6.0F;
            float var15 = var3.chroma.on() ? (1.0F - var10) * 3.2F * var5 + var12 * 3.0F : 0.0F;
            float var16 = var3.glow.on() ? (var8.big ? 1.0F : 0.7F) * (1.0F - 0.4F * Anim.clamp01(var8.age / var8.life)) : 0.0F;
            int var17 = Draw.mix(-1, var8.color, Anim.easeOutCubic(var8.age / 0.3F));
            var0.pushPose();
            face(var0, var1, var8.place, 0.0F, var4);
            if (var3.impact.on() && impact > 0.02F) {
               float var18 = impact * var5 * 1.4F;
               var0.translate((float)Math.sin(time * 71.0F + var8.roll) * var18, (float)Math.cos(time * 53.0F) * var18 * 0.7F, 0.0F);
            }

            word(var0, var8.comp, var8.width, 0.0F, var14, var11, var8.roll * (0.6F + 0.4F * (1.0F - var10)), var17, var13, var16, var15, var8.color, var6);
            var0.popPose();
         }
      }
   }

   private static void burst(LyricsRenderer.Place var0, float var1, float var2, float var3, int var4, int var5, float var6) {
      for (int var7 = 0; var7 < var5 && SPARKS.size() < 90; var7++) {
         LyricsRenderer.Spark var8 = new LyricsRenderer.Spark();
         var8.place = var0;
         var8.x = var1 + (RNG.nextFloat() - 0.5F) * var3;
         var8.y = var2 + (RNG.nextFloat() - 0.5F) * 6.0F;
         double var9 = RNG.nextDouble() * Math.PI * 2.0;
         float var11 = (25.0F + RNG.nextFloat() * 45.0F) * Math.max(0.7F, var6);
         var8.vx = (float)Math.cos(var9) * var11;
         var8.vy = (float)Math.sin(var9) * var11 - 25.0F;
         var8.life = 0.5F + RNG.nextFloat() * 0.5F;
         var8.size = 0.45F + RNG.nextFloat() * 0.5F;
         var8.spin = (RNG.nextFloat() - 0.5F) * 400.0F;
         var8.color = RNG.nextFloat() < 0.35F ? -1 : var4;
         var8.glyph = RNG.nextFloat() < 0.6F ? "✦" : "•";
         SPARKS.add(var8);
      }
   }

   private static LyricsRenderer.Shown layout(Lyrics.Line var0, int var1, LyricsRenderer.Place var2) {
      float var3 = var2.kind == 1 ? 1.55F : 1.25F;
      float var4 = var2.kind == 1 ? 0.82F : 1.0F;
      float var5 = var2.kind == 1 ? 14.95F : 13.0F;
      List var6 = var0.words();
      int var7 = var6.size();
      boolean[] var8 = new boolean[var7];
      int var9 = 0;

      for (int var10 = 0; var10 < var7 && var9 < 2; var10++) {
         Lyrics.Word var11 = (Lyrics.Word)var6.get(var10);
         String var12 = var11.text().replaceAll("[^\\p{L}\\p{N}]", "");
         boolean var13 = var12.length() >= 2 && var12.equals(var12.toUpperCase()) && !var12.equals(var12.toLowerCase());
         boolean var14 = var11.end() - var11.start() >= 750L && var12.length() >= 3;
         boolean var15 = var10 == var7 - 1 && var7 >= 3 && var12.length() >= 4;
         if (var11.text().contains("!") || var13 || var14 || var15) {
            var8[var10] = true;
            var9++;
         }
      }

      ArrayList var23 = new ArrayList();
      ArrayList var24 = new ArrayList();
      int var25 = 0;
      int[] var26 = new int[var7];
      Txt[] var27 = new Txt[var7];

      for (int var28 = 0; var28 < var7; var28++) {
         var27[var28] = Draw.lyric(((Lyrics.Word)var6.get(var28)).text(), var8[var28], fontIdx);
         var26[var28] = Math.round(var27[var28].width() * (var8[var28] ? var3 : var4));
         int var16 = (var24.isEmpty() ? 0 : 4) + var26[var28];
         if (!var24.isEmpty() && var25 + var16 > 200) {
            var23.add(var24);
            var24 = new ArrayList();
            var25 = 0;
            var16 = var26[var28];
         }

         var24.add(var28);
         var25 += var16;
      }

      if (!var24.isEmpty()) {
         var23.add(var24);
      }

      ArrayList var29 = new ArrayList();
      float var30 = -(var23.size() - 1) * var5 / 2.0F;

      for (int var17 = 0; var17 < var23.size(); var17++) {
         List var18 = (List)var23.get(var17);
         int var19 = -4;

         for (int var21 : (java.lang.Iterable<Integer>) var18) {
            var19 += var26[var21] + 4;
         }

         float var31 = -var19 / 2.0F;

         for (int var22 : (java.lang.Iterable<Integer>) var18) {
            var29.add(
               new LyricsRenderer.Placed(
                  (Lyrics.Word)var6.get(var22),
                  var27[var22],
                  ((Lyrics.Word)var6.get(var22)).text(),
                  var31 + var26[var22] / 2.0F,
                  var30 + var17 * var5,
                  var27[var22].width(),
                  var22,
                  var8[var22],
                  var8[var22] ? var3 : var4
               )
            );
            var31 += var26[var22] + 4;
         }
      }

      return new LyricsRenderer.Shown(var1, var29, var23.size() * var5, var2);
   }

   private static int colorFor(LyricsSettings var0, int var1, int var2) {
      switch (var0.colorMode.get()) {
         case 0:
            return var0.color.argb();
         case 1:
         default:
            return Draw.mix(var0.color.argb(), var0.color2.argb(), var2 <= 1 ? 0.0F : (float)var1 / (var2 - 1));
         case 2:
            return Draw.hsv((time * 0.12F + var1 * 0.08F) % 1.0F, 0.5F, 1.0F);
         case 3:
            int var3 = LyricsService.INSTANCE.albumColor();
            return var3 == 0
               ? Draw.mix(var0.color.argb(), var0.color2.argb(), var2 <= 1 ? 0.0F : (float)var1 / (var2 - 1))
               : Draw.mix(var3, Draw.mix(var3, -1, 0.55F), var2 <= 1 ? 0.0F : (float)var1 / (var2 - 1));
      }
   }

   private static void drawLine(
      Pose var0, V3 var1, LyricsRenderer.Shown var2, long var3, boolean var5, float var6, LyricsSettings var7, float var8, float var9, boolean var10
   ) {
      if (at(var2).kind == 2) {
         drawCloudLine(var0, var1, var2, var3, var5, var6, 0.0F, var7, var8, var10);
      } else {
         int var11 = var7.style.get();
         int var12 = var2.words.size();
         boolean var13 = at(var2).kind == 1;
         var0.pushPose();
         face(var0, var1, at(var2), 0.0F, var8);
         if (var5 && beat > 0.01F) {
            float var14 = 1.0F + 0.06F * beat * Math.min(1.4F, var9);
            var0.scale(var14, var14, 1.0F);
         }

         if (var5 && var7.impact.on() && impact > 0.02F) {
            float var36 = impact * var9 * 1.8F;
            var0.translate((float)Math.sin(time * 71.0F) * var36, (float)Math.cos(time * 53.0F) * var36 * 0.7F, 0.0F);
         }

         float var37 = playingFade * var6;

         for (LyricsRenderer.Placed var16 : var2.words) {
            long var17 = var3 - var16.word.start();
            float var19 = (float)Math.max(1L, var16.word.end() - var16.word.start());
            float var20 = Anim.clamp01((float)var17 / var19);
            if (var5 && var17 >= 0L && var16.index > lastHit) {
               lastHit = var16.index;
               if (var17 < 350L) {
                  onHit(var2, var16, var7, var9, colorFor(var7, var16.index, var12));
               }
            }

            int var21 = colorFor(var7, var16.index, var12);
            float var22 = var16.sc;
            boolean var23 = var5 && var17 >= 0L && var20 < 1.0F;
            var0.pushPose();
            if (var13) {
               var0.translate(0.0F, 0.0F, (var16.big ? 9.0F : -4.0F - var16.index % 3 * 4.0F) * (1.0F - orbitBlend));
            }

            switch (var11) {
               case 1:
                  float var44 = Anim.clamp01((var2.age - var16.index * 0.035F) / 0.35F);
                  float var51 = (1.0F - Anim.easeOutBack(var44)) * 7.0F;
                  int var58 = var17 < 0L ? Draw.alpha(-1, 0.55F) : (var23 ? Draw.mix(Draw.alpha(-1, 0.85F), var21, Anim.easeOutCubic(var20 * 1.5F)) : var21);
                  float var65 = var23 ? 1.0F + 0.2F * (float)Math.sin(var20 * Math.PI) * Math.min(1.3F, var9) : 1.0F;
                  word(
                     var0,
                     var16.comp,
                     var16.width,
                     var16.cx,
                     var16.cy + var51 - (var65 - 1.0F) * 6.0F,
                     var22 * var65,
                     0.0F,
                     var58,
                     var44 * var37,
                     var7.glow.on() && var23 ? 1.0F : 0.0F,
                     0.0F,
                     var21,
                     var10
                  );
                  break;
               case 2:
                  if (var17 < 0L) {
                     break;
                  }

                  float var43 = Math.min(var19, var16.text.length() * 55.0F);
                  int var50 = Math.max(1, (int)Math.ceil(var16.text.length() * Anim.clamp01((float)var17 / var43)));
                  String var57 = var16.text.substring(0, Math.min(var50, var16.text.length()));
                  Txt var64 = Draw.lyric(var57, var16.big, fontIdx);
                  float var71 = var64.width();
                  float var77 = var16.cx - var16.width * var22 / 2.0F;
                  boolean var81 = var50 < var16.text.length();
                  int var85 = var23 ? var21 : Draw.mix(-1, var21, var16.big ? 1.0F : 0.3F);
                  float var87 = var7.chroma.on() && var81 ? 0.9F * var9 : 0.0F;
                  word(
                     var0,
                     var64,
                     var71,
                     var77 + var71 * var22 / 2.0F,
                     var16.cy,
                     var22,
                     0.0F,
                     var85,
                     var37,
                     var7.glow.on() && var23 ? 0.8F : 0.0F,
                     var87,
                     var21,
                     var10
                  );
                  if (var23 && ((int)(time * 4.0F) % 2 == 0 || var81)) {
                     var0.pushPose();
                     var0.translate(var77 + var71 * var22 + 1.0F, var16.cy - 4.0F, 0.1F);
                     text(var0, 0.0F, 0.0F, Draw.seq("▏"), false, var10, Draw.alpha(var21, var37));
                     var0.popPose();
                  }
                  break;
               case 3:
                  float var42 = Anim.clamp01((var2.age - var16.index * 0.04F) / 0.4F);
                  float var49 = var17 >= 0L ? (float)Math.sin(time * 5.0F + var16.index * 0.7F) * 2.2F * var9 : 0.0F;
                  float var56 = var23 ? -((float)Math.sin(var20 * Math.PI)) * 6.0F * var9 : 0.0F;
                  int var63 = var17 < 0L ? Draw.alpha(-1, 0.4F) : var21;
                  word(
                     var0,
                     var16.comp,
                     var16.width,
                     var16.cx,
                     var16.cy + var49 + var56 + (1.0F - Anim.easeOutCubic(var42)) * 5.0F,
                     var22 * (var23 ? 1.1F : 1.0F),
                     var23 ? (float)Math.sin(var20 * Math.PI * 2.0) * 6.0F : 0.0F,
                     var63,
                     var42 * var37,
                     var7.glow.on() && var23 ? 1.0F : 0.0F,
                     0.0F,
                     var21,
                     var10
                  );
                  break;
               case 4:
                  if (var17 >= 0L) {
                     float var41 = Anim.clamp01((float)var17 / 460.0F);
                     float var48 = -(1.0F - bounce(var41)) * 20.0F * Math.max(0.7F, var9);
                     float var55 = var41 > 0.35F && var41 < 0.6F ? 1.0F - 0.12F * (float)Math.sin((var41 - 0.35F) / 0.25F * Math.PI) : 1.0F;
                     float var62 = var22 * (var23 ? 1.0F + 0.05F * (float)Math.sin(var20 * Math.PI) * var9 : 1.0F);
                     int var70 = !var23 && !var16.big ? Draw.mix(-1, var21, 0.35F) : var21;
                     float var76 = var7.glow.on() ? (var23 ? 0.9F : 0.0F) * (var5 ? 1.0F : 0.6F) : 0.0F;
                     var0.pushPose();
                     var0.translate(var16.cx, var16.cy + var48, 0.0F);
                     var0.scale(1.0F / var55, var55, 1.0F);
                     var0.translate(-var16.cx, -var16.cy, 0.0F);
                     word(
                        var0,
                        var16.comp,
                        var16.width,
                        var16.cx,
                        var16.cy,
                        var62,
                        0.0F,
                        var70,
                        Anim.clamp01((float)var17 / 90.0F) * var37,
                        var76,
                        0.0F,
                        var21,
                        var10
                     );
                     var0.popPose();
                  }
                  break;
               case 5:
                  if (var17 < 0L) {
                     break;
                  }

                  float var40 = Anim.clamp01((float)var17 / 300.0F);
                  String var47 = var16.text;
                  Txt var54 = var16.comp;
                  float var61 = var16.width;
                  if (var40 < 1.0F) {
                     int var68 = (int)Math.floor(var47.length() * var40);
                     StringBuilder var74 = new StringBuilder(var47.substring(0, var68));

                     for (int var79 = var68; var79 < var47.length(); var79++) {
                        char var83 = var47.charAt(var79);
                        var74.append(
                           Character.isWhitespace(var83)
                              ? var83
                              : "#%&@$*!?<>/\\=+".charAt(Math.floorMod((int)(time * 30.0F) * 7 + var79 * 13 + var16.index * 31, "#%&@$*!?<>/\\=+".length()))
                        );
                     }

                     var54 = Draw.lyric(var74.toString(), var16.big, fontIdx);
                     var61 = var54.width();
                  }

                  float var69 = hash(var16.index * 7.1F + (float)Math.floor(time * 18.0F)) < (var23 ? 0.12F : 0.03F) * var9 ? 1.0F : 0.0F;
                  float var75 = ((1.0F - var40) * 3.0F + var69 * 2.0F) * var9 * (hash(var16.index + time * 40.0F) - 0.5F) * 2.0F;
                  float var80 = (1.0F - var40) * 1.5F * var9 * (hash(var16.index * 3.3F + time * 37.0F) - 0.5F) * 2.0F;
                  float var84 = var7.chroma.on() ? ((1.0F - var40) * 2.8F + var69 * 1.6F) * var9 : 0.0F;
                  int var86 = !var23 && !var16.big ? Draw.mix(-1, var21, 0.4F) : var21;
                  float var88 = var7.glow.on() && var23 ? 0.8F : 0.0F;
                  word(
                     var0,
                     var54,
                     var61,
                     var16.cx + var75,
                     var16.cy + var80,
                     var22,
                     0.0F,
                     var86,
                     Anim.clamp01((float)var17 / 50.0F) * var37,
                     var88,
                     var84,
                     var21,
                     var10
                  );
                  break;
               case 6:
                  float var39 = Anim.clamp01((var2.age - var16.index * 0.06F) / 0.7F);
                  float var46 = (1.0F - Anim.easeOutCubic(var39)) * 9.0F;
                  float var53 = var17 < 0L ? 0.0F : Anim.easeOutCubic(Anim.clamp01((float)var17 / 260.0F));
                  int var60 = Draw.mix(Draw.alpha(-1, 0.5F), !var23 && !var16.big ? Draw.mix(-1, var21, 0.55F) : var21, var53);
                  float var67 = var22 * (1.0F + (var23 ? 0.04F * (float)Math.sin(var20 * Math.PI) : 0.0F));
                  float var73 = var7.glow.on() && var23 ? 0.6F : 0.0F;
                  word(var0, var16.comp, var16.width, var16.cx, var16.cy + var46, var67, 0.0F, var60, var39 * var37, var73, 0.0F, var21, var10);
                  break;
               case 7:
                  if (var17 >= 0L) {
                     float var38 = Anim.clamp01((float)var17 / 320.0F);
                     float var45 = 1.0F - (float)Math.pow(2.0, -10.0F * var38);
                     float var52 = (var16.big ? 3.6F : 2.8F) * Math.max(0.8F, Math.min(1.3F, var9));
                     float var59 = (var52 + (1.0F - var52) * var45) * var22 * (var23 ? 1.06F : 1.0F);
                     float var66 = Anim.clamp01((float)var17 / 180.0F) * var37;
                     int var72 = !var23 && !var16.big ? Draw.mix(-1, var21, 0.3F) : var21;
                     float var78 = var7.glow.on() ? (var23 ? 1.0F : (1.0F - var45) * 0.8F) * (var5 ? 1.0F : 0.6F) : 0.0F;
                     float var82 = var7.chroma.on() ? (1.0F - var45) * 2.2F * var9 : 0.0F;
                     word(var0, var16.comp, var16.width, var16.cx, var16.cy, var59, 0.0F, var72, var66, var78, var82, var21, var10);
                  }
                  break;
               default:
                  if (var17 >= 0L) {
                     float var24 = Anim.clamp01((float)var17 / (var16.big ? 340.0F : 240.0F));
                     float var25 = Anim.easeOutBack(var24);
                     float var26 = Anim.easeOutCubic(var24);
                     float var27 = var16.big ? 2.4F : 1.75F;
                     float var28 = (var27 + (1.0F - var27) * var25) * var22;
                     if (var23) {
                        var28 *= 1.0F + 0.06F * (float)Math.sin(var20 * Math.PI) * var9;
                     }

                     float var29 = Anim.clamp01((float)var17 / 70.0F) * var37;
                     float var30 = (1.0F - var26) * -8.0F * var9;
                     float var31 = (1.0F - var26) * (var16.index % 2 == 0 ? 1 : -1) * 13.0F * var9;
                     float var32 = var7.chroma.on() ? (1.0F - var24) * 3.5F * var9 + (var16.big && var23 ? 0.5F * var9 : 0.0F) : 0.0F;
                     int var33 = !var23 && !var16.big ? Draw.mix(-1, var21, 0.3F) : var21;
                     int var34 = Draw.mix(-1, var33, Anim.easeOutCubic((float)var17 / 220.0F));
                     float var35 = var7.glow.on() ? (var23 ? 1.0F : (var16.big ? 0.55F : 0.0F)) * (var5 ? 1.0F : 0.6F) : 0.0F;
                     word(var0, var16.comp, var16.width, var16.cx, var16.cy + var30, var28, var31, var34, var29, var35, var32, var21, var10);
                  }
            }

            var0.popPose();
         }

         var0.popPose();
      }
   }

   private static void onHit(LyricsRenderer.Shown var0, LyricsRenderer.Placed var1, LyricsSettings var2, float var3, int var4) {
      boolean var5 = var2.intensity.get() == 2;
      if (var1.big) {
         impact = Math.max(impact, 1.0F);
         flash = Math.max(flash, 1.0F);
      } else if (var5 || var2.style.get() == 0) {
         impact = Math.max(impact, var5 ? 0.4F : 0.18F);
      }

      if (var2.sparkles.on()) {
         int var6 = var1.big ? Math.round(9.0F * Math.max(0.6F, var3)) : (var5 ? 3 : 0);

         for (int var7 = 0; var7 < var6 && SPARKS.size() < 90; var7++) {
            LyricsRenderer.Spark var8 = new LyricsRenderer.Spark();
            var8.place = at(var0);
            var8.x = var1.cx + (RNG.nextFloat() - 0.5F) * var1.width;
            var8.y = var1.cy + (RNG.nextFloat() - 0.5F) * 6.0F;
            double var9 = RNG.nextDouble() * Math.PI * 2.0;
            float var11 = (25.0F + RNG.nextFloat() * 45.0F) * Math.max(0.7F, var3);
            var8.vx = (float)Math.cos(var9) * var11;
            var8.vy = (float)Math.sin(var9) * var11 - 25.0F;
            var8.life = 0.5F + RNG.nextFloat() * 0.5F;
            var8.size = 0.45F + RNG.nextFloat() * 0.5F;
            var8.spin = (RNG.nextFloat() - 0.5F) * 400.0F;
            var8.color = RNG.nextFloat() < 0.35F ? -1 : var4;
            var8.glyph = RNG.nextFloat() < 0.6F ? "✦" : "•";
            SPARKS.add(var8);
         }
      }
   }

   private static void drawLeaving(Pose var0, V3 var1, LyricsRenderer.Shown var2, float var3, LyricsSettings var4, float var5, float var6, boolean var7) {
      int var8 = var2.words.size();
      float var9 = var4.follow.get() != 2 ? 0.55F : 0.9F;
      var0.pushPose();
      face(var0, var1, at(var2), 0.0F, var5);

      for (LyricsRenderer.Placed var11 : var2.words) {
         float var12 = Anim.clamp01((var3 - var11.index * 0.025F) / 0.45F);
         float var13 = var12 * var12;
         float var14 = -var13 * (12 + var11.index % 3 * 4) * (0.6F + 0.4F * var6);
         float var15 = var11.cx * var13 * 0.35F;
         float var16 = (var11.index % 2 == 0 ? 1 : -1) * var13 * 18.0F * var6;
         float var17 = (1.0F - 0.3F * var13) * var11.sc;
         float var18 = (1.0F - var12) * var9 * playingFade;
         int var19 = colorFor(var4, var11.index, var8);
         int var20 = var11.big ? var19 : Draw.mix(-1, var19, 0.3F);
         float var21 = var4.chroma.on() ? var13 * 3.5F * var6 : 0.0F;
         word(var0, var11.comp, var11.width, var11.cx + var15, var11.cy + var14, var17, var16, var20, var18, 0.0F, var21, var19, var7);
      }

      var0.popPose();
   }

   private static void titleCard(Pose var0, V3 var1, NowPlaying var2, LyricsSettings var3, LyricsRenderer.Place var4, float var5, boolean var6) {
      float var7 = songAge;
      float var8 = Anim.clamp01((5.5F - var7) / 0.7F);
      int var9 = var3.color.argb();
      int var10 = var3.colorMode.get() == 0 ? var9 : var3.color2.argb();
      String var11 = Draw.trim(var2.title(), 180);
      float var12 = (1.0F - Anim.easeOutCubic(var7 / 1.1F)) * 5.0F;
      int[] var13 = var11.codePoints().toArray();
      float var14 = Draw.lyric(var11, true, fontIdx).width() + var12 * Math.max(0, var13.length - 1);
      var0.pushPose();
      face(var0, var1, var4, 0.9F, var5);
      var0.scale(1.6F, 1.6F, 1.0F);
      float var15 = -var14 / 2.0F;

      for (int var16 = 0; var16 < var13.length; var16++) {
         String var17 = new String(Character.toChars(var13[var16]));
         float var18 = Anim.clamp01((var7 - var16 * 0.03F) / 0.3F);
         float var19 = (1.0F - Anim.easeOutBack(var18)) * 6.0F;
         int var20 = Draw.mix(-1, Draw.mix(var9, var10, var13.length <= 1 ? 0.0F : (float)var16 / (var13.length - 1)), 0.25F);
         Txt var21 = Draw.lyric(var17, true, fontIdx);
         text(var0, var15, -4.0F + var19, var21, true, var6, Draw.alpha(var20, var18 * var8));
         var15 += var21.width() + var12;
      }

      var0.popPose();
      float var22 = Anim.easeOutCubic((var7 - 0.25F) / 0.8F);
      String var23 = Draw.trim(var2.artist().toUpperCase(), 200);
      float var24 = Draw.width(var23) + 24.0F;
      var0.pushPose();
      face(var0, var1, var4, 0.62F, var5);
      quad(var0, -var24 / 2.0F * var22, -0.6F, var24 / 2.0F * var22, 0.6F, Draw.alpha(var9, 0.9F * var8));
      float var25 = Anim.clamp01((var7 - 0.45F) / 0.4F) * var8;
      text(var0, -Draw.width(var23) / 2.0F, 4.0F + (1.0F - Anim.easeOutCubic(var25)) * 4.0F, Draw.seq(var23), false, var6, Draw.alpha(var9, var25));
      var0.popPose();
   }

   private static void notes(Pose var0, V3 var1, LyricsRenderer.Place var2, LyricsSettings var3, float var4, float var5, boolean var6) {
      if (!(var5 <= 0.01F)) {
         String[] var7 = new String[]{"♪", "♫", "♪"};
         var0.pushPose();
         face(var0, var1, var2, 0.0F, var4 * 1.4F);

         for (int var8 = 0; var8 < var7.length; var8++) {
            float var9 = (float)Math.sin(time * 4.0F + var8 * 1.1F) * 3.0F;
            float var10 = 0.6F + 0.4F * (float)Math.sin(time * 4.0F + var8 * 1.1F + 1.0F);
            int var11 = colorFor(var3, var8, var7.length);
            float var12 = (var8 - 1) * 14 - Draw.width(var7[var8]) / 2.0F;
            text(var0, var12, -4.0F + var9, Draw.seq(var7[var8]), true, var6, Draw.alpha(var11, var5 * var10 * playingFade));
         }

         var0.popPose();
      }
   }

   private static void countdown(Pose var0, V3 var1, LyricsRenderer.Place var2, LyricsSettings var3, float var4, float var5, boolean var6) {
      var0.pushPose();
      face(var0, var1, var2, 0.0F, var4 * 1.5F);

      for (int var7 = 0; var7 < 3; var7++) {
         float var8 = Anim.easeOutBack(Anim.clamp01(var5 - var7));
         if (!(var8 <= 0.01F)) {
            var0.pushPose();
            var0.translate((var7 - 1) * 9, 0.0F, 0.0F);
            var0.scale(var8, var8, 1.0F);
            text(var0, -Draw.width("•") / 2.0F, -4.0F, Draw.seq("•"), true, var6, Draw.alpha(colorFor(var3, var7, 3), Math.min(1.0F, var8)));
            var0.popPose();
         }
      }

      var0.popPose();
   }

   private static void sparks(Pose var0, V3 var1, float var2, float var3, boolean var4) {
      Iterator var5 = SPARKS.iterator();

      while (var5.hasNext()) {
         LyricsRenderer.Spark var6 = (LyricsRenderer.Spark)var5.next();
         var6.age += var2;
         if (var6.age >= var6.life) {
            var5.remove();
         } else {
            var6.x = var6.x + var6.vx * var2;
            var6.y = var6.y + var6.vy * var2;
            var6.vy += 70.0F * var2;
            var6.vx = var6.vx * (float)Math.exp(-var2 * 2.0F);
            float var7 = var6.age / var6.life;
            var0.pushPose();
            face(var0, var1, var6.place, 0.0F, var3);
            var0.translate(var6.x, var6.y, 0.3F);
            var0.rotateZDeg(var6.spin * var6.age);
            float var8 = var6.size * (1.0F - var7 * 0.5F);
            var0.scale(var8, var8, 1.0F);
            Txt var9 = Draw.seq(var6.glyph);
            text(var0, -var9.width() / 2.0F, -4.0F, var9, false, var4, Draw.alpha(var6.color, (1.0F - var7 * var7) * playingFade));
            var0.popPose();
         }
      }
   }

   private static float bounce(float var0) {
      float var1 = 7.5625F;
      float var2 = 2.75F;
      if (var0 < 1.0F / var2) {
         return var1 * var0 * var0;
      } else if (var0 < 2.0F / var2) {
         float var5;
         return var1 * (var5 = var0 - 1.5F / var2) * var5 + 0.75F;
      } else {
         float var3;
         float var4;
         return var0 < 2.5F / var2 ? var1 * (var3 = var0 - 2.25F / var2) * var3 + 0.9375F : var1 * (var4 = var0 - 2.625F / var2) * var4 + 0.984375F;
      }
   }

   private static float hash(float var0) {
      float var1 = (float)Math.sin(var0 * 12.9898F) * 43758.547F;
      return var1 - (float)Math.floor(var1);
   }

   private static void face(Pose var0, V3 var1, LyricsRenderer.Place var2, float var3, float var4) {
      V3 var5 = var2.pos();
      if (hud) {
         HudLyrics.group((float)var5.distanceToSqr(var1), visibility(var2, var5.add(0.0, var3, 0.0)));
      }

      var0.translate((float)(var5.x - origin.x), (float)(var5.y + var3 - origin.y), (float)(var5.z - origin.z));
      var0.rotateY(var2.yaw);
      var0.rotateX(-var2.pitch);
      if (var2.roll != 0.0F) {
         var0.rotateZDeg(var2.roll);
      }

      float var6 = var4 * var2.size;
      var0.scale(var6, -var6, var6);
   }

   private static float visibility(LyricsRenderer.Place var0, V3 var1) {
      if (seeThroughNow) {
         return 1.0F;
      } else if (var0.visFrame == frameNo) {
         return var0.hudVis;
      } else {
         boolean var2 = var0.visFrame == 0;
         var0.visFrame = frameNo;
         Minecraft var3 = Minecraft.getMinecraft();
         float var4 = 1.0F;
         if (var3.theWorld != null && var3.thePlayer != null && var1.distanceToSqr(camNow) > 0.25) {
            V3 var5 = var1.add(0.0, var0.floor ? 0.12 : 0.0, 0.0);
            MovingObjectPosition var6 = var3.theWorld.func_147447_a(camNow.mc(), var5.mc(), false, true, false);
            if (var6 != null
               && var6.typeOfHit == MovingObjectType.BLOCK
               && var6.hitVec != null
               && V3.of(var6.hitVec).distanceTo(camNow) < camNow.distanceTo(var5) - 0.3) {
               var4 = 0.0F;
            }

            if (var4 == 0.0F) {
               LyricsDebug.behindWall();
            }
         }

         var0.hudVis = var2 ? var4 : var0.hudVis + (var4 - var0.hudVis) * (1.0F - (float)Math.exp(-frameDt * 10.0F));
         return var0.hudVis;
      }
   }

   private static void word(
      Pose var0, Txt var1, float var2, float var3, float var4, float var5, float var6, int var7, float var8, float var9, float var10, int var11, boolean var12
   ) {
      if (!(var8 <= 0.01F)) {
         var0.pushPose();
         var0.translate(var3, var4, 0.0F);
         if (Math.abs(var6) > 0.01F) {
            var0.rotateZDeg(var6);
         }

         var0.scale(var5, var5, 1.0F);
         float var13 = -var2 / 2.0F;
         float var14 = -4.0F;
         if (readNow >= 0.0F) {
            float var15 = 0.22F + 0.5F * readNow;
            var0.pushPose();
            var0.translate(0.7F, 0.8F, -0.9F);
            text(var0, var13, var14, var1, false, var12, Draw.alpha(-16053740, var8 * var15));
            var0.popPose();
         }

         if (var9 > 0.01F) {
            for (int var17 = 1; var17 <= 2; var17++) {
               float var16 = 1.0F + var17 * 0.09F;
               var0.pushPose();
               var0.translate(0.0F, 0.0F, -0.35F * var17);
               var0.scale(var16, var16, 1.0F);
               text(var0, var13, var14, var1, false, var12, Draw.alpha(var11, var8 * var9 * (var17 == 1 ? 0.32F : 0.16F)));
               var0.popPose();
            }
         }

         if (var10 > 0.05F) {
            var0.pushPose();
            var0.translate(-var10, 0.0F, -0.15F);
            text(var0, var13, var14, var1, false, var12, Draw.alpha(-50325, var8 * 0.6F));
            var0.popPose();
            var0.pushPose();
            var0.translate(var10, 0.0F, -0.2F);
            text(var0, var13, var14, var1, false, var12, Draw.alpha(-12850945, var8 * 0.6F));
            var0.popPose();
         }

         text(var0, var13, var14, var1, readNow < 0.0F, var12, Draw.alpha(var7, var8));
         var0.popPose();
      }
   }

   private static void text(Pose var0, float var1, float var2, Txt var3, boolean var4, boolean var5, int var6) {
      if (Draw.visible(var6)) {
         if (hud) {
            HudLyrics.text(var0.last(), var1, var2, var3, var4, var6);
         } else {
            GlStateManager.pushMatrix();
            var0.last().glMul();
            if (var5) {
               GlStateManager.disableDepth();
            }

            var3.draw(var1, var2, var6, var4);
            if (var5) {
               GlStateManager.enableDepth();
            }

            GlStateManager.popMatrix();
            LyricsDebug.worldPiece();
         }
      }
   }

   private static void quad(Pose var0, float var1, float var2, float var3, float var4, int var5) {
      if (Draw.visible(var5) && !(var3 - var1 < 0.1F)) {
         if (hud) {
            HudLyrics.quad(var0.last(), var1, var2, var3, var4, var5);
         } else {
            GlStateManager.pushMatrix();
            var0.last().glMul();
            GlStateManager.disableTexture2D();
            Tessellator var6 = Tessellator.getInstance();
            WorldRenderer var7 = var6.getWorldRenderer();
            var7.begin(7, DefaultVertexFormats.POSITION_COLOR);
            vtx(var7, var1, var2, var5);
            vtx(var7, var1, var4, var5);
            vtx(var7, var3, var4, var5);
            vtx(var7, var3, var2, var5);
            var6.draw();
            GlStateManager.enableTexture2D();
            GlStateManager.popMatrix();
         }
      }
   }

   static Mat4 projectionView() {
      return new Mat4().fromGl(2983).mul(new Mat4().fromGl(2982));
   }

   private static final class BattleWord {
      LyricsRenderer.Place place;
      Txt comp;
      float width;
      int color;
      float age;
      float life;
      float roll;
      boolean big;

      private BattleWord() {
      }
   }

   private static final class Mist {
      LyricsRenderer.Place place;
      float x;
      float y;
      float vx;
      float vy;
      float age;
      float life;
      float r;
      float grow;
      float alpha = 1.0F;
      int color;

      private Mist() {
      }
   }

   private static final class Place {
      V3 at;
      float yaw;
      float pitch;
      float lift;
      float liftTarget;
      float roll;
      float size = 1.0F;
      boolean ready;
      boolean floor;
      boolean drift;
      V3 rel;
      V3 off;
      float baseYaw;
      float hudVis = 1.0F;
      int visFrame;
      int kind;

      Place(V3 var1) {
         this.at = var1;
      }

      V3 pos() {
         return this.at.add(0.0, this.lift, 0.0);
      }

      void update(V3 var1, float var2, boolean var3) {
         this.lift = this.lift + (this.liftTarget - this.lift) * (1.0F - (float)Math.exp(-var2 * 6.0F));
         V3 var4 = var1.subtract(this.pos());
         float var5 = (float)Math.atan2(var4.x, var4.z);
         float var6 = this.floor ? (float) (Math.PI / 2) : (float)Math.atan2(var4.y, Math.sqrt(var4.x * var4.x + var4.z * var4.z));
         if (!this.ready) {
            this.yaw = var5;
            this.pitch = var6;
            this.ready = true;
         } else if (var3) {
            float var7 = 1.0F - (float)Math.exp(-var2 * 4.0F);
            float var8 = var5 - this.yaw;

            while (var8 > Math.PI) {
               var8 -= (float) (Math.PI * 2);
            }

            while (var8 < -Math.PI) {
               var8 += (float) (Math.PI * 2);
            }

            this.yaw += var8 * var7;
            this.pitch = this.pitch + (var6 - this.pitch) * var7;
         }
      }
   }

   private static final class Placed {
      final Lyrics.Word word;
      final Txt comp;
      final String text;
      final float cx;
      final float cy;
      final float width;
      final float sc;
      final int index;
      final boolean big;

      Placed(Lyrics.Word var1, Txt var2, String var3, float var4, float var5, float var6, int var7, boolean var8, float var9) {
         this.word = var1;
         this.comp = var2;
         this.text = var3;
         this.cx = var4;
         this.cy = var5;
         this.width = var6;
         this.index = var7;
         this.big = var8;
         this.sc = var9;
      }
   }

   private static final class Shown {
      final int index;
      final List<LyricsRenderer.Placed> words;
      final float height;
      final float phase;
      LyricsRenderer.Place place;
      LyricsRenderer.Place orbit;
      float age;
      float ended = -1.0F;
      boolean dismissed;

      Shown(int var1, List<LyricsRenderer.Placed> var2, float var3, LyricsRenderer.Place var4) {
         this.index = var1;
         this.words = var2;
         this.height = var3;
         this.place = var4;
         this.phase = LyricsRenderer.phaseSeed += 2.39996F;
      }

      float halfWidth() {
         float var1 = 0.0F;

         for (LyricsRenderer.Placed var3 : this.words) {
            var1 = Math.max(var1, Math.abs(var3.cx) + var3.width * var3.sc / 2.0F);
         }

         return var1;
      }
   }

   private static final class Spark {
      LyricsRenderer.Place place;
      float x;
      float y;
      float vx;
      float vy;
      float age;
      float life;
      float size;
      float spin;
      int color;
      String glyph;

      private Spark() {
      }
   }
}
