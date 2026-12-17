package com.voxivoid.recipelab;

/**
 * The colour mixer and tone rows as the camera's 3D LUT (docs/A6000_3D_LUT.md): eight colour bands with a hue, saturation
 * and luminance each, and five tone points on the luma axis. {@link #delta} turns the rows into what the root helper
 * (rlisp lutmix) adds to the camera's own table: three int8 planes of 405 (dY, dCb, dCr), node = y*81 + cb*9 + cr, the grid
 * Y 0..256 step 64 and Cb/Cr -128..128 step 32, each delta in [-64, 63]. All rows at 0 give an all-zero delta, which puts the
 * camera's own table back.
 *
 * Camera-free (tools/test.sh): no android.* import may appear here.
 */
final class LutMix {
    private LutMix() {}

    static final int BANDS = 8, TONE = 5;
    /** the rows' values: a band's three, then the five tone points */
    static final int HUE = 0, SAT = 1, LUM = 2, PER_BAND = 3, COUNT = BANDS * PER_BAND + TONE;
    /** the selector: off hides the entries' chips, on shows every one (the mix itself is applied either way) */
    static final int SEL_OFF = 0, SEL_ON = 1;
    /** the bands as the chip names them (canonical, like the gamma names: no language translates them) */
    static final String[] BAND = { "Red", "Orange", "Yellow", "Green", "Aqua", "Blue", "Purple", "Magenta" };
    /** the tone points as Studio names them, and as the file keys them (tone-blacks ...): Y 0, 64, 128, 192, 256 */
    static final String[] TONE_NAME = { "Blacks", "Shadows", "Midtones", "Highlights", "Whites" };
    static final String[] PROP_NAME = { "hue", "saturation", "luminance" };

    /** the recipe file's key of mix entry {@code i}: mixer-red-hue, mixer-orange-saturation ..., tone-blacks ... */
    static String key(int i) {
        if (i >= BANDS * PER_BAND) return "tone-" + TONE_NAME[i - BANDS * PER_BAND].toLowerCase(java.util.Locale.US);
        return "mixer-" + BAND[i / PER_BAND].toLowerCase(java.util.Locale.US) + "-" + PROP_NAME[i % PER_BAND];
    }

    /** each band's hue on the colour wheel (HSV degrees) */
    private static final int[] WHEEL = { 0, 30, 60, 120, 180, 240, 270, 300 };

    /** what one step of a row is worth: degrees of hue, percent of chroma, and units of Y */
    static final int HUE_MAX = 30, SAT_MAX = 20, LUM_MAX = 20, TONE_MAX = 20;
    static final double SAT_STEP = 0.04, LUM_STEP = 2.4, TONE_STEP = 3.0;
    /** how far a band reaches (degrees, one standard deviation) and the chroma at which a colour counts as fully coloured */
    static final double WIDTH = 22.0, FULL_CHROMA = 40.0;

    static final int PLANE = 405, BYTES = 3 * PLANE, LO = -64, HI = 63;

    /** the largest value of mix entry {@code i} */
    static int max(int i) {
        if (i >= BANDS * PER_BAND) return TONE_MAX;
        int p = i % PER_BAND;
        return p == HUE ? HUE_MAX : p == SAT ? SAT_MAX : LUM_MAX;
    }

    /** the mix entry of a band's property */
    static int index(int band, int prop) { return band * PER_BAND + prop; }

    /** whether a selector value lets the chips show the {@link #COUNT} entries: all of them when on */
    static boolean shows(int sel, int i) { return sel != SEL_OFF && i >= 0 && i < COUNT; }

    /** a selector value as the chip shows it */
    static String selLabel(int sel) { return Lang.t(sel == SEL_OFF ? "value_off" : "value_on"); }

    /** the chip name of mix entry {@code i}: RED HUE, RED SAT, RED LUM ... then the tone points (BLACKS ...) */
    static String chipName(int i) {
        if (i >= BANDS * PER_BAND) return TONE_NAME[i - BANDS * PER_BAND].toUpperCase(java.util.Locale.US);
        return BAND[i / PER_BAND].toUpperCase(java.util.Locale.US) + " " + new String[] { "HUE", "SAT", "LUM" }[i % PER_BAND];
    }

    /** the angle of a band's colour in the camera's Cb/Cr plane (BT.601), degrees 0..360 */
    static double centre(int band) {
        double h = WHEEL[band] / 60.0;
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
        double cb = -0.169 * r - 0.331 * g + 0.5 * b, cr = 0.5 * r - 0.419 * g - 0.081 * b;
        double a = Math.toDegrees(Math.atan2(cr, cb));
        return a < 0 ? a + 360 : a;
    }

    /** whether every entry is 0: the camera's own table */
    static boolean neutral(int[] mix) {
        for (int v : mix) if (v != 0) return false;
        return true;
    }

    /** null when every entry is within its range, else the first that is not */
    static String problem(int[] mix) {
        if (mix.length != COUNT) return "length";
        for (int i = 0; i < COUNT; i++) if (Math.abs(mix[i]) > max(i)) return "entry " + i;
        return null;
    }

    private static int clamp(double v) { return (int) Math.max(LO, Math.min(HI, Math.round(v))); }

    /**
     * The 1215 bytes to add to the camera's table. A node's hue is rotated, its chroma scaled and its luma moved by the
     * bands around its colour (a Gaussian window per band, weights above 1 in total shared out), the saturation of the
     * colour weighting it so greys stay put; the tone points move every node of their Y level. {@code mix} is
     * {@link #COUNT} entries, band rows first.
     */
    static byte[] delta(int[] mix) {
        byte[] out = new byte[BYTES];
        double[] centre = new double[BANDS];
        for (int b = 0; b < BANDS; b++) centre[b] = centre(b);
        for (int y = 0; y < 5; y++) {
            for (int i = 0; i < 9; i++) {
                for (int j = 0; j < 9; j++) {
                    int n = y * 81 + i * 9 + j;
                    double cb = -128 + 32 * i, cr = -128 + 32 * j;
                    double dy = mix[BANDS * PER_BAND + y] * TONE_STEP, ncb = cb, ncr = cr;
                    double c = Math.hypot(cb, cr);
                    if (c > 1) {
                        double h = Math.toDegrees(Math.atan2(cr, cb));
                        double[] w = new double[BANDS];
                        double total = 0;
                        for (int b = 0; b < BANDS; b++) {
                            double d = ((h - centre[b] + 540) % 360) - 180;
                            w[b] = Math.exp(-0.5 * (d / WIDTH) * (d / WIDTH));
                            total += w[b];
                        }
                        double share = total > 1 ? 1 / total : 1, hue = 0, sat = 0, lum = 0;
                        for (int b = 0; b < BANDS; b++) {
                            double k = w[b] * share;
                            hue += k * mix[index(b, HUE)];
                            sat += k * mix[index(b, SAT)];
                            lum += k * mix[index(b, LUM)];
                        }
                        double weight = Math.min(1.0, c / FULL_CHROMA), a = Math.toRadians(hue), s = 1 + sat * SAT_STEP;
                        ncb = (cb * Math.cos(a) - cr * Math.sin(a)) * s;
                        ncr = (cb * Math.sin(a) + cr * Math.cos(a)) * s;
                        dy += lum * LUM_STEP * weight;
                    }
                    out[n] = (byte) clamp(dy);
                    out[PLANE + n] = (byte) clamp(ncb - cb);
                    out[2 * PLANE + n] = (byte) clamp(ncr - cr);
                }
            }
        }
        return out;
    }

    /** the mix as the file keeps it between runs: {@link #COUNT} numbers, comma separated */
    static String text(int[] mix) {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < mix.length; i++) { if (i > 0) s.append(','); s.append(mix[i]); }
        return s.toString();
    }

    /** the mix {@link #text} wrote; null for anything that is not a valid mix */
    static int[] parse(String s) {
        if (s == null) return null;
        String[] parts = s.trim().split(",");
        if (parts.length != COUNT) return null;
        int[] mix = new int[COUNT];
        try { for (int i = 0; i < COUNT; i++) mix[i] = Integer.parseInt(parts[i].trim()); }
        catch (NumberFormatException e) { return null; }
        return problem(mix) == null ? mix : null;
    }
}
