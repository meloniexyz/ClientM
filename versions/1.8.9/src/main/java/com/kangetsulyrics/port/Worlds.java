package com.kangetsulyrics.port;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.Vec3;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;

/** 1.8.9 copy of the shared Worlds: the same lookups through BlockPos. */
public final class Worlds {

    private Worlds() {}

    public static BiomeGenBase biome(World w, int x, int z) {
        return w.getBiomeGenForCoords(new BlockPos(x, 0, z));
    }

    public static boolean hasWeather(BiomeGenBase b) {
        return b.canRain() || b.getEnableSnow();
    }

    public static int precipitationHeight(World w, int x, int z) {
        return w.getPrecipitationHeight(new BlockPos(x, 0, z)).getY();
    }

    public static float temperature(BiomeGenBase b, int x, int y, int z) {
        return b.getFloatTemperature(new BlockPos(x, y, z));
    }

    public static int combinedLight(World w, int x, int y, int z) {
        return w.getCombinedLight(new BlockPos(x, y, z), 0);
    }

    public static int skyLight(World w, int x, int y, int z) {
        return w.getLightFor(EnumSkyBlock.SKY, new BlockPos(x, y, z));
    }

    public static boolean canSeeSky(World w, int x, int y, int z) {
        return w.canSeeSky(new BlockPos(x, y, z));
    }

    public static double boxTop(World w, int x, int y, int z) {
        BlockPos pos = new BlockPos(x, y, z);
        IBlockState state = w.getBlockState(pos);
        AxisAlignedBB box = state.getBlock().getCollisionBoundingBox(w, pos, state);
        // 1.8 boxes are in world coordinates; the shared code expects the same (1.7's pool boxes are too).
        return box == null ? Double.NaN : box.maxY;
    }

    public static Vec3 cameraOffset() {
        return ActiveRenderInfo.getPosition();
    }
}
