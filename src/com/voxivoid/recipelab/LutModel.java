package com.voxivoid.recipelab;

/**
 * What the camera's 3D LUT stands for in colour: the one place that says it, so another measurement changes this file and
 * nothing else (then the vectors: LutLookGoldenTest). Measured on an A6000 3.21, Standard at 0 (docs/A6000_3D_LUT.md, "The
 * colour model"): the grid's Y is the picture's; its Cb and Cr are BT.601's, but each goes through a curve after the LUT.
 *
 * A place on the grid is in the units a table's entry adds, so a node plus its entry is where the colour ends up.
 *
 * A colour is three doubles, {Y, Cb, Cr}: Y 0..255 for RGB 0..255, Cb and Cr around 0.
 *
 * Camera-free (tools/test.sh): no android.* import may appear here.
 */
final class LutModel {
    private LutModel() {}

    /** a table's nodes: Y 0..256 in steps of 64, Cb and Cr in eight steps around 0; planes dY, dCb, dCr of int8 */
    static final int Y_NODES = 5, C_NODES = 9, PLANE = Y_NODES * C_NODES * C_NODES, BYTES = 3 * PLANE, LO = -64, HI = 63;
    static final double Y_MAX = 256;
    private static final int Y_STEP = 64;
    /** one step of chroma: 32 of the table's 256 positions, which the camera reaches at 0.765 of what an entry adds */
    static final double C_STEP = 32 / 0.765;
    /** the curve from there to the picture, the same for Cb and Cr: C1 * v + C2 * v * |v| + C3 * v^3 */
    private static final double C1 = 0.2747, C2 = 0.0677e-2, C3 = 0.1228e-4;

    /** luma weights of BT.601 */
    private static final double KR = 0.299, KG = 0.587, KB = 0.114;

    /** the grid position of table entry {@code n} (y * 81 + cb * 9 + cr) */
    static void node(int n, double[] into) {
        into[0] = n / (C_NODES * C_NODES) * Y_STEP;
        into[1] = (n / C_NODES % C_NODES - C_NODES / 2) * C_STEP;
        into[2] = (n % C_NODES - C_NODES / 2) * C_STEP;
    }

    /** a colour to its place on the grid, in place */
    static void toGrid(double[] ycc) { ycc[1] = uncurve(ycc[1]); ycc[2] = uncurve(ycc[2]); }
    /** a place on the grid to its colour, in place */
    static void fromGrid(double[] grid) { grid[1] = curve(grid[1]); grid[2] = curve(grid[2]); }

    private static double curve(double v) { double a = Math.abs(v); return v * (C1 + a * (C2 + a * C3)); }

    /** the inverse of {@link #curve}: Newton from above, where the curve bends one way only, so it cannot overshoot */
    private static double uncurve(double v) {
        double want = Math.abs(v), x = Math.min(want / C1, Math.cbrt(want / C3));
        for (int i = 0; i < 40; i++) {
            double step = (curve(x) - want) / (C1 + x * (2 * C2 + x * 3 * C3));
            x -= step;
            if (Math.abs(step) < 1e-12) break;
        }
        return v < 0 ? -x : x;
    }

    /** RGB 0..255 to {Y, Cb, Cr} */
    static double[] rgbToYcc(double r, double g, double b) {
        double y = KR * r + KG * g + KB * b;
        return new double[] { y, (b - y) / (2 * (1 - KB)), (r - y) / (2 * (1 - KR)) };
    }

    /** {Y, Cb, Cr} to RGB 0..255, not clipped */
    static double[] yccToRgb(double y, double cb, double cr) {
        double r = y + 2 * (1 - KR) * cr, b = y + 2 * (1 - KB) * cb;
        return new double[] { r, (y - KR * r - KB * b) / KG, b };
    }

    /** the Cb/Cr angle, 0..360 degrees, of the pure colour at {@code hue} on the colour wheel (HSV: 0 red, 120 green, 240 blue) */
    static double hueAngle(double hue) {
        double h = hue / 60.0;
        int k = (int) h;
        double f = h - k, r, g, b;
        switch (k % 6) {
            case 0: r = 1; g = f; b = 0; break;
            case 1: r = 1 - f; g = 1; b = 0; break;
            case 2: r = 0; g = 1; b = f; break;
            case 3: r = 0; g = 1 - f; b = 1; break;
            case 4: r = f; g = 0; b = 1; break;
            default: r = 1; g = 0; b = 1 - f; break;
        }
        // the coefficients the mixer's bands were placed with on the camera: rounded, and kept so the bands do not move
        double cb = -0.169 * r - 0.331 * g + 0.5 * b, cr = 0.5 * r - 0.419 * g - 0.081 * b;
        double a = Math.toDegrees(Math.atan2(cr, cb));
        return a < 0 ? a + 360 : a;
    }
}
