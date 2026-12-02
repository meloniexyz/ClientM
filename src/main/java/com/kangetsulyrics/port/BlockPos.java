package com.kangetsulyrics.port;

import net.minecraft.util.MathHelper;

/** 1.8.9 BlockPos as a plain coordinate holder; 1.7.10 World methods take x, y, z. */
public class BlockPos {

    protected int x, y, z;

    public BlockPos(int x, int y, int z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public BlockPos(double x, double y, double z) {
        this(MathHelper.floor_double(x), MathHelper.floor_double(y), MathHelper.floor_double(z));
    }

    public int getX() { return x; }
    public int getY() { return y; }
    public int getZ() { return z; }

    public static class MutableBlockPos extends BlockPos {

        public MutableBlockPos() { super(0, 0, 0); }

        public MutableBlockPos set(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
            return this;
        }
    }
}
