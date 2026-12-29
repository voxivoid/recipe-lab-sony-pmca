package com.voxivoid.recipelab;

/**
 * The colour mixer and tone rows: eight colour bands with a hue, saturation and luminance each, and five tone points on the
 * luma axis. One step of the camera's 3D LUT ({@link LutLook}, docs/A6000_3D_LUT.md). All rows at 0 change nothing.
 *
 * Camera-free (tools/test.sh): no android.* import may appear here.
 */
final class LutMix {
    private LutMix() {}

    static final int BANDS = 8, TONE = 5;
    /** the rows' values: a band's three, then the five tone points */
    static final int HUE = 0, SAT = 1, LUM = 2, PER_BAND = 3, COUNT = BANDS * PER_BAND + TONE;
    /** the bands as the chip names them (canonical, like the gamma names: no language translates them) */
    static final String[] BAND = { "Red", "Orange", "Yellow", "Green", "Aqua", "Blue", "Purple", "Magenta" };
    /** the tone points as Studio names them, and as the file keys them (tone-blacks ...): Y 0, 64, 128, 192, 256 */
    static final String[] TONE_NAME = { "Blacks", "Shadows", "Midtones", "Highlights", "Whites" };
    static final String[] PROP_NAME = { "hue", "saturation", "luminance" }, PROP_CHIP = { "HUE", "SAT", "LUM" };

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

    /** the largest value of mix entry {@code i} */
    static int max(int i) {
        if (i >= BANDS * PER_BAND) return TONE_MAX;
        int p = i % PER_BAND;
        return p == HUE ? HUE_MAX : p == SAT ? SAT_MAX : LUM_MAX;
    }

    /** the mix entry of a band's property */
    static int index(int band, int prop) { return band * PER_BAND + prop; }

    /** the chip name of mix entry {@code i}: RED HUE, RED SAT, RED LUM ... then the tone points (BLACKS ...) */
    static String chipName(int i) {
        if (i >= BANDS * PER_BAND) return TONE_NAME[i - BANDS * PER_BAND].toUpperCase(java.util.Locale.US);
        return BAND[i / PER_BAND].toUpperCase(java.util.Locale.US) + " " + PROP_CHIP[i % PER_BAND];
    }

    /** the angle of a band's colour in the camera's Cb/Cr plane, degrees 0..360 */
    static double centre(int band) { return LutModel.hueAngle(WHEEL[band]); }

    private static final double[] CENTRE = new double[BANDS];
    static { for (int b = 0; b < BANDS; b++) CENTRE[b] = centre(b); }

    /** whether every entry is 0: the camera's own table */
    static boolean neutral(int[] mix) {
        for (int v : mix) if (v != 0) return false;
        return true;
    }

    /** the first entry out of its range, or -1 */
    static int problem(int[] mix) {
        for (int i = 0; i < COUNT; i++) if (Math.abs(mix[i]) > max(i)) return i;
        return -1;
    }

    /** the table of a mix alone ({@link LutLook#delta}) */
    static byte[] delta(int[] mix) { return LutLook.ofMix(mix).delta(); }

    /**
     * Mixes one colour {Y, Cb, Cr}, in place. Its hue is rotated, its chroma scaled and its luma moved by the bands around
     * it (a Gaussian window per band, weights above 1 in total shared out), the luma by how coloured it is, so greys stay
     * put; the tone points move it by the line between the two around its Y.
     */
    static void apply(double[] c, int[] mix) {
        double cb = c[1], cr = c[2], chroma = Math.hypot(cb, cr), dy = tone(c[0], mix);
        if (chroma > 1) {
            double h = Math.toDegrees(Math.atan2(cr, cb)), total = 0;
            double[] w = new double[BANDS];
            for (int b = 0; b < BANDS; b++) {
                double d = ((h - CENTRE[b] + 540) % 360) - 180;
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
            double a = Math.toRadians(hue), s = 1 + sat * SAT_STEP;
            c[1] = (cb * Math.cos(a) - cr * Math.sin(a)) * s;
            c[2] = (cb * Math.sin(a) + cr * Math.cos(a)) * s;
            dy += lum * LUM_STEP * Math.min(1.0, chroma / FULL_CHROMA);
        }
        c[0] += dy;
    }

    /** what the tone points add at a luma */
    private static double tone(double y, int[] mix) {
        double at = Math.max(0, Math.min(LutModel.Y_MAX, y)) / LutModel.Y_MAX * (TONE - 1);
        int i = Math.min(TONE - 2, (int) at), first = BANDS * PER_BAND;
        return (mix[first + i] + (mix[first + i + 1] - mix[first + i]) * (at - i)) * TONE_STEP;
    }

    /** a list of values as the log and the vectors write it: comma separated */
    static String text(int[] values) {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < values.length; i++) { if (i > 0) s.append(','); s.append(values[i]); }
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
        return problem(mix) < 0 ? mix : null;
    }
}
