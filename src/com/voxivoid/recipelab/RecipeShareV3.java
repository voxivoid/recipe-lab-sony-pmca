package com.voxivoid.recipelab;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;

/**
 * Version 3 of the recipe link ({@link RecipeShare}): the recipe as one whole number, as small as its values allow, so that
 * even a recipe with a LUT fits a QR code. {@link Writer} folds each value into the number and {@link Reader} takes them out
 * again in the same order; a value with {@code n} equally likely choices multiplies the number by {@code n}, a likely one
 * (a table's {@code f} chances in 1024) by less. docs/DEVELOPMENT.md "Recipe share code" has the whole format; Studio's
 * {@code recipe_share_v3.dart} and recipelab.io's {@code recipeShareV3.ts} are the same, and
 * test/fixtures/recipe-share-vectors.tsv holds all three to it. Every constant below is frozen: another value is another
 * version.
 *
 * The LUT's table is rounded, the one thing in a link that is: each of the {@link LutModel#PLANE} nodes to its own
 * {@link #STEPS step}, coarser the less it weighs in any colour a photo can hold, and a node hardly any colour reaches is
 * not written at all. On 275 film looks that moves a colour by 0.3 on average (ΔE), too little to see. A table already
 * rounded stays as it is, so a recipe passed on again does not drift.
 *
 * Camera-free (tools/test.sh): no android.* import may appear here.
 */
final class RecipeShareV3 {
    private RecipeShareV3() {}

    /** the chances a table's row adds up to */
    private static final int TOTAL = 1024;
    /** the check value's choices, a prime: a damaged code passes it once in as many */
    private static final int CHECK = 65521;

    /** Each node's step, a base 36 digit, in the table's order (Y, then Cb, then Cr); 0: the node is not written. */
    private static final String STEPS =
            "00000000000000000000nlllll000e6666c000e5446f000e5457j000e5469v000e568g0000e8bj000"
            + "0000000000dccccccd07444444407444444507444444607444444707444444807444444c0c5555590"
            + "ohhhhhhh07444444487444444487444444487444444487444444487444444488444444480iiiiiiip"
            + "0a55555c0c44444470844444470744444470644444470544444470444444470eddddddd0000000000"
            + "000kc8e0000h865e00009655e000l7545e000g6445e000d6666e000mmmmmp00000000000000000000";

    /** The nodes a value is told from: how far back in Y, Cb and Cr. */
    private static final int[][] NEAR = { { 0, 0, -1 }, { 0, -1, 0 }, { 0, -1, -1 }, { 0, -1, 1 }, { 0, 0, -2 }, { 0, -2, 0 },
            { -1, 0, 0 }, { -1, 0, -1 }, { -1, -1, 0 }, { -1, 0, 1 }, { -1, 1, 0 }, { -2, 0, 0 } };
    /** What each of {@link #NEAR} weighs, in 64ths, by whether the node has a Y (4), a Cb (2) and a Cr (1) before it. */
    private static final int[][] WEIGHTS = {
            { 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0 },
            { 64, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0 },
            { 64, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0 },
            { 64, 19, -39, 12, -7, -4, 0, 0, 19, 0, 0, 0 },
            { 64, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0 },
            { 66, 2, 2, 2, -25, 2, 8, -15, 8, 10, 3, 0 },
            { 70, 6, 6, -1, 6, -29, 9, 9, -23, 3, 9, 12 },
            { 50, 42, -34, 8, -4, -4, -4, -1, -1, 2, 8, 1 } };

    /** The neighbours whose misses tell how far off the next value will be, and their weights. */
    private static final int[][] MISSES = { { 0, 0, -1, 4 }, { 0, -1, 0, 4 }, { -1, 0, 0, 4 }, { 0, -1, -1, 2 }, { 0, -1, 1, 2 } };
    /** the weight of the same node's miss in each of the planes before */
    private static final int MISS_PLANE = 3;
    /** the miss of a value with nothing before it, and the largest that counts, in 64ths of a step */
    private static final int MISS_START = 80, MISS_MAX = 768;
    /** where one row of {@link #RESIDUALS} ends and the next begins, in 64ths of a step */
    private static final int[] EDGES = { 8, 16, 24, 34, 48, 68, 100, 160 };
    /** The chances of a value being 0, 1 … 9, and 10 or more steps off, for each size of the misses around it. */
    private static final int[][] RESIDUALS = {
            { 660, 314, 19, 14, 2, 5, 2, 2, 2, 2, 2 },
            { 680, 305, 21, 4, 2, 2, 2, 2, 2, 2, 2 },
            { 599, 370, 33, 8, 2, 2, 2, 2, 2, 2, 2 },
            { 529, 419, 52, 10, 2, 2, 2, 2, 2, 2, 2 },
            { 487, 426, 79, 16, 4, 2, 2, 2, 2, 2, 2 },
            { 383, 451, 129, 35, 10, 6, 2, 2, 2, 2, 2 },
            { 317, 425, 167, 70, 23, 10, 4, 2, 2, 2, 2 },
            { 262, 347, 205, 108, 49, 27, 11, 7, 4, 2, 2 },
            { 265, 211, 170, 159, 65, 63, 37, 17, 12, 7, 18 } };
    private static final int FAR = 10, FAR_MORE = 23;

    /** The characters of a name, {@link CustomRecipes#nameChar}'s. */
    static final String CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789 -.'()&+";
    /** Their chances at the start of a word (at the name's start, or after a character that is no letter or digit), and in one. */
    private static final int[][] LETTERS = {
            { 11, 17, 28, 5, 7, 25, 17, 9, 8, 4, 18, 10, 10, 16, 4, 26, 4, 4, 25, 7, 4, 14, 8, 4, 4, 4, 13, 4, 19, 4, 7, 78, 5, 8, 20,
              4, 39, 4, 4, 17, 4, 90, 4, 9, 15, 9, 4, 9, 9, 14, 4, 4, 4, 48, 13, 13, 30, 10, 33, 11, 11, 4, 4, 41, 4, 4, 17, 4, 4, 75 },
            { 4, 4, 4, 4, 4, 4, 4, 4, 4, 4, 4, 4, 4, 4, 4, 4, 4, 4, 4, 4, 4, 4, 4, 4, 4, 4, 75, 4, 18, 38, 43, 7, 8, 8, 63,
              15, 16, 42, 11, 22, 81, 13, 4, 59, 20, 35, 24, 6, 4, 7, 7, 4, 66, 4, 4, 4, 4, 4, 8, 4, 4, 4, 144, 12, 4, 4, 4, 4, 4, 4 } };

    /** {@link #STEPS} as numbers */
    private static final int[] STEP = new int[LutModel.PLANE];
    static { for (int i = 0; i < STEP.length; i++) STEP[i] = Character.digit(STEPS.charAt(i), 36); }

    /** a number that cannot be read */
    static final class Bad extends Exception {}

    // ------------------------------------------------------------ the number
    /** Takes the values first to last; {@link #number} folds them, last to first, so that they come out in this order. */
    static final class Writer {
        private final List<int[]> values = new ArrayList<int[]>();   // { cum, chances, total }
        private int check = 0;

        /** another with the same values so far */
        Writer copy() {
            Writer w = new Writer();
            w.values.addAll(values);
            w.check = check;
            return w;
        }

        private void add(int cum, int chances, int total, int v) {
            values.add(new int[] { cum, chances, total });
            check = mixed(check, v);
        }

        /** {@code v}, one of 0..{@code n}-1 */
        void put(int n, int v) {
            if (v < 0 || v >= n) throw new IllegalArgumentException(v + " of " + n);
            add(v, 1, n, v);
        }

        /** {@code v}, one of 0..{@code n}-1 that is mostly {@code usual}: a bit says whether it is */
        void put(int n, int usual, int v) {
            put(2, v == usual ? 0 : 1);
            if (v != usual) put(n - 1, v < usual ? v : v - 1);
        }

        /** {@code v}, with the chances of {@code row} */
        void put(int[] row, int v) {
            int cum = 0;
            for (int i = 0; i < v; i++) cum += row[i];
            add(cum, row[v], TOTAL, v);
        }

        void name(String s) {
            put(CustomRecipes.NAME_MAX, s.length() - 1);
            for (int i = 0; i < s.length(); i++) put(LETTERS[inWord(s, i)], CHARS.indexOf(s.charAt(i)));
        }

        BigInteger number() {
            BigInteger x = BigInteger.valueOf(check);
            for (int i = values.size() - 1; i >= 0; i--) {
                int[] v = values.get(i);
                BigInteger[] qr = x.divideAndRemainder(BigInteger.valueOf(v[1]));
                x = qr[0].multiply(BigInteger.valueOf(v[2])).add(BigInteger.valueOf(qr[1].intValue() + v[0]));
            }
            return x;
        }
    }

    /** Takes the values {@link Writer} put out of the number again, first to last. */
    static final class Reader {
        private BigInteger x;
        private int check = 0;
        Reader(BigInteger x) { this.x = x; }

        /** one of 0..{@code n}-1 */
        int next(int n) {
            BigInteger[] qr = x.divideAndRemainder(BigInteger.valueOf(n));
            x = qr[0];
            int v = qr[1].intValue();
            check = mixed(check, v);
            return v;
        }

        /** one of 0..{@code n}-1 that is mostly {@code usual} */
        int next(int n, int usual) {
            if (next(2) == 0) return usual;
            int v = next(n - 1);
            return v < usual ? v : v + 1;
        }

        /** one with the chances of {@code row} */
        int next(int[] row) {
            BigInteger[] qr = x.divideAndRemainder(BigInteger.valueOf(TOTAL));
            int at = qr[1].intValue(), v = 0, cum = 0;
            while (at >= cum + row[v]) cum += row[v++];
            x = qr[0].multiply(BigInteger.valueOf(row[v])).add(BigInteger.valueOf(at - cum));
            check = mixed(check, v);
            return v;
        }

        String name() {
            int n = next(CustomRecipes.NAME_MAX) + 1;
            StringBuilder s = new StringBuilder();
            for (int i = 0; i < n; i++) s.append(CHARS.charAt(next(LETTERS[inWord(s, i)])));
            return s.toString();
        }

        /** every value is out: what is left must be the check over them */
        void end() throws Bad { if (!x.equals(BigInteger.valueOf(check))) throw new Bad(); }
    }

    private static int mixed(int check, int v) { return (check * 4099 + v + 1) % CHECK; }

    /** 1 when the character at {@code i} follows a letter or a digit */
    private static int inWord(CharSequence s, int i) { return i > 0 && CHARS.indexOf(s.charAt(i - 1)) < 62 ? 1 : 0; }

    // ------------------------------------------------------------ the LUT's table
    /** a table as a link holds it: every value rounded to its node's step */
    static byte[] rounded(byte[] table) {
        Walk w = new Walk();
        for (int i = 0; i < table.length; i++) if (w.at(i)) w.set(index(table[i], w.step));
        return w.table();
    }

    /** the step a value is nearest to, a half up */
    private static int index(int v, int step) { return floorDiv(2 * v + step, 2 * step); }

    /**
     * The table after a value 0..1: 0, each value as how many steps it is off from what the ones before it tell; 1, each as
     * its own step, for a table with no pattern, which would take more the other way.
     */
    static void put(Writer out, byte[] table, boolean plain) {
        out.put(2, plain ? 1 : 0);
        Walk w = new Walk();
        for (int i = 0; i < table.length; i++) {
            if (!w.at(i)) continue;
            int ix = index(table[i], w.step);
            if (plain) out.put(w.high() - w.low() + 1, ix - w.low());
            else {
                int off = ix - w.expected, size = Math.abs(off);
                out.put(w.row, Math.min(size, FAR));
                if (size >= FAR) out.put(FAR_MORE, size - FAR);
                if (size > 0) out.put(2, off < 0 ? 1 : 0);
            }
            w.set(ix);
        }
    }

    static byte[] table(Reader in) throws Bad {
        boolean plain = in.next(2) == 1;
        Walk w = new Walk();
        for (int i = 0; i < LutModel.BYTES; i++) {
            if (!w.at(i)) continue;
            int ix;
            if (plain) ix = w.low() + in.next(w.high() - w.low() + 1);
            else {
                int size = in.next(w.row);
                if (size == FAR) size += in.next(FAR_MORE);
                ix = w.expected + (size > 0 && in.next(2) == 1 ? -size : size);
                if (ix < w.low() || ix > w.high()) throw new Bad();
            }
            w.set(ix);
        }
        return w.table();
    }

    /** Goes over the table's values in order, telling each from those before it; in whole numbers, so every app agrees. */
    private static final class Walk {
        private final int[] value = new int[LutModel.BYTES], miss = new int[LutModel.BYTES];
        private int at, told;
        /** the value's step, how many of them it is expected to be, and its row of {@link #RESIDUALS} */
        int step, expected;
        int[] row;

        /** Goes to value {@code i}; false when it is not written, and is set to what the ones before it tell. */
        boolean at(int i) {
            at = i;
            int plane = i / LutModel.PLANE * LutModel.PLANE, n = i - plane, y = n / 81, b = n / 9 % 9, r = n % 9;
            int[] weights = WEIGHTS[(y > 0 ? 4 : 0) + (b > 0 ? 2 : 0) + (r > 0 ? 1 : 0)];
            told = 0;
            if (n > 0) for (int k = 0; k < NEAR.length; k++) told += weights[k] * value[plane + near(NEAR[k], n, y, b, r)];
            told = Math.max(64 * LutModel.LO, Math.min(64 * LutModel.HI, told));
            step = STEP[n];
            if (step == 0) { value[i] = floorDiv(told + 32, 64); return false; }
            expected = floorDiv(2 * told + 64 * step, 128 * step);
            int sum = 0, of = 0;
            for (int[] m : MISSES) {
                int yy = y + m[0], bb = b + m[1], rr = r + m[2], k = yy * 81 + bb * 9 + rr;
                if (yy < 0 || bb < 0 || rr < 0 || rr > 8 || STEP[k] == 0) continue;
                sum += m[3] * miss[plane + k]; of += m[3];
            }
            for (int p = i - LutModel.PLANE; p >= 0; p -= LutModel.PLANE) { sum += MISS_PLANE * miss[p]; of += MISS_PLANE; }
            int around = of == 0 ? MISS_START : sum / of, c = 0;
            while (c < EDGES.length && around >= EDGES[c]) c++;
            row = RESIDUALS[c];
            return true;
        }

        /** node {@code n}'s neighbour {@code d} back, held inside the grid; the last node before {@code n} when that one is not known yet */
        private static int near(int[] d, int n, int y, int b, int r) {
            int k = (y + d[0] < 0 ? y : y + d[0]) * 81 + inGrid(b + d[1]) * 9 + inGrid(r + d[2]);
            return k < n ? k : r > 0 ? n - 1 : b > 0 ? n - 9 : n - 81;
        }
        private static int inGrid(int v) { return Math.max(0, Math.min(8, v)); }

        int low() { return index(LutModel.LO, step); }
        int high() { return index(LutModel.HI, step); }

        /** the value is {@code ix} steps */
        void set(int ix) {
            value[at] = Math.max(LutModel.LO, Math.min(LutModel.HI, ix * step));
            miss[at] = Math.min(MISS_MAX, Math.abs(value[at] * 64 - told) / step);
        }

        byte[] table() {
            byte[] t = new byte[value.length];
            for (int i = 0; i < t.length; i++) t[i] = (byte) value[i];
            return t;
        }
    }

    /** Math.floorDiv, which the camera's Android does not have */
    private static int floorDiv(int a, int b) { return a >= 0 ? a / b : -((-a + b - 1) / b); }
}
