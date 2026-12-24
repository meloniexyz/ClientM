package com.clientm.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.boss.IBossDisplayData;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.clientm.ClientM;

/**
 * Leaves out mobs, dropped items and experience orbs that are completely behind solid blocks. Angelica only leaves
 * out those in parts of the world (16 blocks across) that cannot be seen at all, and so does 1.8.9.
 *
 * Whether one is hidden is found out by looking along lines from the camera to points all over it, a few times a
 * second. Players are always drawn, and so is anything with a name: names show through walls. Not used with shader
 * packs (a hidden mob can cast a shadow that is seen), nor in third person. CLIENTM_ENTITY_CULL=0 turns it off.
 */
public final class EntityCulling {

    private static final boolean OFF = "0".equals(System.getenv("CLIENTM_ENTITY_CULL"));
    private static final boolean LOG = System.getenv("CLIENTM_ENTITY_CULL_LOG") != null;
    /** How soon to look again, in nanoseconds. */
    private static final long HIDDEN_FOR = 50_000_000L, SEEN_FOR = 200_000_000L;

    /** Every entity is one; see MixinEntity_Culling. */
    public interface Holder {

        long clientm$nextLook();

        boolean clientm$hidden();

        void clientm$look(long next, boolean hidden);
    }

    private static int drawn, skipped;
    private static long nextLog;

    private EntityCulling() {}

    public static boolean hidden(Entity e) {
        if (OFF) return false;
        if (!(e instanceof EntityLiving || e instanceof EntityItem || e instanceof EntityXPOrb)
            || e instanceof IBossDisplayData
            || e.width > 2.5f
            || e.height > 3f) return false;
        Minecraft mc = Minecraft.getMinecraft();
        Entity camera = mc.renderViewEntity;
        if (camera == null || e == camera || e.worldObj != mc.theWorld) return false;
        Holder h = (Holder) e;
        long now = System.nanoTime();
        if (now - h.clientm$nextLook() >= 0) {
            boolean hidden = mc.gameSettings.thirdPersonView == 0 && camera.riddenByEntity != e
                && camera.ridingEntity != e
                // #if MC189
                // $$ && !(e instanceof EntityLiving && e.hasCustomName())
                // $$ && !OptiFine.shaders()
                // #else
                && !(e instanceof EntityLiving && ((EntityLiving) e).hasCustomNameTag())
                && !GlFastFrame.shaderPack()
                // #endif
                && blocked(e);
            h.clientm$look(now + (hidden ? HIDDEN_FOR : SEEN_FOR), hidden);
        }
        if (LOG) {
            if (h.clientm$hidden()) skipped++;
            else drawn++;
            if (now > nextLog) {
                ClientM.LOG.info("Entity culling: {} drawn, {} skipped", drawn, skipped);
                nextLog = now + 2_000_000_000L;
                drawn = skipped = 0;
            }
        }
        return h.clientm$hidden();
    }

    private static boolean blocked(Entity e) {
        // Where the world is drawn from; in first person, the eye.
        double ex = RenderManager.instance.viewerPosX, ey = RenderManager.instance.viewerPosY,
            ez = RenderManager.instance.viewerPosZ;
        Entity camera = Minecraft.getMinecraft().renderViewEntity;
        // As EntityRenderer.orientCamera places it.
        // #if MC189
        // $$ ey += camera.getEyeHeight();
        // #else
        ey += 1.62 - camera.yOffset;
        // #endif
        AxisAlignedBB b = e.boundingBox;
        // Models stick out of their boxes, and it may move before the next look.
        double grow = 0.4;
        double x0 = b.minX - grow, y0 = b.minY - 0.1, z0 = b.minZ - grow;
        double dx = b.maxX + grow - x0, dy = b.maxY + grow - y0, dz = b.maxZ + grow - z0;
        if (ex > x0 - 1 && ex < x0 + dx + 1 && ey > y0 - 1 && ey < y0 + dy + 1 && ez > z0 - 1 && ez < z0 + dz + 1)
            return false;
        int nx = steps(dx), ny = steps(dy), nz = steps(dz);
        World world = e.worldObj;
        for (int iy = ny; iy >= 0; iy--) for (int ix = 0; ix <= nx; ix++) for (int iz = 0; iz <= nz; iz++)
            if (clear(world, ex, ey, ez, x0 + dx * ix / nx, y0 + dy * iy / ny, z0 + dz * iz / nz)) return false;
        return true;
    }

    /** Points closer together than a block, so no gap in a wall falls between them. */
    private static int steps(double size) {
        return Math.max(2, MathHelper.ceiling_double_int(size / 0.7));
    }

    /** Whether no solid block is on the line, not counting the block it starts in. */
    private static boolean clear(World world, double ax, double ay, double az, double bx, double by, double bz) {
        int x = MathHelper.floor_double(ax), y = MathHelper.floor_double(ay), z = MathHelper.floor_double(az);
        int tx = MathHelper.floor_double(bx), ty = MathHelper.floor_double(by), tz = MathHelper.floor_double(bz);
        double dx = bx - ax, dy = by - ay, dz = bz - az;
        int sx = dx > 0 ? 1 : -1, sy = dy > 0 ? 1 : -1, sz = dz > 0 ? 1 : -1;
        double stepX = dx == 0 ? 1e30 : Math.abs(1 / dx), stepY = dy == 0 ? 1e30 : Math.abs(1 / dy),
            stepZ = dz == 0 ? 1e30 : Math.abs(1 / dz);
        double nextX = dx == 0 ? 1e30 : (sx > 0 ? x + 1 - ax : ax - x) * stepX;
        double nextY = dy == 0 ? 1e30 : (sy > 0 ? y + 1 - ay : ay - y) * stepY;
        double nextZ = dz == 0 ? 1e30 : (sz > 0 ? z + 1 - az : az - z) * stepZ;
        for (int left = Math.abs(tx - x) + Math.abs(ty - y) + Math.abs(tz - z); left > 0; left--) {
            if (nextX < nextY && nextX < nextZ) {
                x += sx;
                nextX += stepX;
            } else if (nextY < nextZ) {
                y += sy;
                nextY += stepY;
            } else {
                z += sz;
                nextZ += stepZ;
            }
            // #if MC189
            // $$ if (world.getChunkFromChunkCoords(x >> 4, z >> 4).getBlock(x, y, z).isOpaqueCube()) return false;
            // #else
            if (world.getBlock(x, y, z)
                .isOpaqueCube()) return false;
            // #endif
        }
        return true;
    }
}
