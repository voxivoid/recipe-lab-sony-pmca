package com.voxivoid.recipelab;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.Test;

/** The composed 3D LUT: what each step does to a node, in which order, and how a look is written and read. */
class LutLookTest {
    static int node(int y, int cb, int cr) { return y * 81 + cb * 9 + cr; }
    private static final int GREY = 4, Y = 0, CB = LutModel.PLANE, CR = 2 * LutModel.PLANE;

    /** a grade of one range's three values, the rest at their defaults */
    static int[] grade(int range, int hue, int sat, int lum) {
        int[] g = LutGrade.none();
        g[LutGrade.index(range, LutGrade.HUE)] = hue; g[LutGrade.index(range, LutGrade.SAT)] = sat; g[LutGrade.index(range, LutGrade.LUM)] = lum;
        return g;
    }
    static byte[] graded(int[] g) { return new LutLook(null, g, null, 100).delta(); }

    /** a table with every kind of value in it, its ends included */
    static byte[] table(int seed) {
        byte[] t = new byte[LutModel.BYTES];
        for (int i = 0; i < t.length; i++) t[i] = (byte) ((i * (37 + 2 * seed) + seed) % 128 - 64);
        return t;
    }
    static LutLook.Cube cube(String name) { return new LutLook.Cube(table(3), name); }

    /** a table with one node moved */
    private static byte[] one(int n, int dy, int dcb, int dcr) {
        byte[] t = new byte[LutModel.BYTES];
        t[Y + n] = (byte) dy; t[CB + n] = (byte) dcb; t[CR + n] = (byte) dcr;
        return t;
    }

    static int[] randomMix(Random rnd) {
        int[] m = new int[LutMix.COUNT];
        for (int i = 0; i < m.length; i++) if (rnd.nextInt(3) > 0) m[i] = rnd.nextInt(2 * LutMix.max(i) + 1) - LutMix.max(i);
        return m;
    }

    /** the mixer as it was before the cube and the grade joined it (LutMix.delta up to 70dba71), on the nodes' colours, kept to compare with */
    private static byte[] mixerAlone(int[] mix) {
        byte[] out = new byte[1215];
        for (int y = 0; y < 5; y++) for (int i = 0; i < 9; i++) for (int j = 0; j < 9; j++) {
            double[] at = new double[3], col = new double[3], to;
            LutModel.node(node(y, i, j), at); LutModel.node(node(y, i, j), col); LutModel.fromGrid(col);
            double cb = col[1], cr = col[2], dy = mix[24 + y] * 3.0, ncb = cb, ncr = cr, c = Math.hypot(cb, cr);
            if (c > 1) {
                double h = Math.toDegrees(Math.atan2(cr, cb)), total = 0, hue = 0, sat = 0, lum = 0;
                double[] w = new double[8];
                for (int b = 0; b < 8; b++) {
                    double d = ((h - LutMix.centre(b) + 540) % 360) - 180;
                    w[b] = Math.exp(-0.5 * (d / 22.0) * (d / 22.0));
                    total += w[b];
                }
                double share = total > 1 ? 1 / total : 1;
                for (int b = 0; b < 8; b++) { double k = w[b] * share; hue += k * mix[b * 3]; sat += k * mix[b * 3 + 1]; lum += k * mix[b * 3 + 2]; }
                double a = Math.toRadians(hue), s = 1 + sat * 0.04;
                ncb = (cb * Math.cos(a) - cr * Math.sin(a)) * s;
                ncr = (cb * Math.sin(a) + cr * Math.cos(a)) * s;
                dy += lum * 2.4 * Math.min(1.0, c / 40.0);
            }
            to = new double[] { 0, ncb, ncr };
            LutModel.toGrid(to);
            int n = node(y, i, j);
            out[n] = (byte) Math.max(-64, Math.min(63, Math.round(dy)));
            out[CB + n] = (byte) Math.max(-64, Math.min(63, Math.round(to[1] - at[1])));
            out[CR + n] = (byte) Math.max(-64, Math.min(63, Math.round(to[2] - at[2])));
        }
        return out;
    }

    // ------------------------------------------------------------ the colour model
    @Test void theModelIsBt601AndGoesBothWays() {
        assertArrayEquals(new double[] { 0.299 * 255, -0.168736 * 255, 127.5 }, LutModel.rgbToYcc(255, 0, 0), 0.01);
        assertArrayEquals(new double[] { 0.587 * 255, -0.331264 * 255, -0.418688 * 255 }, LutModel.rgbToYcc(0, 255, 0), 0.01);
        assertArrayEquals(new double[] { 0.114 * 255, 127.5, -0.081312 * 255 }, LutModel.rgbToYcc(0, 0, 255), 0.01);
        double[] c = LutModel.rgbToYcc(200, 40, 90);
        assertArrayEquals(new double[] { 200, 40, 90 }, LutModel.yccToRgb(c[0], c[1], c[2]), 1e-9);
    }

    @Test void theHueAngleIsThatOfThePureColour() {
        double prev = LutModel.hueAngle(0);
        for (int h = 0; h < 360; h++) {
            int k = h / 60; double f = h / 60.0 - k;
            double[][] rgb = { { 1, f, 0 }, { 1 - f, 1, 0 }, { 0, 1, f }, { 0, 1 - f, 1 }, { f, 0, 1 }, { 1, 0, 1 - f } };
            double[] c = LutModel.rgbToYcc(rgb[k][0], rgb[k][1], rgb[k][2]);
            double want = (Math.toDegrees(Math.atan2(c[2], c[1])) + 360) % 360, a = LutModel.hueAngle(h);
            assertEquals(want, a, 0.2, "hue " + h);
            assertTrue(a >= 0 && a < 360);
            assertTrue(((a - prev) + 360) % 360 < 5, "one way round, without a jump, at " + h);
            prev = a;
        }
    }

    @Test void theNodesAreTheGrid() {
        double[] n = new double[3];
        double end = 128 / 0.765;                                // the camera reaches the grid's end that far out
        LutModel.node(0, n); assertArrayEquals(new double[] { 0, -end, -end }, n, 1e-9);
        LutModel.node(node(2, 4, 5), n); assertArrayEquals(new double[] { 128, 0, end / 4 }, n, 1e-9);
        LutModel.node(LutModel.PLANE - 1, n); assertArrayEquals(new double[] { 256, end, end }, n, 1e-9);
    }

    @Test void chromaGoesThroughTheCurveMeasuredOnTheCamera() {
        // the photos of 2026-12 (docs/A6000_3D_LUT.md): what a chroma on the grid is in the JPEG, either way from grey
        double[][] seen = { { 0, 0 }, { 16, 4.6 }, { 32, 9.9 }, { 64, 23.6 }, { 96, 43.5 }, { 128, 72.0 }, { 160, 111.6 } };
        for (double[] s : seen) for (int sign = -1; sign < 2; sign += 2) {
            double[] c = { 77, sign * s[0], -sign * s[0] };
            LutModel.fromGrid(c);
            assertArrayEquals(new double[] { 77, sign * s[1], -sign * s[1] }, c, 0.06);
        }
        for (double v = -400; v <= 400; v += 0.37) {
            double[] c = { 12, v, -v / 3 };
            LutModel.toGrid(c); LutModel.fromGrid(c);
            assertArrayEquals(new double[] { 12, v, -v / 3 }, c, 1e-9);
        }
    }

    // ------------------------------------------------------------ composition
    @Test void withoutACubeOrAGradeItIsTheMixerAsItWas() {
        Random rnd = new Random(4);
        for (int k = 0; k < 300; k++) {
            int[] m = randomMix(rnd);
            assertArrayEquals(mixerAlone(m), new LutLook(m, null, null, 100).delta(), LutMix.text(m));
        }
        for (int i = 0; i < LutMix.COUNT; i++) for (int sign = -1; sign < 2; sign += 2) {
            int[] m = new int[LutMix.COUNT]; m[i] = sign * LutMix.max(i);
            assertArrayEquals(mixerAlone(m), LutMix.delta(m), LutMix.text(m));
        }
    }

    @Test void nothingIsAnAllZeroTable() {
        assertArrayEquals(new byte[LutModel.BYTES], LutLook.NONE.delta());
        assertTrue(LutLook.NONE.neutral());
    }

    /** dY at each luma level, at grey */
    private static int[] luma(byte[] d) {
        int[] v = new int[5];
        for (int y = 0; y < 5; y++) v[y] = d[node(y, GREY, GREY)];
        return v;
    }

    @Test void eachRangeLiftsItsOwnLumas() {
        assertArrayEquals(new int[] { 48, 41, 8, 0, 0 }, luma(graded(grade(LutGrade.SHADOWS, 0, 0, 100))));
        assertArrayEquals(new int[] { 0, 8, 33, 8, 0 }, luma(graded(grade(LutGrade.MIDTONES, 0, 0, 100))));
        assertArrayEquals(new int[] { 0, 0, 8, 41, 48 }, luma(graded(grade(LutGrade.HIGHLIGHTS, 0, 0, 100))));
        assertArrayEquals(new int[] { 48, 48, 48, 48, 48 }, luma(graded(grade(LutGrade.GLOBAL, 0, 0, 100))));
        assertArrayEquals(new int[] { -24, -24, -24, -24, -24 }, luma(graded(grade(LutGrade.GLOBAL, 0, 0, -50))));
        byte[] d = graded(grade(LutGrade.GLOBAL, 0, 0, 100));
        for (int n = 0; n < LutModel.PLANE; n++) { assertEquals(48, d[n]); assertEquals(0, d[CB + n]); assertEquals(0, d[CR + n]); }
    }

    @Test void blendingCountsWithTheBalanceLeftAlone() {
        for (int r = LutGrade.SHADOWS; r <= LutGrade.HIGHLIGHTS; r++) {
            int[] g = grade(r, 0, 0, 100);
            g[LutGrade.BLENDING] = 0;
            int[] hard = luma(graded(g));
            g[LutGrade.BLENDING] = LutGrade.BLENDING_DEFAULT;
            int[] half = luma(graded(g));
            g[LutGrade.BLENDING] = 100;
            int[] soft = luma(graded(g));
            assertFalse(java.util.Arrays.equals(hard, half), "range " + r);
            assertFalse(java.util.Arrays.equals(half, soft), "range " + r);
        }
    }

    @Test void blendingWidensTheBordersAndBalanceMovesThem() {
        int[] g = grade(LutGrade.MIDTONES, 0, 0, 100);
        g[LutGrade.BLENDING] = 100;
        assertArrayEquals(new int[] { 0, 12, 23, 12, 0 }, luma(graded(g)));
        g = grade(LutGrade.HIGHLIGHTS, 0, 0, 100);
        g[LutGrade.BALANCE] = 100;                               // toward the highlights: they start lower
        assertArrayEquals(new int[] { 0, 0, 28, 48, 48 }, luma(graded(g)));
        g = grade(LutGrade.SHADOWS, 0, 0, 100);
        g[LutGrade.BALANCE] = -100;
        assertArrayEquals(new int[] { 48, 48, 28, 0, 0 }, luma(graded(g)));
        g[LutGrade.BLENDING] = 0;
        assertArrayEquals(new int[] { 48, 48, 31, 0, 0 }, luma(graded(g)));
    }

    /** how far a table moves the colour of a node: Y, Cb and Cr in the picture */
    private static void assertMoved(byte[] d, int n, double dy, double dcb, double dcr) {
        double[] was = new double[3], now = new double[3];
        LutModel.node(n, was); LutModel.node(n, now);
        for (int k = 0; k < 3; k++) now[k] += d[k * LutModel.PLANE + n];
        LutModel.fromGrid(was); LutModel.fromGrid(now);
        // half a step of the table, which is worth most far from grey
        double cb = Math.abs(was[1]) > 60 ? 0.85 : 0.6, cr = Math.abs(was[2]) > 60 ? 0.85 : 0.6;
        assertEquals(dy, now[0] - was[0], 0.51, "Y at node " + n);
        assertEquals(dcb, now[1] - was[1], cb, "Cb at node " + n);
        assertEquals(dcr, now[2] - was[2], cr, "Cr at node " + n);
    }

    @Test void aTintGoesTowardItsHueAndIsGoneAtBlackAndWhite() {
        byte[] d = graded(grade(LutGrade.GLOBAL, 0, 100, 0));    // red: 20 at 108.7 degrees is Cb -6.41, Cr +18.95
        for (int i = 0; i < 9; i++) for (int j = 0; j < 9; j++) {
            assertMoved(d, node(2, i, j), 0, -6.41, 18.95);
            assertMoved(d, node(1, i, j), 0, -5.55, 16.41);      // less room at a quarter: 0.866
            assertMoved(d, node(3, i, j), 0, -5.55, 16.41);
            for (int y = 0; y < 5; y += 4) assertMoved(d, node(y, i, j), 0, 0, 0);
        }
        d = graded(grade(LutGrade.GLOBAL, 240, 50, 0));          // blue at half: 10 at 350.8 degrees
        assertMoved(d, node(2, GREY, GREY), 0, 9.87, -1.60);
        d = graded(grade(LutGrade.SHADOWS, 0, 100, 0));          // 0.844 of the shadows reach a quarter, 0.156 half
        assertMoved(d, node(1, GREY, GREY), 0, -4.68, 13.85);
        assertMoved(d, node(2, GREY, GREY), 0, -1.00, 2.96);
    }

    @Test void theStrongestTintOfAGreyFitsInTheTable() {
        for (int h = 0; h < LutGrade.HUES; h++) {
            byte[] d = graded(grade(LutGrade.GLOBAL, h, 100, 0));
            for (int p = CB; p <= CR; p += LutModel.PLANE) {
                int v = d[p + node(2, GREY, GREY)];
                assertTrue(v > LutModel.LO && v < LutModel.HI, "hue " + h + ": " + v);
            }
        }
    }

    @Test void theRoomForATintIsReadAfterTheLuminance() {
        byte[] d = graded(grade(LutGrade.GLOBAL, 0, 100, -100)); // Y 64 comes down to 16: room 0.484
        assertMoved(d, node(1, GREY, GREY), -48, -3.10, 9.17);
        assertMoved(d, node(0, GREY, GREY), -48, 0, 0);          // below black there is no room, and no error
        d = graded(grade(LutGrade.GLOBAL, 0, 100, 100));         // white pushed past white, and black lifted off black
        assertMoved(d, node(4, GREY, GREY), 48, 0, 0);
        assertMoved(d, node(0, GREY, GREY), 48, -5.00, 14.80);   // Y 48: room 0.781
    }

    @Test void aCubeAloneIsItsTableAtFullAndAShareOfItBelow() {
        LutLook.Cube c = cube("LUT");
        assertArrayEquals(table(3), new LutLook(null, null, c, 100).delta());
        assertArrayEquals(new byte[LutModel.BYTES], new LutLook(null, null, c, 0).delta());
        byte[] half = new LutLook(null, null, c, 50).delta(), t = table(3);
        for (int i = 0; i < t.length; i++) assertEquals((int) Math.floor(t[i] / 2.0 + 0.5), half[i]);
    }

    @Test void atStrengthZeroTheRestIsAsWithoutTheCube() {
        Random rnd = new Random(9);
        int[] m = randomMix(rnd), g = grade(LutGrade.MIDTONES, 200, 40, -30);
        assertArrayEquals(new LutLook(m, g, null, 100).delta(), new LutLook(m, g, cube("LUT"), 0).delta());
    }

    @Test void theMixerWorksOnTheCubesColour() {
        int grey = node(2, GREY, GREY), dark = node(1, GREY, GREY);
        int[] m = new int[LutMix.COUNT];
        for (int b = 0; b < LutMix.BANDS; b++) m[LutMix.index(b, LutMix.SAT)] = 20;
        assertMoved(new LutLook(m, null, new LutLook.Cube(one(grey, 0, 40, 0), "x"), 50).delta(), grey, 0, 5.86 * 1.8, 0); // grey turned blue by the cube, then more so
        m = new int[LutMix.COUNT]; m[LutMix.BANDS * LutMix.PER_BAND + 2] = 10;
        byte[] d = new LutLook(m, null, new LutLook.Cube(one(dark, 32, 0, 0), "x"), 100).delta();
        assertEquals(32 + 15, d[dark], "Y 96 is half way to the midtones point");
        assertEquals(30, d[grey]);
        d = new LutLook(m, null, new LutLook.Cube(one(node(4, GREY, GREY), 63, 0, 0), "x"), 100).delta();
        assertEquals(63, d[node(4, GREY, GREY)], "past white is white to the tone points");
    }

    @Test void theGradeWorksOnTheMixersColour() {
        int[] m = new int[LutMix.COUNT]; m[LutMix.BANDS * LutMix.PER_BAND] = 20;   // blacks +60: no longer deep shadow
        byte[] d = new LutLook(m, grade(LutGrade.SHADOWS, 0, 0, -100), null, 100).delta();
        assertEquals(18, d[node(0, GREY, GREY)], "60, less 48 times the 0.88 of the shadows left at Y 60");
    }

    @Test void everyTableStaysInWhatTheCameraTakes() {
        Random rnd = new Random(1);
        for (int k = 0; k < 20; k++) {
            int[] m = new int[LutMix.COUNT], g = new int[LutGrade.COUNT];
            for (int i = 0; i < m.length; i++) m[i] = rnd.nextBoolean() ? LutMix.max(i) : -LutMix.max(i);
            for (int i = 0; i < g.length; i++) g[i] = rnd.nextBoolean() ? LutGrade.max(i) : LutGrade.min(i);
            for (byte b : new LutLook(m, g, cube("x"), 100).delta()) assertTrue(b >= -64 && b <= 63, "delta " + b);
        }
    }

    // ------------------------------------------------------------ the value itself
    @Test void aGradeThatDoesNothingIsDroppedWhole() {
        int[] g = grade(LutGrade.SHADOWS, 200, 0, 0); g[LutGrade.BLENDING] = 80; g[LutGrade.BALANCE] = -5;
        LutLook l = new LutLook(null, g, null, 100);
        assertTrue(l.neutral());
        assertEquals(LutLook.NONE, l);
        assertArrayEquals(LutGrade.none(), l.grade());
        g[LutGrade.index(LutGrade.GLOBAL, LutGrade.LUM)] = -1;
        l = new LutLook(null, g, null, 100);
        assertFalse(l.neutral());
        assertArrayEquals(g, l.grade(), "the idle wheel's hue stays with one that works");
    }

    @Test void aCubeIsKeptWhateverItHolds() {
        assertFalse(new LutLook(null, null, new LutLook.Cube(new byte[LutModel.BYTES], "x"), 0).neutral());
        assertEquals(100, new LutLook(null, null, null, 30).strength, "no cube, no strength");
    }

    @Test void nothingOutsideCanChangeALook() {
        int[] m = new int[LutMix.COUNT], g = grade(0, 1, 2, 3); m[0] = 1;
        byte[] t = table(1);
        LutLook l = new LutLook(m, g, new LutLook.Cube(t, "x"), 40), same = new LutLook(m, g, new LutLook.Cube(t, "x"), 40);
        m[0] = 9; g[1] = 9; t[0]++; l.mix()[0] = 7; l.grade()[1] = 7;
        assertEquals(same, l);
        assertEquals(same.hashCode(), l.hashCode());
        assertArrayEquals(same.delta(), l.delta());
        assertEquals(1, l.mix()[0]);
        assertEquals(2, l.grade()[1]);
    }

    @Test void twoLooksAreTheSameOnlyInEveryPart() {
        int[] m = new int[LutMix.COUNT], g = grade(0, 1, 2, 3); m[0] = 1;
        LutLook l = new LutLook(m, g, cube("x"), 40);
        assertNotEquals(l, new LutLook(null, g, cube("x"), 40));
        assertNotEquals(l, new LutLook(m, null, cube("x"), 40));
        assertNotEquals(l, new LutLook(m, g, null, 40));
        assertNotEquals(new LutLook(m, g, null, 40), l);
        assertNotEquals(l, new LutLook(m, g, cube("y"), 40));
        assertNotEquals(l, new LutLook(m, g, new LutLook.Cube(table(4), "x"), 40));
        assertNotEquals(l, new LutLook(m, g, cube("x"), 41));
    }

    @Test void theSmallestValuesAreWrittenWithTheirSign() {
        int[] m = new int[LutMix.COUNT]; m[0] = 1; m[1] = -1;
        String text = new LutLook(m, grade(LutGrade.GLOBAL, 0, 1, 1), null, 100).lines();
        assertTrue(text.contains("mixer-red-hue: +1 #"), text);
        assertTrue(text.contains("mixer-red-saturation: -1 #"), text);
        assertTrue(text.contains(LutGrade.key(LutGrade.index(LutGrade.GLOBAL, LutGrade.LUM)) + ": +1 #"), text);
        assertTrue(text.contains(LutGrade.key(LutGrade.index(LutGrade.GLOBAL, LutGrade.SAT)) + ": 1 #"), text);
    }

    @Test void theOtherBase64AlphabetIsRefusedAnywhere() {
        String s = LutLook.base64(new byte[LutModel.BYTES]);
        for (int at : new int[] { 0, 1, s.length() - 1 }) for (char c : new char[] { '-', '_' })
            assertNull(LutLook.unBase64(s.substring(0, at) + c + s.substring(at + 1)), c + " at " + at);
    }

    /** a cube can leave a node nearly grey: the mixer starts just above a chroma of 1 */
    @Test void theMixerStartsAtAChromaOfOne() {
        int[] m = new int[LutMix.COUNT];
        for (int b = 0; b < LutMix.BANDS; b++) m[LutMix.index(b, LutMix.SAT)] = LutMix.SAT_MAX;
        double[] below = { 100, 1, 0 }, above = { 100, 1.5, 0 };
        LutMix.apply(below, m); LutMix.apply(above, m);
        assertArrayEquals(new double[] { 100, 1, 0 }, below, 0);
        assertTrue(Math.abs(above[1]) > 1.6, "" + above[1]);
    }

    @Test void theProblemIsTheKeyOutOfRange() {
        assertNull(LutLook.NONE.problem());
        int[] m = new int[LutMix.COUNT]; m[4] = 21;
        assertEquals("mixer-orange-saturation", LutLook.ofMix(m).problem());
        for (int i = 0; i < LutMix.COUNT; i++) {
            m = new int[LutMix.COUNT]; m[i] = -LutMix.max(i);
            assertNull(LutLook.ofMix(m).problem(), LutMix.key(i));
            m[i]--;
            assertEquals(LutMix.key(i), LutLook.ofMix(m).problem());
        }
        for (int i = 0; i < LutGrade.COUNT; i++) for (int end = 0; end < 2; end++) {
            int[] g = grade(LutGrade.GLOBAL, 0, 0, 1);
            g[i] = end == 0 ? LutGrade.min(i) : LutGrade.max(i);
            assertNull(new LutLook(null, g, null, 100).problem(), LutGrade.key(i));
            g[i] += end == 0 ? -1 : 1;
            assertEquals(LutGrade.key(i), new LutLook(null, g, null, 100).problem());
        }
        assertEquals("lut-strength", new LutLook(null, null, cube("x"), 101).problem());
        assertEquals("lut-strength", new LutLook(null, null, cube("x"), -1).problem());
        assertNull(new LutLook(null, null, cube("x"), 0).problem());
        assertEquals("lut-name", new LutLook(null, null, cube("a\"b"), 100).problem());
        assertEquals("lut", new LutLook(null, null, new LutLook.Cube(new byte[3], "x"), 100).problem());
        assertEquals("lut", new LutLook(null, null, new LutLook.Cube(one(0, 64, 0, 0), "x"), 100).problem());
        assertEquals("lut", new LutLook(null, null, new LutLook.Cube(one(0, -65, 0, 0), "x"), 100).problem());
    }

    @Test void theRangesAndNamesOfTheGrade() {
        String[] keys = { "grade-shadows-hue", "grade-shadows-saturation", "grade-shadows-luminance", "grade-midtones-hue", "grade-midtones-saturation", "grade-midtones-luminance",
            "grade-highlights-hue", "grade-highlights-saturation", "grade-highlights-luminance", "grade-global-hue", "grade-global-saturation", "grade-global-luminance", "grade-blending", "grade-balance" };
        int[][] range = { { 0, 359, 0 }, { 0, 100, 0 }, { -100, 100, 0 } };
        assertEquals(keys.length, LutGrade.COUNT);
        for (int i = 0; i < keys.length; i++) {
            assertEquals(keys[i], LutGrade.key(i));
            int[] want = i == 12 ? new int[] { 0, 100, 50 } : i == 13 ? new int[] { -100, 100, 0 } : range[i % 3];
            assertArrayEquals(want, new int[] { LutGrade.min(i), LutGrade.max(i), LutGrade.def(i) }, keys[i]);
        }
        assertEquals("SHADOWS HUE", LutGrade.rowName(0));
        assertEquals("GLOBAL LUM", LutGrade.rowName(11));
        assertEquals("BLENDING", LutGrade.rowName(12));
        assertEquals("BALANCE", LutGrade.rowName(13));
    }

    // ------------------------------------------------------------ lines
    private static LutLook read(String text) throws LutLook.BadValue {
        Map<String, String> kv = new HashMap<String, String>();
        assertNull(RecipeFormats.keys(text, kv));
        return LutLook.read(kv);
    }
    private static void refused(String key, String text) {
        assertEquals(key, assertThrows(LutLook.BadValue.class, () -> read(text), text).key, text);
    }

    @Test void theLinesReadBackAndLeaveTheDefaultsOut() throws Exception {
        assertEquals("", LutLook.NONE.lines());
        int[] m = new int[LutMix.COUNT]; m[1] = 4;
        int[] g = grade(LutGrade.SHADOWS, 200, 30, 0); g[LutGrade.index(LutGrade.GLOBAL, LutGrade.LUM)] = 7; g[LutGrade.BLENDING] = 0; g[LutGrade.BALANCE] = -100;
        LutLook l = new LutLook(m, g, cube("Teal (v2) & co"), 80);
        String[] lines = l.lines().split("\n"), want = { "#", "mixer-red-saturation: +4 # -20 .. +20", "#", "grade-shadows-hue: 200 # 0 .. 359", "grade-shadows-saturation: 30 # 0 .. 100",
            "grade-global-luminance: +7 # -100 .. +100", "grade-blending: 0 # 0 .. 100", "grade-balance: -100 # -100 .. +100", "#", "lut-name: \"Teal (v2) & co\"", "lut-strength: 80 # 0 .. 100", "lut: " + LutLook.base64(table(3)) };
        assertEquals(want.length, lines.length);
        for (int i = 0; i < want.length; i++) if (want[i].equals("#")) assertTrue(lines[i].startsWith("# ")); else assertEquals(want[i], lines[i]);
        assertEquals(l, read(l.lines()));
        String plain = new LutLook(null, null, cube("LUT"), 100).lines();
        assertFalse(plain.contains("lut-name") || plain.contains("lut-strength") || plain.contains("grade-") || plain.contains("mixer-"), plain);
        assertEquals(new LutLook(null, null, cube("LUT"), 100), read(plain));
        assertEquals(new LutLook(null, null, cube("LUT"), 0), read(new LutLook(null, null, cube("LUT"), 0).lines()), "strength 0 keeps the cube");
    }

    @Test void randomLooksReadBack() throws Exception {
        Random rnd = new Random(77);
        for (int k = 0; k < 100; k++) {
            int[] g = new int[LutGrade.COUNT];
            for (int i = 0; i < g.length; i++) g[i] = rnd.nextInt(4) == 0 ? LutGrade.def(i) : LutGrade.min(i) + rnd.nextInt(LutGrade.max(i) - LutGrade.min(i) + 1);
            LutLook l = new LutLook(randomMix(rnd), g, rnd.nextBoolean() ? new LutLook.Cube(table(k), "Look " + k) : null, rnd.nextInt(101));
            assertEquals(l, read(l.lines()));
            assertEquals(l, LutLook.fromFile(l.fileText()));
        }
    }

    @Test void aValueOutOfItsRangeOrShapeNamesItsKey() {
        for (int i = 0; i < LutMix.COUNT; i++) { refused(LutMix.key(i), LutMix.key(i) + ": " + (LutMix.max(i) + 1)); refused(LutMix.key(i), LutMix.key(i) + ": " + (-LutMix.max(i) - 1)); }
        for (int i = 0; i < LutGrade.COUNT; i++) {
            refused(LutGrade.key(i), LutGrade.key(i) + ": " + (LutGrade.max(i) + 1));
            refused(LutGrade.key(i), LutGrade.key(i) + ": " + (LutGrade.min(i) - 1));
            refused(LutGrade.key(i), LutGrade.key(i) + ": 1.5");
            refused(LutGrade.key(i), LutGrade.key(i) + ":");
        }
        String b64 = LutLook.base64(table(3)), lut = "lut: " + b64;
        refused("lut-strength", "lut-strength: 101\n" + lut);
        refused("lut-strength", "lut-strength: -1\n" + lut);
        refused("lut-strength", "lut-strength: full\n" + lut);
        refused("lut-name", "lut-name: \"\"\n" + lut);
        refused("lut-name", "lut-name: Caf\u00e9\n" + lut);
        refused("lut-name", "lut-name: 1234567890123456789012345\n" + lut);
        refused("lut-name", "lut-name: Teal");
        refused("lut-strength", "lut-strength: 100");
        refused("lut", "lut:");
        refused("lut", "lut: " + b64.substring(4));
        refused("lut", "lut: " + b64 + "AAAA");
        refused("lut", "lut: " + b64.substring(0, 1619) + "=");
        refused("lut", "lut: " + b64.substring(0, 1619) + "*");
        refused("lut", "lut: " + b64.substring(0, 1619) + "-");
        refused("lut", "lut: _" + b64.substring(1));
        refused("lut", "lut: " + LutLook.base64(one(7, 64, 0, 0)));
        refused("lut", "lut: " + LutLook.base64(one(7, 0, 0, -65)));
    }

    @Test void aBadTableIsNotQuotedWhole() {
        LutLook.BadValue e = assertThrows(LutLook.BadValue.class, () -> read("lut: " + LutLook.base64(one(7, 64, 0, 0))));
        assertEquals("AAAAAAAAAEAAAAAAAAAAAAAA...", e.value);
    }

    @Test void theTableIsStandardBase64() {
        byte[] t = table(3);
        assertEquals(java.util.Base64.getEncoder().encodeToString(t), LutLook.base64(t));
        assertTrue(LutLook.base64(t).indexOf('+') >= 0 && LutLook.base64(t).indexOf('/') >= 0, "the table has the two characters the link's alphabet spells otherwise");
        assertEquals(1620, LutLook.base64(t).length());
        assertArrayEquals(t, LutLook.unBase64(LutLook.base64(t)));
    }

    @Test void aCubeInThePreferencesReadsBack() {
        LutLook.Cube c = cube("Teal and Orange");
        assertEquals(c, LutLook.Cube.from(c.text()));
        assertNull(LutLook.Cube.from(null));
        assertNull(LutLook.Cube.from(""));
        assertNull(LutLook.Cube.from("AAAA x"));
        assertNull(LutLook.Cube.from(c.text() + "\u00e9"), "a name no file may hold");
    }

    // ------------------------------------------------------------ LUT/look.txt
    @Test void theStoredLookHasItsFormatFirst() {
        assertEquals("format: 1\n", LutLook.NONE.fileText());
        assertEquals(LutLook.NONE, LutLook.fromFile("format: 1\n"));
        LutLook l = new LutLook(null, grade(LutGrade.GLOBAL, 30, 20, 0), cube("x"), 5);
        assertTrue(l.fileText().startsWith("format: 1\n"));
        assertEquals(l, LutLook.fromFile(l.fileText()));
        assertFalse(LutLook.newerFile(l.fileText()));
        assertEquals(l, LutLook.fromFile(l.lines()), "a file without the line is the first version");
    }

    @Test void aStoredLookFromANewerAppIsKnownAndNotRead() {
        String newer = "format: 2\nmixer-red-hue: 5\n";
        assertTrue(LutLook.newerFile(newer));
        assertNull(LutLook.fromFile(newer));
        assertTrue(LutLook.newerFile("# a newer layout\r\nformat: 12\r\nlayers:\r\n  - cube\r\n"), "even one this app cannot take apart");
    }

    @Test void aDamagedStoredLookIsNoLookAndNotANewerOne() {
        for (String s : new String[] { null, "format: x", "format: 0", "1,2,3", "format: 1\nmixer-red-hue: 99", "format: 1\nlut: AAAA" }) {
            assertNull(LutLook.fromFile(s), String.valueOf(s));
            assertFalse(LutLook.newerFile(s), String.valueOf(s));
        }
    }

    @Test void theLogSaysWhatIsOn() {
        assertFalse(LutLook.NONE.toString().contains("grade") || LutLook.NONE.toString().contains("cube"));
        String s = new LutLook(null, grade(0, 1, 2, 3), cube("Teal"), 40).toString();
        assertTrue(s.contains("grade 1,2,3,0") && s.contains("cube \"Teal\" 40%"), s);
    }
}
