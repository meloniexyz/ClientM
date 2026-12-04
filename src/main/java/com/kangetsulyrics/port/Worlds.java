package com.kangetsulyrics.port;

import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Vec3;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;

/**
 * World lookups the lyrics effects make, by block coordinates. 1.7.10 takes x, y, z; the 1.8.9 build has its own copy
 * of this class that takes a BlockPos underneath.
 */
public final class Worlds {

    private Worlds() {}

    public static BiomeGenBase biome(World w, int x, int z) {
        return w.getBiomeGenForCoords(x, z);
    }

    /** True where it can rain or snow. */
    public static boolean hasWeather(BiomeGenBase b) {
        return b.canSpawnLightningBolt() || b.getEnableSnow();
    }

    public static int precipitationHeight(World w, int x, int z) {
        return w.getPrecipitationHeight(x, z);
    }

    public static float temperature(BiomeGenBase b, int x, int y, int z) {
        return b.getFloatTemperature(x, y, z);
    }

    /** Packed sky and block light, as entities are lit. */
    public static int combinedLight(World w, int x, int y, int z) {
        return w.getLightBrightnessForSkyBlocks(x, y, z, 0);
    }

    public static int skyLight(World w, int x, int y, int z) {
        return w.getSavedLightValue(EnumSkyBlock.Sky, x, y, z);
    }

    public static boolean canSeeSky(World w, int x, int y, int z) {
        return w.canBlockSeeTheSky(x, y, z);
    }

    /** Top of the block's collision box, or NaN when it has none. */
    public static double boxTop(World w, int x, int y, int z) {
        AxisAlignedBB box = w.getBlock(x, y, z)
            .getCollisionBoundingBoxFromPool(w, x, y, z);
        return box == null ? Double.NaN : box.maxY;
    }

    /** The camera's offset from the viewer entity this frame. */
    public static Vec3 cameraOffset() {
        return Vec3.createVectorHelper(ActiveRenderInfo.objectX, ActiveRenderInfo.objectY, ActiveRenderInfo.objectZ);
    }
}
