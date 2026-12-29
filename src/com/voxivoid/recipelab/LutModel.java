package com.voxivoid.recipelab;

/**
 * What the camera's 3D LUT stands for in colour: the one place that says it, so a measurement of the camera changes this
 * file and nothing else (then the vectors: LutLookGoldenTest). NOT MEASURED YET (docs/A6000_3D_LUT.md): BT.601, full range,
 * the grid's own Y/Cb/Cr being the colour's.
 *
 * A colour is three doubles, {Y, Cb, Cr}: Y 0..255 for RGB 0..255, Cb and Cr around 0.
 *
 * Camera-free (tools/test.sh): no android.* import may appear here.
 */
final class LutModel {
    private LutModel() {}

    /** a table's nodes: Y 0..256 in steps of 64, Cb and Cr -128..128 in steps of 32; planes dY, dCb, dCr of int8 */
    static final int Y_NODES = 5, C_NODES = 9, PLANE = Y_NODES * C_NODES * C_NODES, BYTES = 3 * PLANE, LO = -64, HI = 63;
    static final double Y_MAX = 256;
    private static final int Y_STEP = 64, C_STEP = 32;

    /** luma weights of BT.601 */
    private static final double KR = 0.299, KG = 0.587, KB = 0.114;

    /** the grid position of table entry {@code n} (y * 81 + cb * 9 + cr), in the grid's own units */
    static void node(int n, double[] into) {
        into[0] = n / (C_NODES * C_NODES) * Y_STEP;
        into[1] = n / C_NODES % C_NODES * C_STEP - 128;
        into[2] = n % C_NODES * C_STEP - 128;
    }

    /** a colour to its place on the grid, in place */
    static void toGrid(double[] ycc) {}
    /** a place on the grid to its colour, in place */
    static void fromGrid(double[] grid) {}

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
