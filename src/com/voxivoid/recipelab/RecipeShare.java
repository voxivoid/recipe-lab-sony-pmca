package com.voxivoid.recipelab;

import java.io.ByteArrayOutputStream;

/**
 * A custom recipe as a link, for QR codes: {@code https://recipelab.io/r#<code>}. Recipe Lab Studio reads and writes
 * the same links (its {@code RecipeShare}): a phone's camera opens Studio with it, and Read Recipe QR Code here adds it.
 * The code is base64url, without padding, of these bytes (docs/DEVELOPMENT.md "Recipe share code"). The link is the
 * same for every version: byte 0 says how to read the rest.
 *
 * <pre>
 *  0      the version: 1 for a recipe without a picture profile, 2 for one with, 3 for one with a {@link LutLook}
 *  1      camera family: 0 {@link RecipeFormatV2#FAMILY}, the only one this app reads; another is refused
 *  2      style, index in {@link #STYLES} (runtime names, not the stored enum)
 *  3 4 5  saturation, contrast, sharpness, plus 3
 *  6      white balance: 0 auto, 1 keep, 25..99 the kelvin / 100
 *  7 8    amber-blue, green-magenta, plus 7
 *  9      exposure in thirds, plus 15
 *  10     DRO: 0 off, 1..5, 6 auto
 *  11     effect, index in {@link Recipes#PE_KEYS}
 *  12     effect option, index in {@link Recipes#subValues}; 0 for an effect without one
 *  13..   version 1: the name, ASCII, as {@link CustomRecipes#nameChar} allows, 1..24 characters
 * </pre>
 *
 * Version 2 is version 1 with the picture profile ({@link IspProfiles.Look}, as {@link IspProfiles.Look#normal} keeps it) between
 * the effect option and the name:
 *
 * <pre>
 *  13     gamma, index in {@link IspProfiles#CURVE_CODES}: 1..CURVES-1 (0, no profile, is a version 1 link)
 *  14     colour mode, index in {@link IspProfiles#GAMUT_CODES}
 *  15     black level, plus 15
 *  16     black gamma, plus 7
 *  17     black gamma range, index in {@link IspProfiles#RANGE_CODES}
 *  18     knee: 0 off, else the point in percent, 75..105
 *  19     knee slope, plus 5
 *  20     colour saturation, plus 32
 *  21     colour phase, plus 7
 *  22     s-curve, plus 7
 *  23..   the name, as version 1's
 * </pre>
 *
 * Version 3 carries what goes into the camera's 3D LUT ({@link LutLook}), with or without a picture profile. After byte 12:
 *
 * <pre>
 *  13     the parts that follow, a bit each: 1 picture profile, 2 mixer and tone, 4 grading, 8 LUT. Any other bit, and none
 *         of 2, 4 and 8, is invalid
 *  then the parts there are, in this order:
 *         picture profile, 10 bytes: version 2's 13..22
 *         mixer and tone, {@link LutMix#COUNT} bytes: each value in file key order plus its maximum
 *         grading, 18 bytes: for shadows, midtones, highlights, global the hue (two bytes, high first), saturation,
 *           luminance plus 100; then blending, balance plus 100
 *         LUT: strength, the length of its name (1..24), the name, the table's {@link LutModel#BYTES} values plus 64
 *  then   the name, as version 1's
 * </pre>
 *
 * A part that changes nothing is not written; one read is dropped, and a link left with none of the three is invalid.
 * Without a LUT a link is at most 150 characters; with one about 1,800, too many for a QR code on a camera's or a phone's
 * screen, so {@link #fitsQr} says no and such a recipe is shared as a link only (RECIPES/LINKS.TXT).
 *
 * A recipe is written in the oldest version that can hold it: without a profile, version 1, so apps that predate version
 * 2 read it; they refuse a version 2 link rather than read it without its profile, and a version 3 one likewise. Bytes
 * 2..12 are this family's; a later family has its own after byte 1.
 *
 * <h3>New versions</h3>
 * Assume this format grows. A version holds a fixed vocabulary (the tables below, the ranges); the tables are frozen, so a
 * new style, effect, gamma or colour mode goes at the end <b>and</b> a recipe that uses one is written in a new version,
 * never in one an older app already reads, which would find a value it does not know. The version byte is how an app that
 * predates a link knows to say so: a version or a family it does not know is {@link #needsNewerApp}, and the person is told
 * to update the app — never "invalid". Anything else wrong with a link (a value out of its range, a broken name, a
 * truncated code) is invalid. IspProfilesTest and RecipeShareTest pin each version's vocabulary and fail when one grows.
 * test/fixtures/recipe-share-vectors.tsv is the same file in all three repos (the apps and recipelab.io).
 */
public final class RecipeShare {
    private RecipeShare() {}

    /** the version of a recipe without a picture profile, of one with, and of one with a mixer, tone, grade or LUT */
    public static final int VERSION = 1, VERSION_PROFILE = 2, VERSION_LUT = 3;
    public static final String PREFIX = "https://recipelab.io/r#";
    private static final String WWW_PREFIX = "https://www.recipelab.io/r#";
    /** this family's code in byte 1 */
    static final int FAMILY_CODE = 0;
    private static final int HEAD = 13;
    /** version 3's parts, the bits of byte 13 */
    private static final int PART_PROFILE = 1, PART_MIX = 2, PART_GRADE = 4, PART_CUBE = 8;

    /** Style codes, by runtime name: frozen. */
    static final String[] STYLES = { "standard", "vivid", "neutral", "portrait", "landscape", "mono", "clear", "deep",
            "light", "sunset", "night", "red-leaves", "sepia" };

    private static final String B64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_";

    /** The link for {@code r}, in the oldest version that holds it; null when its name or a value is one a recipe cannot hold. */
    public static String encode(Recipes.Recipe r) {
        String name = r.name == null ? "" : r.name.trim();
        if (CustomRecipes.problem(r) != null || !nameOk(name)) return null;
        int style = styleCode(r.style);
        if (style < 0) return null;
        IspProfiles.Look l = r.hasProfile() ? r.look.normal() : null;
        if (l != null && l.curve == IspProfiles.OFF) l = null;
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        b.write(r.hasLut() ? VERSION_LUT : l != null ? VERSION_PROFILE : VERSION);
        b.write(FAMILY_CODE);
        b.write(style);
        b.write(r.sat + 3);
        b.write(r.con + 3);
        b.write(r.sharp + 3);
        b.write(r.wbMode == Params.WB_AUTO ? 0 : r.wbMode == Params.WB_KELVIN ? r.kelvin / 100 : 1);
        b.write(r.ab + 7);
        b.write(r.gm + 7);
        b.write(r.ev + 15);
        b.write(r.dro);
        b.write(r.pe);
        b.write(Recipes.subValues(r.pe) == null ? 0 : r.sub);
        if (!r.hasLut()) {
            if (l != null) writeProfile(b, l);
        } else {
            int[] mix = r.lut.mix(), grade = r.lut.grade();
            boolean hasMix = !LutMix.neutral(mix), hasGrade = !LutGrade.neutral(grade);
            LutLook.Cube cube = r.lut.cube;
            b.write((l != null ? PART_PROFILE : 0) | (hasMix ? PART_MIX : 0) | (hasGrade ? PART_GRADE : 0) | (cube != null ? PART_CUBE : 0));
            if (l != null) writeProfile(b, l);
            if (hasMix) for (int i = 0; i < LutMix.COUNT; i++) b.write(mix[i] + LutMix.max(i));
            if (hasGrade) for (int i = 0; i < LutGrade.COUNT; i++) {
                int v = grade[i] - LutGrade.min(i);
                if (LutGrade.isHue(i)) b.write(v >> 8);
                b.write(v);
            }
            if (cube != null) {
                b.write(r.lut.strength);
                b.write(cube.name.length());
                writeText(b, cube.name);
                for (byte v : cube.table()) b.write(v - LutModel.LO);
            }
        }
        writeText(b, name);
        return PREFIX + base64Url(b.toByteArray());
    }

    /** ASCII only: what a name may hold */
    private static void writeText(ByteArrayOutputStream b, String s) { for (int i = 0; i < s.length(); i++) b.write(s.charAt(i)); }

    private static void writeProfile(ByteArrayOutputStream b, IspProfiles.Look l) {
        b.write(l.curve);
        b.write(l.gamut);
        b.write(l.black + IspProfiles.BLACK_MAX);
        b.write(l.blackGamma + IspProfiles.BGAMMA_MAX);
        b.write(l.range);
        b.write(l.knee == IspProfiles.KNEE_OFF ? 0 : l.knee);
        b.write(l.slope + IspProfiles.SLOPE_MAX);
        b.write(l.sat + IspProfiles.SAT_MAX);
        b.write(l.phase + IspProfiles.PHASE_MAX);
        b.write(l.contrast + IspProfiles.CONTRAST_MAX);
    }

    /** Whether {@code r}'s link fits a QR code a screen can show: not with a LUT, whose table alone is 1,620 characters. */
    public static boolean fitsQr(Recipes.Recipe r) { return r.lut == null || r.lut.cube == null; }

    /**
     * How many whole pixels a module of a QR code takes on a square {@code side} pixels wide, four light modules around
     * the code included: whole, so every module is the same size on a screen where a pixel is an eighth of one.
     */
    static int modulePixels(float side, int size) { return Math.max(1, (int) (side / (size + 8))); }

    /** Whether {@code text} (what a QR code holds) is a recipe link at all, readable or not. */
    public static boolean isLink(String text) {
        return text != null && (text.startsWith(PREFIX) || text.startsWith(WWW_PREFIX));
    }

    /** The custom recipe a link carries; null when it is not a recipe link or its code cannot be read. */
    public static Recipes.Recipe decode(String link) {
        if (link == null) return null;
        if (link.startsWith(PREFIX)) return decodeCode(link.substring(PREFIX.length()));
        if (link.startsWith(WWW_PREFIX)) return decodeCode(link.substring(WWW_PREFIX.length()));
        return null;
    }

    /**
     * Whether {@code link} is a recipe link this build cannot read because it was written by a newer app: a version this
     * build does not know, or a camera family it does not. False for a link it reads and for one that is merely damaged.
     */
    public static boolean needsNewerApp(String link) {
        if (link == null) return false;
        if (link.startsWith(PREFIX)) return codeNeedsNewerApp(link.substring(PREFIX.length()));
        if (link.startsWith(WWW_PREFIX)) return codeNeedsNewerApp(link.substring(WWW_PREFIX.length()));
        return false;
    }

    /** {@link #needsNewerApp} for a bare code (after the #) */
    static boolean codeNeedsNewerApp(String code) {
        int[] b = unBase64Url(code);
        if (b == null || b.length < 2) return false;
        if (b[0] >= VERSION && b[0] <= VERSION_LUT) return b[1] != FAMILY_CODE;
        return b[0] > VERSION_LUT;
    }

    /** The bytes of a code read one after the other; one past the end, or out of its range, is {@link Bad}. */
    private static final class Reader {
        private final int[] b;
        private int at;
        Reader(int[] b, int at) { this.b = b; this.at = at; }
        /** a byte of 0..{@code max} */
        int next(int max) throws Bad {
            if (at >= b.length || b[at] > max) throw new Bad();
            return b[at++];
        }
        /** the {@code n} characters that follow, a name */
        String name(int n) throws Bad {
            StringBuilder s = new StringBuilder();
            for (int i = 0; i < n; i++) s.append((char) next(0x7f));
            if (!nameOk(s.toString())) throw new Bad();
            return s.toString();
        }
        int left() { return b.length - at; }
    }

    /** a code that cannot be read */
    private static final class Bad extends Exception {}

    /** The recipe a bare code carries (after the #), of any version; null when it cannot be read. */
    static Recipes.Recipe decodeCode(String code) {
        int[] b = unBase64Url(code);
        if (b == null || b.length <= HEAD || b[0] < VERSION || b[0] > VERSION_LUT) return null;
        if (b[1] != FAMILY_CODE) return null;                    // made for other cameras
        if (b[2] >= STYLES.length || b[11] >= Recipes.PE_KEYS.length) return null;
        int pe = b[11];
        String[] sv = Recipes.subValues(pe);
        if (sv == null ? b[12] != 0 : b[12] >= sv.length) return null;
        IspProfiles.Look look;
        LutLook lut = null;
        String n;
        try {
            Reader in = new Reader(b, HEAD);
            int parts = b[0] == VERSION ? 0 : b[0] == VERSION_PROFILE ? PART_PROFILE : in.next(PART_PROFILE | PART_MIX | PART_GRADE | PART_CUBE);
            look = (parts & PART_PROFILE) == 0 ? null : profile(in);
            if (b[0] == VERSION_LUT) {
                lut = new LutLook((parts & PART_MIX) == 0 ? null : mix(in), (parts & PART_GRADE) == 0 ? null : grade(in), null, LutLook.STRENGTH_MAX);
                if ((parts & PART_CUBE) != 0) {
                    int strength = in.next(LutLook.STRENGTH_MAX);
                    lut = new LutLook(lut.mix(), lut.grade(), cube(in), strength);
                }
                if (lut.neutral()) return null;                  // nothing a version 1 or 2 link does not hold
            }
            n = in.name(in.left());
        } catch (Bad e) { return null; }
        int wbMode, kelvin = 0;
        if (b[6] == 0) wbMode = Params.WB_AUTO;
        else if (b[6] == 1) wbMode = 0;
        else { wbMode = Params.WB_KELVIN; kelvin = b[6] * 100; }
        Recipes.Recipe r = new Recipes.Recipe(Recipes.CUSTOM, n, styleEnum(STYLES[b[2]]), b[3] - 3, b[4] - 3, b[5] - 3,
                wbMode, kelvin, b[7] - 7, b[8] - 7, pe, b[9] - 15, b[10], b[12], look, lut);
        return CustomRecipes.problem(r) == null ? r : null;
    }

    /** the picture profile's ten bytes, version 2's 13..22 */
    private static IspProfiles.Look profile(Reader in) throws Bad {
        int curve = in.next(IspProfiles.CURVES - 1), gamut = in.next(IspProfiles.GAMUTS - 1);
        int black = in.next(2 * IspProfiles.BLACK_MAX), blackGamma = in.next(2 * IspProfiles.BGAMMA_MAX);
        int range = in.next(IspProfiles.RANGE_CODES.length - 1), knee = in.next(IspProfiles.KNEE_MAX);
        int slope = in.next(2 * IspProfiles.SLOPE_MAX), sat = in.next(2 * IspProfiles.SAT_MAX);
        int phase = in.next(2 * IspProfiles.PHASE_MAX), contrast = in.next(2 * IspProfiles.CONTRAST_MAX);
        if (curve == IspProfiles.OFF || (knee != 0 && knee < IspProfiles.KNEE_MIN)) throw new Bad();
        return new IspProfiles.Look(curve, gamut, black - IspProfiles.BLACK_MAX, blackGamma - IspProfiles.BGAMMA_MAX, range,
                knee == 0 ? IspProfiles.KNEE_OFF : knee, slope - IspProfiles.SLOPE_MAX, sat - IspProfiles.SAT_MAX,
                phase - IspProfiles.PHASE_MAX, contrast - IspProfiles.CONTRAST_MAX).normal();
    }

    private static int[] mix(Reader in) throws Bad {
        int[] m = new int[LutMix.COUNT];
        for (int i = 0; i < m.length; i++) m[i] = in.next(2 * LutMix.max(i)) - LutMix.max(i);
        return m;
    }

    private static int[] grade(Reader in) throws Bad {
        int[] g = new int[LutGrade.COUNT];
        for (int i = 0; i < g.length; i++) {
            int v = LutGrade.isHue(i) ? in.next(0xff) << 8 | in.next(0xff) : in.next(0xff);
            g[i] = v + LutGrade.min(i);
            if (g[i] > LutGrade.max(i)) throw new Bad();
        }
        return g;
    }

    private static LutLook.Cube cube(Reader in) throws Bad {
        String name = in.name(in.next(CustomRecipes.NAME_MAX));
        byte[] t = new byte[LutModel.BYTES];
        for (int i = 0; i < t.length; i++) t[i] = (byte) (in.next(LutModel.HI - LutModel.LO) + LutModel.LO);
        return new LutLook.Cube(t, name);
    }

    /** A name the link can carry: trimmed, 1..24 characters a name may hold. */
    private static boolean nameOk(String n) {
        if (n.isEmpty() || n.length() > CustomRecipes.NAME_MAX || !n.equals(n.trim())) return false;
        for (int i = 0; i < n.length(); i++) if (!CustomRecipes.nameChar(n.charAt(i))) return false;
        return true;
    }

    private static int styleCode(int styleEnum) {
        if (!Recipes.styleKnown(styleEnum)) return -1;
        String runtime = Recipes.STYLE_NAMES[styleEnum];
        for (int i = 0; i < STYLES.length; i++) if (STYLES[i].equals(runtime)) return i;
        return -1;
    }

    private static int styleEnum(String runtime) {
        for (int i = 0; i < Recipes.STYLE_NAMES.length; i++) if (runtime.equals(Recipes.STYLE_NAMES[i])) return i;
        return -1;
    }

    static String base64Url(byte[] b) {
        StringBuilder s = new StringBuilder((b.length * 4 + 2) / 3);
        for (int i = 0; i < b.length; i += 3) {
            int n = (b[i] & 0xff) << 16 | (i + 1 < b.length ? (b[i + 1] & 0xff) << 8 : 0) | (i + 2 < b.length ? b[i + 2] & 0xff : 0);
            s.append(B64.charAt(n >> 18 & 63)).append(B64.charAt(n >> 12 & 63));
            if (i + 1 < b.length) s.append(B64.charAt(n >> 6 & 63));
            if (i + 2 < b.length) s.append(B64.charAt(n & 63));
        }
        return s.toString();
    }

    /** Bytes (0..255) of an unpadded base64url string; null for any other character or a length no encoding has. */
    static int[] unBase64Url(String s) {
        if (s == null || s.isEmpty() || s.length() % 4 == 1) return null;
        int[] out = new int[s.length() * 3 / 4];
        int bits = 0, have = 0, o = 0;
        for (int i = 0; i < s.length(); i++) {
            int v = B64.indexOf(s.charAt(i));
            if (v < 0) return null;
            bits = bits << 6 | v;
            have += 6;
            if (have >= 8) { have -= 8; out[o++] = bits >> have & 0xff; }
        }
        // The bits left over must be zero, or another string would encode the same bytes.
        if ((bits & ((1 << have) - 1)) != 0) return null;
        return out;
    }
}
