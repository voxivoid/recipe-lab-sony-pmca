package com.voxivoid.recipelab;

import java.util.Locale;

/**
 * The colour grading wheels: a hue, saturation and luminance each for the shadows, midtones, highlights and the whole
 * picture, then how far the three ranges reach into each other (blending) and which way the borders lean (balance). One
 * step of the camera's 3D LUT ({@link LutLook}), done in Y/Cb/Cr. A tint fades to nothing at pure black and white.
 *
 * Camera-free (tools/test.sh): no android.* import may appear here.
 */
final class LutGrade {
    static final int RANGES = 4, HUE = 0, SAT = 1, LUM = 2, PER_RANGE = 3;
    static final int SHADOWS = 0, MIDTONES = 1, HIGHLIGHTS = 2, GLOBAL = 3;
    static final int BLENDING = RANGES * PER_RANGE, BALANCE = BLENDING + 1, COUNT = BALANCE + 1;
    static final int HUES = 360, BLENDING_DEFAULT = 50;
    /**
     * Where the shadows end and the highlights begin, as a share of white: between the table's levels (every quarter), since
     * a border on a level is half in at any width and blending would change nothing there
     */
    static final double LOW = 0.375, HIGH = 0.625;
    /** what a full luminance is worth in Y, and a full saturation in Cb/Cr (an entry of the table can tint a grey by 23) */
    static final double LUM_REACH = 48, SAT_REACH = 20;

    /** as the file keys and the row names spell them (canonical: no language translates them) */
    static final String[] RANGE = { "Shadows", "Midtones", "Highlights", "Global" };

    /** the grade value of a range's property */
    static int index(int range, int prop) { return range * PER_RANGE + prop; }

    /** the recipe file's key of value {@code i}: grade-shadows-hue ... grade-blending, grade-balance */
    static String key(int i) {
        if (i >= BLENDING) return i == BLENDING ? "grade-blending" : "grade-balance";
        return "grade-" + RANGE[i / PER_RANGE].toLowerCase(Locale.US) + "-" + LutMix.PROP_NAME[i % PER_RANGE];
    }

    /** the row name of value {@code i}: SHADOWS HUE ... BLENDING, BALANCE */
    static String rowName(int i) {
        if (i >= BLENDING) return i == BLENDING ? "BLENDING" : "BALANCE";
        return RANGE[i / PER_RANGE].toUpperCase(Locale.US) + " " + LutMix.PROP_CHIP[i % PER_RANGE];
    }

    static boolean isHue(int i) { return i < BLENDING && i % PER_RANGE == HUE; }
    /** whether a value goes both ways, and is written with its sign */
    static boolean signed(int i) { return i == BALANCE || (i < BLENDING && i % PER_RANGE == LUM); }
    static int min(int i) { return signed(i) ? -100 : 0; }
    static int max(int i) { return isHue(i) ? HUES - 1 : 100; }
    static int def(int i) { return i == BLENDING ? BLENDING_DEFAULT : 0; }

    /** every value at its default */
    static int[] none() {
        int[] g = new int[COUNT];
        for (int i = 0; i < COUNT; i++) g[i] = def(i);
        return g;
    }

    /** whether a grade changes nothing: no saturation and no luminance anywhere, whatever the hues, blending and balance */
    static boolean neutral(int[] grade) {
        for (int i = 0; i < BLENDING; i++) if (!isHue(i) && grade[i] != 0) return false;
        return true;
    }

    /** the first value out of its range, or -1 */
    static int problem(int[] grade) {
        for (int i = 0; i < COUNT; i++) if (grade[i] < min(i) || grade[i] > max(i)) return i;
        return -1;
    }

    // ------------------------------------------------------------ the maths
    private final double low, high, width;
    private final double[] lum = new double[RANGES], tintCb = new double[RANGES], tintCr = new double[RANGES], w = new double[RANGES];

    LutGrade(int[] grade) {
        double shift = 0.15 * grade[BALANCE] / 100;
        width = 0.125 + 0.25 * (grade[BLENDING] / 100.0);   // from the border to the next level, up
        low = LOW - shift; high = HIGH - shift;
        for (int r = 0; r < RANGES; r++) {
            double a = Math.toRadians(LutModel.hueAngle(grade[index(r, HUE)])), s = grade[index(r, SAT)] / 100.0 * SAT_REACH;
            lum[r] = grade[index(r, LUM)] / 100.0 * LUM_REACH;
            tintCb[r] = s * Math.cos(a); tintCr[r] = s * Math.sin(a);
        }
    }

    private static double clamp01(double v) { return Math.max(0, Math.min(1, v)); }

    private static double smoothstep(double a, double b, double x) {
        double t = clamp01((x - a) / (b - a));
        return t * t * (3 - 2 * t);
    }

    /** grades one colour {Y, Cb, Cr}, in place */
    void apply(double[] c) {
        double l = clamp01(c[0] / LutModel.Y_MAX);
        w[SHADOWS] = 1 - smoothstep(low - width, low + width, l);
        w[HIGHLIGHTS] = smoothstep(high - width, high + width, l);
        w[MIDTONES] = Math.max(0, 1 - w[SHADOWS] - w[HIGHLIGHTS]);
        w[GLOBAL] = 1;
        double dy = 0, cb = 0, cr = 0;
        for (int r = 0; r < RANGES; r++) { dy += w[r] * lum[r]; cb += w[r] * tintCb[r]; cr += w[r] * tintCr[r]; }
        c[0] += dy;
        double l2 = clamp01(c[0] / LutModel.Y_MAX), room = Math.sqrt(clamp01(4 * l2 * (1 - l2)));
        c[1] += cb * room; c[2] += cr * room;
    }
}
