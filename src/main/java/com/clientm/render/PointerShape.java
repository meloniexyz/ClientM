package com.clientm.render;

import net.minecraft.client.renderer.Tessellator;

/**
 * The shapes a pointer over a head can have, all pointing down with the point at 0, 0 and about as wide as each other.
 * Drawn on a pixel grid 30 wide, y going down; {@link #SCALE} turns that into the label's units.
 */
public enum PointerShape {

    CHEVRON("Slim chevron", 1.5, new double[] { -16, 24, 0, 40, 16, 24, 16, 31, 0, 47, -16, 31 },
        new int[] { 0, 1, 4, 0, 4, 5, 1, 2, 3, 1, 3, 4 }),
    SOFT("Soft triangle", 0, rounded(3.5, -12, 25, 12, 25, 0, 43), null),
    DART("Dart", 1.5, new double[] { -15, 22, 0, 28, 15, 22, 0, 48 }, new int[] { 0, 1, 3, 1, 2, 3 }),
    DIAMOND("Diamond", 1.5, new double[] { 0, 20, 9, 34, 0, 48, -9, 34 }, null),
    PIXEL("Pixel arrow", 1.5,
        new double[] { -15, 24, 15, 24, 15, 30, 9, 30, 9, 36, 3, 36, 3, 42, -3, 42, -3, 36, -9, 36, -9, 30, -15, 30 },
        new int[] { 0, 1, 2, 0, 2, 11, 10, 3, 4, 10, 4, 9, 8, 5, 6, 8, 6, 7 });

    private static final double SCALE = 0.4;

    public final String label;
    /** Corners, x and y in turn, clockwise as seen. */
    private final double[] at;
    /** The same corners moved outwards by the edge's width; null without an edge. */
    private final double[] edge;
    /** Corner numbers, three for each triangle of the inside. */
    private final int[] inside;

    PointerShape(String label, double edgeWidth, double[] grid, int[] inside) {
        this.label = label;
        double point = 0;
        for (int i = 1; i < grid.length; i += 2) point = Math.max(point, grid[i]);
        at = new double[grid.length];
        for (int i = 0; i < grid.length; i += 2) {
            at[i] = grid[i] * SCALE;
            at[i + 1] = (grid[i + 1] - point) * SCALE;
        }
        edge = edgeWidth == 0 ? null : grown(at, edgeWidth * SCALE);
        this.inside = inside != null ? inside : fan(at.length / 2);
    }

    public static String[] labels() {
        String[] out = new String[values().length];
        for (int i = 0; i < out.length; i++) out[i] = values()[i].label;
        return out;
    }

    /** In the given colour, with an edge in a dark shade of it so that it stands out on the sky and on grass alike. */
    void draw(Tessellator t, int rgb) {
        t.startDrawingQuads();
        if (edge != null) {
            t.setColorRGBA_I(rgb >> 2 & 0x3F3F3F, 235);
            int n = at.length;
            for (int i = 0; i < n; i += 2) {
                int j = (i + 2) % n;
                t.addVertex(at[i], at[i + 1], 0);
                t.addVertex(edge[i], edge[i + 1], 0);
                t.addVertex(edge[j], edge[j + 1], 0);
                t.addVertex(at[j], at[j + 1], 0);
            }
        }
        t.setColorRGBA_I(rgb, 235);
        for (int i = 0; i < inside.length; i++) {
            int c = inside[i] * 2;
            t.addVertex(at[c], at[c + 1], 0);
            // A triangle is a four-cornered shape with its last corner twice
            if (i % 3 == 2) t.addVertex(at[c], at[c + 1], 0);
        }
        t.draw();
    }

    private static int[] fan(int corners) {
        int[] out = new int[(corners - 2) * 3];
        for (int i = 0; i < corners - 2; i++) {
            out[i * 3 + 1] = i + 1;
            out[i * 3 + 2] = i + 2;
        }
        return out;
    }

    /** Every side moved outwards by the width. Sharp corners are cut short at twice the width. */
    private static double[] grown(double[] at, double width) {
        int n = at.length;
        double[] out = new double[n];
        for (int i = 0; i < n; i += 2) {
            int before = (i + n - 2) % n, after = (i + 2) % n;
            double ax = at[i] - at[before], ay = at[i + 1] - at[before + 1];
            double bx = at[after] - at[i], by = at[after + 1] - at[i + 1];
            double al = Math.sqrt(ax * ax + ay * ay), bl = Math.sqrt(bx * bx + by * by);
            // Outwards from the two sides that meet here, and halfway between them
            double x = ay / al + by / bl, y = -ax / al - bx / bl;
            double half = Math.sqrt(x * x + y * y) / 2;
            double far = Math.min(width / half, width * 2) / (half * 2);
            out[i] = at[i] + x * far;
            out[i + 1] = at[i + 1] + y * far;
        }
        return out;
    }

    /** The given corners (clockwise as seen) as circles of the radius, with a tight band round them. */
    private static double[] rounded(double radius, double... corners) {
        int n = corners.length, steps = 6;
        double[] out = new double[n * (steps + 1)];
        int o = 0;
        for (int i = 0; i < n; i += 2) {
            int before = (i + n - 2) % n, after = (i + 2) % n;
            // The outward directions of the two sides that meet here
            double from = Math.atan2(corners[before] - corners[i], corners[i + 1] - corners[before + 1]);
            double to = Math.atan2(corners[i] - corners[after], corners[after + 1] - corners[i + 1]);
            if (to < from) to += Math.PI * 2;
            for (int s = 0; s <= steps; s++) {
                double a = from + (to - from) * s / steps;
                out[o++] = corners[i] + Math.cos(a) * radius;
                out[o++] = corners[i + 1] + Math.sin(a) * radius;
            }
        }
        return out;
    }
}
