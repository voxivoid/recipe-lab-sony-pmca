package com.voxivoid.recipelab;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Everything of a recipe that goes into the camera's 3D LUT: a .cube look as Studio fitted it to the camera's table, the
 * colour mixer and tone points ({@link LutMix}), and the grading wheels ({@link LutGrade}). It holds the sliders and the
 * cube's own table; {@link #delta} composes them into the table the root helper (rlisp lutmix) adds to the camera's.
 *
 * Immutable, and always in one form, so two equal looks are {@link #equals}: a grade that changes nothing is dropped whole,
 * and a look without a cube has no name or strength of one.
 *
 * Its lines ({@link #lines}, {@link #read}) are the recipe file's from format 4 on ({@link RecipeFormatV4}) and those of
 * LUT/look.txt ({@link #fileText}), where the app keeps the stored look.
 *
 * Camera-free (tools/test.sh): no android.* import may appear here.
 */
final class LutLook {
    static final int STRENGTH_MAX = 100;
    static final String CUBE_NAME = "LUT";
    static final String K_CUBE = "lut", K_NAME = "lut-name", K_STRENGTH = "lut-strength";
    /** no mixer, no grade, no cube: the camera's own colours */
    static final LutLook NONE = new LutLook(null, null, null, STRENGTH_MAX);

    /** a .cube look as the camera's table, and its display name; never changed, only replaced */
    static final class Cube {
        final String name;
        private final byte[] table;
        Cube(byte[] table, String name) { this.table = table.clone(); this.name = name; }

        /** the {@link LutModel#BYTES} table values, a copy */
        byte[] table() { return table.clone(); }

        /** null when the table and name are ones a file may hold, else the key of the one that is not */
        String problem() {
            if (table.length != LutModel.BYTES) return K_CUBE;
            for (byte b : table) if (b < LutModel.LO || b > LutModel.HI) return K_CUBE;
            return nameOk(name) ? null : K_NAME;
        }

        @Override public boolean equals(Object o) { return o instanceof Cube && ((Cube) o).name.equals(name) && Arrays.equals(((Cube) o).table, table); }
        @Override public int hashCode() { return Arrays.hashCode(table) * 31 + name.hashCode(); }

        /** the cube on one line, as the app's preferences keep it: its table, then its name */
        String text() { return base64(table) + " " + name; }
        /** the cube {@link #text} wrote; null for anything else */
        static Cube from(String s) {
            int at = s == null ? -1 : s.indexOf(' ');
            byte[] t = at < 0 ? null : unBase64(s.substring(0, at));
            Cube c = t == null ? null : new Cube(t, s.substring(at + 1));
            return c == null || c.problem() != null ? null : c;
        }
    }

    private final int[] mix, grade;
    /** the .cube look, or null */
    final Cube cube;
    /** how much of the cube is on, in percent; {@link #STRENGTH_MAX} without one */
    final int strength;

    /** {@code mix} and {@code grade} null: none */
    LutLook(int[] mix, int[] grade, Cube cube, int strength) {
        this.mix = mix == null ? new int[LutMix.COUNT] : mix.clone();
        this.grade = grade == null || LutGrade.neutral(grade) ? LutGrade.none() : grade.clone();
        this.cube = cube;
        this.strength = cube == null ? STRENGTH_MAX : strength;
    }

    static LutLook ofMix(int[] mix) { return new LutLook(mix, null, null, STRENGTH_MAX); }

    /** the {@link LutMix#COUNT} mixer and tone values, a copy */
    int[] mix() { return mix.clone(); }
    /** the {@link LutGrade#COUNT} grading values, a copy */
    int[] grade() { return grade.clone(); }

    /** nothing in it: the camera's own table. A cube counts even at strength 0, as it can be raised again */
    boolean neutral() { return cube == null && LutMix.neutral(mix) && LutGrade.neutral(grade); }

    /** null when every value is within its range, else the file key of the first that is not */
    String problem() {
        int i = LutMix.problem(mix);
        if (i >= 0) return LutMix.key(i);
        i = LutGrade.problem(grade);
        if (i >= 0) return LutGrade.key(i);
        if (strength < 0 || strength > STRENGTH_MAX) return K_STRENGTH;
        return cube == null ? null : cube.problem();
    }

    @Override public boolean equals(Object o) {
        if (!(o instanceof LutLook)) return false;
        LutLook l = (LutLook) o;
        return Arrays.equals(l.mix, mix) && Arrays.equals(l.grade, grade) && l.strength == strength && (cube == null ? l.cube == null : cube.equals(l.cube));
    }
    @Override public int hashCode() { return (Arrays.hashCode(mix) * 31 + Arrays.hashCode(grade)) * 31 + (cube == null ? 0 : cube.hashCode()) + strength; }

    /** for the log, in English */
    @Override public String toString() {
        return "mix " + LutMix.text(mix) + (LutGrade.neutral(grade) ? "" : " grade " + LutMix.text(grade))
                + (cube == null ? "" : " cube \"" + cube.name + "\" " + strength + "%");
    }

    /** a half rounds up although the way to the colour and back left it a hair short: Studio must round it the same way */
    private static final double TIE = 1e-7;

    /**
     * The {@link LutModel#BYTES} bytes to add to the camera's own table: every node's colour taken through the cube, the
     * mixer and tone, then the grade, each step working on the one before it, and rounded once at the end.
     */
    byte[] delta() {
        byte[] out = new byte[LutModel.BYTES];
        LutGrade g = LutGrade.neutral(grade) ? null : new LutGrade(grade);
        double[] node = new double[3], c = new double[3];
        for (int n = 0; n < LutModel.PLANE; n++) {
            LutModel.node(n, node);
            for (int k = 0; k < 3; k++) c[k] = node[k] + (cube == null ? 0 : cube.table[k * LutModel.PLANE + n] * strength / 100.0);
            LutModel.fromGrid(c);
            LutMix.apply(c, mix);
            if (g != null) g.apply(c);
            LutModel.toGrid(c);
            for (int k = 0; k < 3; k++)
                out[k * LutModel.PLANE + n] = (byte) Math.max(LutModel.LO, Math.min(LutModel.HI, Math.floor(c[k] - node[k] + 0.5 + TIE)));
        }
        return out;
    }

    // ------------------------------------------------------------ the lines of a file
    /** a value a file may not hold: its key, and the value as a message quotes it */
    static final class BadValue extends Exception {
        final String key, value;
        BadValue(String key, String value) {
            super(key);
            this.key = key; this.value = value.length() > 24 ? value.substring(0, 24) + "..." : value;   // a table is 1620 characters
        }
    }

    /** the look as {@code key: value} lines, each value at its default left out; nothing for {@link #NONE} */
    String lines() {
        StringBuilder s = new StringBuilder();
        if (!LutMix.neutral(mix)) {
            s.append("# colour mixer and tone, each entry 0 when left out\n");
            for (int i = 0; i < LutMix.COUNT; i++) if (mix[i] != 0)
                line(s, LutMix.key(i), signed(mix[i]), "-" + LutMix.max(i) + " .. +" + LutMix.max(i));
        }
        if (!LutGrade.neutral(grade)) {
            s.append("# colour grading, each entry 0 when left out, blending 50\n");
            for (int i = 0; i < LutGrade.COUNT; i++) if (grade[i] != LutGrade.def(i))
                line(s, LutGrade.key(i), LutGrade.signed(i) ? signed(grade[i]) : String.valueOf(grade[i]),
                        LutGrade.min(i) + " .. " + (LutGrade.signed(i) ? "+" : "") + LutGrade.max(i));
        }
        if (cube != null) {
            s.append("# a .cube look as the camera's table: made by Recipe Lab Studio, not to be edited by hand\n");
            if (!cube.name.equals(CUBE_NAME)) line(s, K_NAME, RecipeFormatV1.quoted(cube.name), null);
            if (strength != STRENGTH_MAX) line(s, K_STRENGTH, String.valueOf(strength), "0 .. " + STRENGTH_MAX);
            line(s, K_CUBE, base64(cube.table), null);
        }
        return s.toString();
    }

    private static void line(StringBuilder s, String key, String value, String comment) {
        s.append(key).append(": ").append(value);
        if (comment != null) s.append(" # ").append(comment);
        s.append('\n');
    }

    private static String signed(int v) { return v > 0 ? "+" + v : String.valueOf(v); }

    /** the look in a file's keys; other keys are not looked at */
    static LutLook read(Map<String, String> kv) throws BadValue {
        int[] mix = new int[LutMix.COUNT], grade = new int[LutGrade.COUNT];
        for (int i = 0; i < LutMix.COUNT; i++) mix[i] = number(kv, LutMix.key(i), -LutMix.max(i), LutMix.max(i), 0);
        for (int i = 0; i < LutGrade.COUNT; i++) grade[i] = number(kv, LutGrade.key(i), LutGrade.min(i), LutGrade.max(i), LutGrade.def(i));
        int strength = number(kv, K_STRENGTH, 0, STRENGTH_MAX, STRENGTH_MAX);
        String name = kv.get(K_NAME), text = kv.get(K_CUBE);
        if (name != null && !nameOk(name = name.trim())) throw new BadValue(K_NAME, name);
        if (text == null) {                                      // a name or strength of nothing: the table was lost
            if (name != null) throw new BadValue(K_NAME, name);
            if (kv.containsKey(K_STRENGTH)) throw new BadValue(K_STRENGTH, kv.get(K_STRENGTH));
            return new LutLook(mix, grade, null, STRENGTH_MAX);
        }
        byte[] table = unBase64(text);
        Cube cube = table == null ? null : new Cube(table, name == null ? CUBE_NAME : name);
        if (cube == null || cube.problem() != null) throw new BadValue(K_CUBE, text);
        return new LutLook(mix, grade, cube, strength);
    }

    private static int number(Map<String, String> kv, String key, int min, int max, int def) throws BadValue {
        String v = kv.get(key);
        if (v == null) return def;
        Integer n = CustomRecipes.integer(v);
        if (n == null || n < min || n > max) throw new BadValue(key, v);
        return n;
    }

    /** a cube's name follows a recipe name's rules */
    private static boolean nameOk(String n) { return n.equals(n.trim()) && CustomRecipes.nameProblem(n, java.util.Collections.<String>emptyList(), null) == null; }

    // ------------------------------------------------------------ LUT/look.txt: the look stored in the camera
    static final String FILE = "look.txt";
    static final int FILE_FORMAT = 1;

    String fileText() { return "format: " + FILE_FORMAT + "\n" + lines(); }

    private static final Pattern FORMAT_LINE = Pattern.compile("(?m)^format:(?:[ \\t]+(\\d{1,4})[ \\t]*\\r?$)?");

    /** the format of a look.txt, whatever the rest of it looks like, as a newer one may; 0 when it cannot be told */
    static int fileFormat(String text) {
        if (text == null) return 0;
        Matcher m = FORMAT_LINE.matcher(text);
        return !m.find() ? 1 : m.group(1) == null ? 0 : Integer.parseInt(m.group(1));
    }

    /** whether a newer app wrote it: not read, and never written over */
    static boolean newerFile(String text) { return fileFormat(text) > FILE_FORMAT; }

    /** the look {@link #fileText} wrote; null for no file, a damaged one or a newer one */
    static LutLook fromFile(String text) {
        Map<String, String> kv = new HashMap<String, String>();
        if (fileFormat(text) != 1 || RecipeFormats.keys(text, kv) != null) return null;
        try { return read(kv); } catch (BadValue e) { return null; }
    }

    // ------------------------------------------------------------ base64 (java.util.Base64 is not on the camera's Android)
    /** a table's length is a multiple of three, so its base64 never needs padding */
    static String base64(byte[] table) { return RecipeShare.base64Url(table).replace('-', '+').replace('_', '/'); }

    /** the bytes of a table's base64; null for anything but {@link LutModel#BYTES} of them */
    static byte[] unBase64(String s) {
        if (s.length() != LutModel.BYTES / 3 * 4 || s.indexOf('-') >= 0 || s.indexOf('_') >= 0) return null;
        int[] v = RecipeShare.unBase64Url(s.replace('+', '-').replace('/', '_'));
        if (v == null) return null;
        byte[] b = new byte[v.length];
        for (int i = 0; i < v.length; i++) b[i] = (byte) v[i];
        return b;
    }
}
