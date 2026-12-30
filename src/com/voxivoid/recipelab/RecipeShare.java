package com.voxivoid.recipelab;

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.util.Arrays;

import io.nayuki.qrcodegen.QrCode;
import io.nayuki.qrcodegen.QrSegment;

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
 * Version 3 carries what goes into the camera's 3D LUT ({@link LutLook}), with or without a picture profile. After byte 0 it
 * is one whole number, high byte first, that {@link RecipeShareV3} folds these values into, so that a recipe with a LUT is
 * small enough for a QR code. A value written "usually u" is a bit when it is u.
 *
 * <pre>
 *  name                its length less 1, of 24, then each character by how likely it is
 *  style               of 13, usually 0; then the values of bytes 3..12 in that order, counted as there: of 7, usually 3
 *                      (three times); white balance of 77 (0 auto, 1 keep, 2..76 the kelvin / 100 less 23), usually 0; of
 *                      15, usually 7 (twice); of 31, usually 15; of 7, usually 6; the effect of 14, usually 0, and, only for
 *                      an effect with options, which, usually 0
 *  parts               a bit each: picture profile, mixer and tone, grading, LUT; one of the last three at least
 *  picture profile     gamma less 1, of 11; colour mode of 4, usually 0; black level of 31, usually 15; black gamma of 15,
 *                      usually 7, and, only when it is not, its range of 3, usually 1; knee of 32 (0 off, else the point less
 *                      74), usually 0, and, only when it is not, its slope of 11, usually 5; saturation of 65, usually 32;
 *                      phase of 15, usually 7; s-curve of 15, usually 7
 *  mixer and tone      {@link LutMix#COUNT} values plus their maximum, usually that
 *  grading             {@link LutGrade#COUNT} values less their minimum, usually their default
 *  LUT                 strength of 101, usually 100; its name: 0 {@link LutLook#CUBE_NAME}, 1 the recipe's, 2 another, which
 *                      follows; its table, rounded ({@link RecipeShareV3#rounded})
 * </pre>
 *
 * In a QR code the code is digits instead ({@link #qr}): "3", up to three zeros so that its length is a multiple of four
 * (apps that predate it read it as base64url, and then say to update), and the number in decimal. A QR code packs digits
 * tighter than letters. Both forms are the same link, and both are read anywhere. A code that begins with a digit is
 * always this form, its first digit the version; base64url ones begin with "A".
 *
 * Whatever a recipe holds, a version 3 link is at most {@link #LONGEST} characters and its QR code {@link #LARGEST} modules
 * wide; with a film look's LUT about 450 and 73.
 *
 * A recipe is written in the oldest version that can hold it: without a profile, version 1, so apps that predate version
 * 2 read it; they refuse a version 2 link rather than read it without its profile, and a version 3 one likewise. Bytes
 * 2..12 are this family's; a later family has its own after byte 1. Version 3 has no family byte: another family, another version.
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
    /** the longest link and the largest QR code a recipe can have, whatever it holds */
    static final int LONGEST = 766, LARGEST = 93;
    /** a longer code is no recipe's: it is not even tried */
    private static final int CODE_MAX = 2000;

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
        if (r.hasLut()) return PREFIX + letters(numberOf(r, name, style, l));
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        b.write(l != null ? VERSION_PROFILE : VERSION);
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
        if (l != null) writeProfile(b, l);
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

    /** the recipe as version 3's number: the values in the order the class comment gives */
    private static BigInteger numberOf(Recipes.Recipe r, String name, int style, IspProfiles.Look l) {
        RecipeShareV3.Writer out = new RecipeShareV3.Writer();
        out.name(name);
        out.put(STYLES.length, 0, style);
        out.put(7, 3, r.sat + 3);
        out.put(7, 3, r.con + 3);
        out.put(7, 3, r.sharp + 3);
        out.put(77, 0, r.wbMode == Params.WB_AUTO ? 0 : r.wbMode == Params.WB_KELVIN ? r.kelvin / 100 - 23 : 1);
        out.put(15, 7, r.ab + 7);
        out.put(15, 7, r.gm + 7);
        out.put(31, 15, r.ev + 15);
        out.put(7, Recipes.DRO_AUTO, r.dro);
        out.put(Recipes.PE_KEYS.length, 0, r.pe);
        String[] sv = Recipes.subValues(r.pe);
        if (sv != null) out.put(sv.length, 0, r.sub);
        int[] mix = r.lut.mix(), grade = r.lut.grade();
        LutLook.Cube cube = r.lut.cube;
        boolean hasMix = !LutMix.neutral(mix), hasGrade = !LutGrade.neutral(grade);
        for (boolean part : new boolean[] { l != null, hasMix, hasGrade, cube != null }) out.put(2, part ? 1 : 0);
        if (l != null) {
            out.put(IspProfiles.CURVES - 1, l.curve - 1);
            out.put(IspProfiles.GAMUTS, 0, l.gamut);
            out.put(2 * IspProfiles.BLACK_MAX + 1, IspProfiles.BLACK_MAX, l.black + IspProfiles.BLACK_MAX);
            out.put(2 * IspProfiles.BGAMMA_MAX + 1, IspProfiles.BGAMMA_MAX, l.blackGamma + IspProfiles.BGAMMA_MAX);
            if (l.blackGamma != 0) out.put(IspProfiles.RANGE_CODES.length, IspProfiles.MIDDLE, l.range);
            out.put(KNEES, 0, l.knee == IspProfiles.KNEE_OFF ? 0 : l.knee - IspProfiles.KNEE_MIN + 1);
            if (l.knee != IspProfiles.KNEE_OFF) out.put(2 * IspProfiles.SLOPE_MAX + 1, IspProfiles.SLOPE_MAX, l.slope + IspProfiles.SLOPE_MAX);
            out.put(2 * IspProfiles.SAT_MAX + 1, IspProfiles.SAT_MAX, l.sat + IspProfiles.SAT_MAX);
            out.put(2 * IspProfiles.PHASE_MAX + 1, IspProfiles.PHASE_MAX, l.phase + IspProfiles.PHASE_MAX);
            out.put(2 * IspProfiles.CONTRAST_MAX + 1, IspProfiles.CONTRAST_MAX, l.contrast + IspProfiles.CONTRAST_MAX);
        }
        if (hasMix) for (int i = 0; i < LutMix.COUNT; i++) out.put(2 * LutMix.max(i) + 1, LutMix.max(i), mix[i] + LutMix.max(i));
        if (hasGrade) for (int i = 0; i < LutGrade.COUNT; i++)
            out.put(LutGrade.max(i) - LutGrade.min(i) + 1, LutGrade.def(i) - LutGrade.min(i), grade[i] - LutGrade.min(i));
        if (cube == null) return out.number();
        out.put(LutLook.STRENGTH_MAX + 1, LutLook.STRENGTH_MAX, r.lut.strength);
        int named = cube.name.equals(LutLook.CUBE_NAME) ? 0 : cube.name.equals(name) ? 1 : 2;
        out.put(3, named);
        if (named == 2) out.name(cube.name);
        byte[] table = cube.table();
        RecipeShareV3.Writer other = out.copy();                  // both ways, and the smaller is the link
        RecipeShareV3.put(out, table, false);
        RecipeShareV3.put(other, table, true);
        return out.number().min(other.number());
    }

    /** version 3's number as a link has it */
    private static String letters(BigInteger x) {
        byte[] b = x.toByteArray();                               // its first byte may be a 0 for the sign, where the version goes
        byte[] v = b[0] == 0 ? b : new byte[b.length + 1];
        if (v != b) System.arraycopy(b, 0, v, 1, b.length);
        v[0] = VERSION_LUT;
        return base64Url(v);
    }

    /** version 3's number as a QR code has it */
    private static String digits(BigInteger x) {
        String n = x.toString();
        return VERSION_LUT + "000".substring(0, 3 - n.length() % 4) + n;
    }

    /** version 3's number out of either form; null when it is neither */
    private static BigInteger number(String code) {
        if (code.length() > CODE_MAX) return null;
        if (isDigits(code)) {
            if (code.charAt(0) != '0' + VERSION_LUT || code.length() < 2) return null;
            for (int i = 0; i < code.length(); i++) if (code.charAt(i) < '0' || code.charAt(i) > '9') return null;
            BigInteger x = new BigInteger(code.substring(1));
            return digits(x).equals(code) ? x : null;
        }
        int[] b = unBase64Url(code);
        if (b == null || b.length < 2 || b[0] != VERSION_LUT || b[1] == 0) return null;
        byte[] n = new byte[b.length - 1];
        for (int i = 0; i < n.length; i++) n[i] = (byte) b[i + 1];
        return new BigInteger(1, n);
    }

    /** whether a code is the form a QR code has, whose first digit is its version */
    private static boolean isDigits(String code) { return !code.isEmpty() && code.charAt(0) >= '0' && code.charAt(0) <= '9'; }

    /** The link as its QR code holds it: a version 3 one in digits, any other as it is. */
    static String qrText(String link) {
        BigInteger x = number(link.substring(PREFIX.length()));
        return x == null ? link : PREFIX + digits(x);
    }

    /** The QR code of a link {@link #encode} wrote. */
    static QrCode qr(String link) {
        String text = qrText(link), code = text.substring(PREFIX.length());
        if (!isDigits(code)) return QrCode.encodeText(text, QrCode.Ecc.MEDIUM);
        return QrCode.encodeSegments(Arrays.asList(QrSegment.makeBytes(ascii(PREFIX)), QrSegment.makeNumeric(code)), QrCode.Ecc.MEDIUM);
    }

    private static byte[] ascii(String s) {
        byte[] b = new byte[s.length()];
        for (int i = 0; i < b.length; i++) b[i] = (byte) s.charAt(i);
        return b;
    }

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
        if (isDigits(code)) return code.length() > 1 && code.charAt(0) > '0' + VERSION_LUT;
        int[] b = unBase64Url(code);
        if (b == null || b.length < 2) return false;
        if (b[0] == VERSION || b[0] == VERSION_PROFILE) return b[1] != FAMILY_CODE;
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
        BigInteger x = number(code);
        if (x != null) {
            try { return recipe(new RecipeShareV3.Reader(x)); } catch (RecipeShareV3.Bad e) { return null; }
        }
        if (isDigits(code)) return null;
        int[] b = unBase64Url(code);
        if (b == null || b.length <= HEAD || (b[0] != VERSION && b[0] != VERSION_PROFILE)) return null;
        if (b[1] != FAMILY_CODE) return null;                    // made for other cameras
        if (b[2] >= STYLES.length || b[11] >= Recipes.PE_KEYS.length) return null;
        int pe = b[11];
        String[] sv = Recipes.subValues(pe);
        if (sv == null ? b[12] != 0 : b[12] >= sv.length) return null;
        IspProfiles.Look look;
        String n;
        try {
            Reader in = new Reader(b, HEAD);
            look = b[0] == VERSION ? null : profile(in);
            n = in.name(in.left());
        } catch (Bad e) { return null; }
        int wbMode, kelvin = 0;
        if (b[6] == 0) wbMode = Params.WB_AUTO;
        else if (b[6] == 1) wbMode = 0;
        else { wbMode = Params.WB_KELVIN; kelvin = b[6] * 100; }
        Recipes.Recipe r = new Recipes.Recipe(Recipes.CUSTOM, n, styleEnum(STYLES[b[2]]), b[3] - 3, b[4] - 3, b[5] - 3,
                wbMode, kelvin, b[7] - 7, b[8] - 7, pe, b[9] - 15, b[10], b[12], look);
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

    /** the recipe of version 3's number: what {@link #numberOf} put, in the same order */
    private static Recipes.Recipe recipe(RecipeShareV3.Reader in) throws RecipeShareV3.Bad {
        String name = in.name();
        int style = in.next(STYLES.length, 0), sat = in.next(7, 3) - 3, con = in.next(7, 3) - 3, sharp = in.next(7, 3) - 3;
        int wb = in.next(77, 0), ab = in.next(15, 7) - 7, gm = in.next(15, 7) - 7, ev = in.next(31, 15) - 15;
        int dro = in.next(7, Recipes.DRO_AUTO), pe = in.next(Recipes.PE_KEYS.length, 0);
        String[] sv = Recipes.subValues(pe);
        int sub = sv == null ? 0 : in.next(sv.length, 0);
        boolean hasLook = in.next(2) == 1, hasMix = in.next(2) == 1, hasGrade = in.next(2) == 1, hasCube = in.next(2) == 1;
        IspProfiles.Look look = null;
        if (hasLook) {
            int curve = in.next(IspProfiles.CURVES - 1) + 1, gamut = in.next(IspProfiles.GAMUTS, 0);
            int black = signed(in, IspProfiles.BLACK_MAX), blackGamma = signed(in, IspProfiles.BGAMMA_MAX);
            int range = blackGamma == 0 ? IspProfiles.MIDDLE : in.next(IspProfiles.RANGE_CODES.length, IspProfiles.MIDDLE);
            int knee = in.next(KNEES, 0), slope = knee == 0 ? 0 : signed(in, IspProfiles.SLOPE_MAX);
            look = new IspProfiles.Look(curve, gamut, black, blackGamma, range, knee == 0 ? IspProfiles.KNEE_OFF : knee - 1 + IspProfiles.KNEE_MIN,
                    slope, signed(in, IspProfiles.SAT_MAX), signed(in, IspProfiles.PHASE_MAX), signed(in, IspProfiles.CONTRAST_MAX));
        }
        int[] mix = new int[LutMix.COUNT], grade = LutGrade.none();
        if (hasMix) for (int i = 0; i < mix.length; i++) mix[i] = signed(in, LutMix.max(i));
        if (hasGrade) for (int i = 0; i < grade.length; i++)
            grade[i] = in.next(LutGrade.max(i) - LutGrade.min(i) + 1, LutGrade.def(i) - LutGrade.min(i)) + LutGrade.min(i);
        LutLook.Cube cube = null;
        int strength = LutLook.STRENGTH_MAX;
        if (hasCube) {
            strength = in.next(LutLook.STRENGTH_MAX + 1, LutLook.STRENGTH_MAX);
            int named = in.next(3);
            String own = named == 0 ? LutLook.CUBE_NAME : named == 1 ? name : in.name();
            cube = new LutLook.Cube(RecipeShareV3.table(in), own);
        }
        in.end();
        // a part that is there and changes nothing, or none of the last three: nobody writes that
        if (hasMix == LutMix.neutral(mix) || hasGrade == LutGrade.neutral(grade) || !(hasMix || hasGrade || hasCube)) throw new RecipeShareV3.Bad();
        if (!nameOk(name) || (cube != null && !nameOk(cube.name))) throw new RecipeShareV3.Bad();
        Recipes.Recipe r = new Recipes.Recipe(Recipes.CUSTOM, name, styleEnum(STYLES[style]), sat, con, sharp,
                wb == 0 ? Params.WB_AUTO : wb == 1 ? 0 : Params.WB_KELVIN, wb < 2 ? 0 : (wb + 23) * 100, ab, gm, pe, ev, dro, sub,
                look, new LutLook(mix, grade, cube, strength));
        return CustomRecipes.problem(r) == null ? r : null;
    }

    /** one of -{@code max}..{@code max}, usually 0 */
    private static int signed(RecipeShareV3.Reader in, int max) { return in.next(2 * max + 1, max) - max; }

    /** a knee's choices in version 3: off, or its point */
    private static final int KNEES = IspProfiles.KNEE_MAX - IspProfiles.KNEE_MIN + 2;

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
