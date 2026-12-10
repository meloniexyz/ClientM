package com.clientm.render.players;

/**
 * GL's translate, rotate and scale for 3x4 row-major affine matrices (the last row is 0 0 0 1), applied the way GL
 * applies them: each one multiplies the matrix on the right. Lets the native player renderer place held items with
 * plain arithmetic instead of a round trip through the GL matrix stack.
 */
public final class Affine {

    private Affine() {}

    public static void copy(float[] from, float[] to) {
        System.arraycopy(from, 0, to, 0, 12);
    }

    public static void translate(float[] m, float x, float y, float z) {
        m[3] += m[0] * x + m[1] * y + m[2] * z;
        m[7] += m[4] * x + m[5] * y + m[6] * z;
        m[11] += m[8] * x + m[9] * y + m[10] * z;
    }

    public static void scale(float[] m, float x, float y, float z) {
        for (int r = 0; r < 12; r += 4) {
            m[r] *= x;
            m[r + 1] *= y;
            m[r + 2] *= z;
        }
    }

    /** glRotatef about the X axis, in degrees. */
    public static void rotateX(float[] m, float degrees) {
        double a = Math.toRadians(degrees);
        float c = (float) Math.cos(a), s = (float) Math.sin(a);
        for (int r = 0; r < 12; r += 4) {
            float b = m[r + 1], d = m[r + 2];
            m[r + 1] = b * c + d * s;
            m[r + 2] = d * c - b * s;
        }
    }

    /** glRotatef about the Y axis, in degrees. */
    public static void rotateY(float[] m, float degrees) {
        double a = Math.toRadians(degrees);
        float c = (float) Math.cos(a), s = (float) Math.sin(a);
        for (int r = 0; r < 12; r += 4) {
            float b = m[r], d = m[r + 2];
            m[r] = b * c - d * s;
            m[r + 2] = b * s + d * c;
        }
    }

    /** glRotatef about the Z axis, in degrees. */
    public static void rotateZ(float[] m, float degrees) {
        double a = Math.toRadians(degrees);
        float c = (float) Math.cos(a), s = (float) Math.sin(a);
        for (int r = 0; r < 12; r += 4) {
            float b = m[r], d = m[r + 1];
            m[r] = b * c + d * s;
            m[r + 1] = d * c - b * s;
        }
    }
}
