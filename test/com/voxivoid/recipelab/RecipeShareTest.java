package com.voxivoid.recipelab;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import io.nayuki.qrcodegen.QrCode;
import org.junit.jupiter.api.Test;

/**
 * Recipe share links. The vectors file is the same in Recipe Lab Studio, which runs it too: both apps must write the
 * same code for a recipe and refuse the same broken ones.
 */
class RecipeShareTest {
    private static List<String[]> vectors(String kind) throws IOException {
        List<String[]> out = new ArrayList<>();
        for (String l : Files.readAllLines(Paths.get("test/fixtures/recipe-share-vectors.tsv"), StandardCharsets.UTF_8)) {
            if (l.isEmpty() || l.startsWith("#")) continue;
            String[] v = l.split("\t", -1);
            if (v[0].equals(kind)) out.add(v);
        }
        return out;
    }

    private static int indexOf(String[] a, String s) {
        for (int i = 0; i < a.length; i++) if (s.equals(a[i])) return i;
        throw new AssertionError("not in table: " + s);
    }

    /** a vector's recipe, built from its file spellings through the camera's own tables */
    private static Recipes.Recipe recipe(String[] v) {
        int style = indexOf(Recipes.STYLE_NAMES, v[3]);
        int wb, kelvin = 0;
        if (v[7].equals("auto")) wb = Params.WB_AUTO;
        else if (v[7].equals("keep")) wb = 0;
        else { wb = Params.WB_KELVIN; kelvin = Integer.parseInt(v[7].replace("K", "")); }
        int dro = v[11].equals("auto") ? Recipes.DRO_AUTO : v[11].equals("off") ? Recipes.DRO_OFF : Integer.parseInt(v[11]);
        int pe = indexOf(Recipes.PE_KEYS, v[12]);
        int sub = v[13].equals("-") ? 0 : indexOf(Recipes.subValues(pe), v[13]);
        return new Recipes.Recipe(Recipes.CUSTOM, v[2], style, Integer.parseInt(v[4]), Integer.parseInt(v[5]),
                Integer.parseInt(v[6]), wb, kelvin, Integer.parseInt(v[8]), Integer.parseInt(v[9]), pe,
                Integer.parseInt(v[10]), dro, sub);
    }

    /** a version 2 vector's recipe: the version 1 columns, then the picture profile in its file spellings */
    private static Recipes.Recipe profiled(String[] v) {
        Recipes.Recipe r = recipe(v);
        int knee = v[19].equals("off") ? IspProfiles.KNEE_OFF : Integer.parseInt(v[19]);
        IspProfiles.Look l = new IspProfiles.Look(indexOf(IspProfiles.CURVE_CODES, v[14]), indexOf(IspProfiles.GAMUT_CODES, v[15]),
                Integer.parseInt(v[16]), Integer.parseInt(v[17]), indexOf(IspProfiles.RANGE_CODES, v[18]), knee,
                Integer.parseInt(v[20]), Integer.parseInt(v[21]), Integer.parseInt(v[22]), Integer.parseInt(v[23]));
        return new Recipes.Recipe(r.group, r.name, r.style, r.sat, r.con, r.sharp, r.wbMode, r.kelvin, r.ab, r.gm, r.pe, r.ev, r.dro, r.sub, l);
    }

    /** a version 3 vector's recipe: the version 1 columns, a profile or -, then the mixer, the grade and the LUT, each or - */
    private static Recipes.Recipe looked(String[] v) {
        Recipes.Recipe r = v[14].equals("-") ? recipe(v) : profiled(v);
        LutLook.Cube cube = v[28].equals("-") ? null : new LutLook.Cube(java.util.Base64.getDecoder().decode(v[28]), v[27]);
        LutLook lut = new LutLook(v[24].equals("-") ? null : ints(v[24]), v[25].equals("-") ? null : ints(v[25]), cube, cube == null ? 100 : Integer.parseInt(v[26]));
        return withLut(r, lut);
    }

    private static int[] ints(String s) {
        String[] p = s.split(",");
        int[] n = new int[p.length];
        for (int i = 0; i < n.length; i++) n[i] = Integer.parseInt(p[i]);
        return n;
    }

    private static Recipes.Recipe withLut(Recipes.Recipe r, LutLook lut) {
        return new Recipes.Recipe(r.group, r.name, r.style, r.sat, r.con, r.sharp, r.wbMode, r.kelvin, r.ab, r.gm, r.pe, r.ev, r.dro, r.sub, r.look, lut);
    }

    private static final String PLAIN = RecipeShare.PREFIX + "AQAAAwMDAAcHDwYAAEE";

    /** a link's code from its bytes */
    private static String link(int[] b) {
        byte[] x = new byte[b.length];
        for (int i = 0; i < b.length; i++) x[i] = (byte) b[i];
        return RecipeShare.PREFIX + RecipeShare.base64Url(x);
    }

    private static int[] bytes(Recipes.Recipe r) { return RecipeShare.unBase64Url(RecipeShare.encode(r).substring(RecipeShare.PREFIX.length())); }

    private static void assertSameRecipe(Recipes.Recipe want, Recipes.Recipe got, String why) {
        assertNotNull(got, why);
        assertEquals(want.name, got.name, why);
        assertEquals(want.look, got.look, why);
        assertEquals(want.lut, got.lut, why);
        assertEquals(Recipes.CUSTOM, got.group, why);
        int[] w = { want.style, want.sat, want.con, want.sharp, want.wbMode, want.kelvin, want.ab, want.gm, want.pe, want.ev, want.dro, want.sub };
        int[] g = { got.style, got.sat, got.con, got.sharp, got.wbMode, got.kelvin, got.ab, got.gm, got.pe, got.ev, got.dro, got.sub };
        assertArrayEquals(w, g, why);
    }

    @Test void theVectorsFileHasBothKinds() throws IOException {
        assertTrue(vectors("valid").size() >= 9);
        assertTrue(vectors("invalid").size() >= 25);
        assertTrue(vectors("profile").size() >= 4);
        assertEquals(19, vectors("lut").size());
    }

    @Test void everyLutVectorDecodesToItsRecipeAndBackToItsCode() throws IOException {
        for (String[] v : vectors("lut")) {
            Recipes.Recipe r = looked(v);
            assertTrue(r.hasLut(), v[2]);
            assertSameRecipe(r, RecipeShare.decode(RecipeShare.PREFIX + v[1]), v[2]);
            assertSameRecipe(r, RecipeShare.decode("https://www.recipelab.io/r#" + v[1]), "www " + v[2]);
            assertEquals(RecipeShare.PREFIX + v[1], RecipeShare.encode(r), v[2]);
            assertFalse(RecipeShare.needsNewerApp(RecipeShare.PREFIX + v[1]), v[2]);
            assertEquals(QrScan.RECIPE, QrScan.kind(RecipeShare.PREFIX + v[1]), v[2]);
            assertEquals(v[28].equals("-"), RecipeShare.fitsQr(r), "a QR code, unless it has a LUT: " + v[2]);
        }
    }

    @Test void onlyAMixerAGradeOrALutMakesAVersionThreeLink() throws IOException {
        for (String[] v : vectors("lut")) assertTrue(v[1].startsWith("Aw"), v[2]);
        for (String kind : new String[] { "valid", "profile" })
            for (String[] v : vectors(kind)) {
                assertFalse(v[1].startsWith("Aw"), v[2]);
                Recipes.Recipe r = kind.equals("valid") ? recipe(v) : profiled(v);
                int[] hue = LutGrade.none(); hue[0] = 200;
                assertEquals(RecipeShare.PREFIX + v[1], RecipeShare.encode(withLut(r, new LutLook(null, hue, null, 100))), "a grade that changes nothing: " + v[2]);
                assertTrue(RecipeShare.fitsQr(r));
            }
    }

    @Test void everyValueOfTheLookHasItsOwnByte() {
        Recipes.Recipe plain = RecipeShare.decode(PLAIN);
        for (int i = 0; i < LutMix.COUNT; i++)
            for (int n : new int[] { -LutMix.max(i), -1, 1, LutMix.max(i) }) {
                int[] m = new int[LutMix.COUNT]; m[i] = n;
                int[] b = bytes(withLut(plain, LutLook.ofMix(m)));
                assertEquals(2, b[13]);
                assertEquals(n + LutMix.max(i), b[14 + i], LutMix.key(i));
                assertEquals(14 + 29 + 1, b.length);
                assertArrayEquals(m, RecipeShare.decode(link(b)).lut.mix(), LutMix.key(i));
            }
        for (int i = 0; i < LutGrade.COUNT; i++)
            for (int n : new int[] { LutGrade.min(i), LutGrade.max(i), LutGrade.isHue(i) ? 256 : 7 }) {
                int[] g = LutGrade.none(); g[1] = 1; g[i] = n;
                if (LutGrade.neutral(g)) g[2] = 1;
                int[] b = bytes(withLut(plain, new LutLook(null, g, null, 100)));
                assertEquals(4, b[13]);
                assertEquals(14 + 18 + 1, b.length);
                assertArrayEquals(g, RecipeShare.decode(link(b)).lut.grade(), LutGrade.key(i));
            }
    }

    @Test void anyVersionThreeLinkCutShortIsInvalid() throws IOException {
        for (String[] v : vectors("lut")) {
            int[] b = RecipeShare.unBase64Url(v[1]);
            int name = v[2].length();
            for (int n = 2; n <= b.length - name; n++) {             // down to the name's first character
                String cut = link(java.util.Arrays.copyOf(b, n));
                Recipes.Recipe r = RecipeShare.decode(cut);
                assertNull(r, v[2] + " cut to " + n);
                assertFalse(RecipeShare.needsNewerApp(cut), v[2] + " cut to " + n);
            }
        }
    }

    @Test void aPartThatChangesNothingIsDroppedBesideOneThatDoes() {
        Recipes.Recipe plain = RecipeShare.decode(PLAIN);
        int[] m = new int[LutMix.COUNT]; m[3] = 4;
        int[] b = bytes(withLut(plain, LutLook.ofMix(m)));
        int[] two = new int[b.length + 18];                          // the same, with a grade of nothing but a hue after the mixer
        System.arraycopy(b, 0, two, 0, 43); System.arraycopy(b, 43, two, 43 + 18, b.length - 43);
        two[13] = 2 | 4;
        int[] grade = { 0, 200, 0, 100, 0, 0, 0, 100, 0, 0, 0, 100, 0, 0, 0, 100, 30, 100 };
        System.arraycopy(grade, 0, two, 43, 18);
        Recipes.Recipe r = RecipeShare.decode(link(two));
        assertSameRecipe(withLut(plain, LutLook.ofMix(m)), r, "the mixer alone");
        assertEquals(link(b), RecipeShare.encode(r), "and written without it");
    }

    @Test void aLutWhoseTableOrStrengthDoesNothingIsStillALut() {
        Recipes.Recipe r = withLut(RecipeShare.decode(PLAIN), new LutLook(null, null, new LutLook.Cube(new byte[LutModel.BYTES], "LUT"), 0));
        assertSameRecipe(r, RecipeShare.decode(RecipeShare.encode(r)), "it can be raised again");
    }

    @Test void everyProfileVectorEncodesToItsCodeAndBack() throws IOException {
        for (String[] v : vectors("profile")) {
            Recipes.Recipe r = profiled(v);
            assertEquals(RecipeShare.PREFIX + v[1], RecipeShare.encode(r), v[2]);
            assertSameRecipe(r, RecipeShare.decode(RecipeShare.PREFIX + v[1]), v[2]);
            assertSameRecipe(r, RecipeShare.decode("https://www.recipelab.io/r#" + v[1]), "www " + v[2]);
        }
    }

    @Test void onlyARecipeWithAProfileIsWrittenAsVersionTwo() throws IOException {
        for (String[] v : vectors("valid")) assertEquals('A', v[1].charAt(0), "version 1: " + v[2]);    // byte 0 = 1
        for (String[] v : vectors("profile")) assertTrue(v[1].startsWith("Ag"), "version 2: " + v[2]);
        Recipes.Recipe plain = RecipeShare.decode(RecipeShare.PREFIX + "AQAAAwMDAAcHDwYAAEE");
        assertNull(plain.look);
        assertTrue(RecipeShare.encode(plain).startsWith(RecipeShare.PREFIX + "AQ"));
    }

    @Test void aVersionTwoLinkReadsAProfileValueThatDoesNothingAsItsDefault() {
        // S-Log3 Cine with black gamma range wide (no black gamma) and knee slope +2 (no knee): the same look
        Recipes.Recipe r = RecipeShare.decode(RecipeShare.PREFIX + "AgAAAwMDAAcHDwAAAAICDwcCAAcgBwdTLUxvZzMgQ2luZQ");
        assertNotNull(r);
        assertEquals(new IspProfiles.Look(IspProfiles.SLOG3, IspProfiles.SGAMUT3_CINE), r.look);
        assertEquals(IspProfiles.MIDDLE, r.look.range);
        assertEquals(0, r.look.slope);
    }

    @Test void everyValidVectorEncodesToItsCode() throws IOException {
        for (String[] v : vectors("valid")) assertEquals(RecipeShare.PREFIX + v[1], RecipeShare.encode(recipe(v)), v[2]);
    }

    @Test void everyValidVectorDecodesToItsRecipe() throws IOException {
        for (String[] v : vectors("valid")) {
            assertSameRecipe(recipe(v), RecipeShare.decode(RecipeShare.PREFIX + v[1]), v[2]);
            assertSameRecipe(recipe(v), RecipeShare.decode("https://www.recipelab.io/r#" + v[1]), "www " + v[2]);
            assertTrue(RecipeShare.isLink(RecipeShare.PREFIX + v[1]));
        }
    }

    @Test void everyInvalidVectorIsRefused() throws IOException {
        for (String[] v : vectors("invalid")) {
            assertNull(RecipeShare.decode(RecipeShare.PREFIX + v[1]), v[2]);
            assertTrue(RecipeShare.isLink(RecipeShare.PREFIX + v[1]), "still a recipe link: " + v[2]);
            assertFalse(RecipeShare.needsNewerApp(RecipeShare.PREFIX + v[1]), "damaged is not newer: " + v[2]);
        }
    }

    @Test void aLinkFromANewerAppIsRefusedAsNewerNotInvalid() throws IOException {
        assertTrue(vectors("newer").size() >= 4);
        for (String[] v : vectors("newer")) {
            for (String prefix : new String[] { RecipeShare.PREFIX, "https://www.recipelab.io/r#" }) {
                assertNull(RecipeShare.decode(prefix + v[1]), v[2]);
                assertTrue(RecipeShare.needsNewerApp(prefix + v[1]), "tell the person to update: " + v[2]);
                assertEquals(QrScan.NEWER, QrScan.kind(prefix + v[1]), v[2]);
            }
        }
        for (String kind : new String[] { "valid", "profile", "lut" })
            for (String[] v : vectors(kind)) assertFalse(RecipeShare.needsNewerApp(RecipeShare.PREFIX + v[1]), "a link read here is not newer: " + v[2]);
        assertFalse(RecipeShare.needsNewerApp("https://recipelab.io/studio"));
        assertFalse(RecipeShare.needsNewerApp(null));
    }

    /**
     * What link versions 1, 2 and 3 hold, pinned. A table that grows hands an app that already reads the version a value it
     * does not know: a recipe that uses the new value must be written in a NEW version (RecipeShare, "New versions"),
     * with the old versions' vocabulary left as it is. Update these numbers only with that.
     */
    @Test void eachLinkVersionHoldsTheVocabularyItWasReleasedWith() {
        assertEquals(13, RecipeShare.STYLES.length, "styles");
        assertEquals(14, Recipes.PE_KEYS.length, "effects");
        assertEquals(5, Recipes.subValues(1).length, "toy camera options");
        assertEquals(4, Recipes.subValues(6).length, "part colour options");
        assertEquals(3, Recipes.subValues(5).length, "soft high-key options");
        assertEquals(2, Recipes.subValues(3).length, "posterization options");
        assertEquals(12, IspProfiles.CURVES, "gammas, with 0 for none");
        assertEquals(4, IspProfiles.GAMUTS, "colour modes");
        assertEquals(3, IspProfiles.RANGE_CODES.length, "black gamma ranges");
        // version 3
        assertEquals(29, LutMix.COUNT, "mixer and tone values");
        StringBuilder keys = new StringBuilder();
        for (int i = 0; i < LutMix.COUNT; i++) {
            assertEquals(LutMix.key(i).endsWith("-hue") ? 30 : 20, LutMix.max(i), LutMix.key(i));
            keys.append(LutMix.key(i)).append(' ');
        }
        for (int i = 0; i < LutGrade.COUNT; i++) {
            boolean hue = LutGrade.key(i).endsWith("-hue"), signed = LutGrade.key(i).endsWith("-luminance") || LutGrade.key(i).equals("grade-balance");
            assertEquals(hue ? 359 : 100, LutGrade.max(i), LutGrade.key(i));
            assertEquals(signed ? -100 : 0, LutGrade.min(i), LutGrade.key(i));
            keys.append(LutGrade.key(i)).append(' ');
        }
        assertEquals("mixer-red-hue mixer-red-saturation mixer-red-luminance mixer-orange-hue mixer-orange-saturation mixer-orange-luminance "
                + "mixer-yellow-hue mixer-yellow-saturation mixer-yellow-luminance mixer-green-hue mixer-green-saturation mixer-green-luminance "
                + "mixer-aqua-hue mixer-aqua-saturation mixer-aqua-luminance mixer-blue-hue mixer-blue-saturation mixer-blue-luminance "
                + "mixer-purple-hue mixer-purple-saturation mixer-purple-luminance mixer-magenta-hue mixer-magenta-saturation mixer-magenta-luminance "
                + "tone-blacks tone-shadows tone-midtones tone-highlights tone-whites "
                + "grade-shadows-hue grade-shadows-saturation grade-shadows-luminance grade-midtones-hue grade-midtones-saturation grade-midtones-luminance "
                + "grade-highlights-hue grade-highlights-saturation grade-highlights-luminance grade-global-hue grade-global-saturation grade-global-luminance "
                + "grade-blending grade-balance ", keys.toString(), "the order of the bytes");
        assertEquals(100, LutLook.STRENGTH_MAX);
        assertEquals(1215, LutModel.BYTES);
        assertEquals(-64, LutModel.LO);
        assertEquals(63, LutModel.HI);
        assertEquals(24, CustomRecipes.NAME_MAX);
    }

    @Test void everyBuiltInRoundTripsUnderAUserName() {
        for (Recipes.Recipe b : Recipes.ALL) {
            String name = CustomRecipes.copyName(b.name, new ArrayList<String>());
            Recipes.Recipe r = CustomRecipes.renamed(b, name);
            if (CustomRecipes.problem(r) != null) continue;
            String link = RecipeShare.encode(r);
            assertNotNull(link, b.name);
            assertEquals(b.hasProfile() ? "Ag" : "AQ", link.substring(RecipeShare.PREFIX.length(), RecipeShare.PREFIX.length() + 2), b.name);
            assertSameRecipe(r, RecipeShare.decode(link), b.name);
        }
    }

    @Test void otherTextIsNotARecipe() {
        String code = "AQAAAwMDAAcHDwYAAEE";
        for (String s : new String[] { null, "", "hello", "http://recipelab.io/r#" + code, "https://recipelab.io/s#" + code,
                "https://evil.io/r#" + code, "https://recipelab.io/r/#" + code, "HTTPS://RECIPELAB.IO/R#" + code }) {
            assertNull(RecipeShare.decode(s), String.valueOf(s));
            assertFalse(RecipeShare.isLink(s), String.valueOf(s));
        }
        assertNull(RecipeShare.decode(RecipeShare.PREFIX));
    }

    @Test void encodeRefusesWhatARecipeCannotHold() {
        Recipes.Recipe ok = RecipeShare.decode(RecipeShare.PREFIX + "AQAAAwMDAAcHDwYAAEE");
        assertNotNull(RecipeShare.encode(ok));
        assertNull(RecipeShare.encode(CustomRecipes.renamed(ok, "a/b")));
        assertNull(RecipeShare.encode(CustomRecipes.renamed(ok, "")));
        assertNull(RecipeShare.encode(CustomRecipes.renamed(ok, "xxxxxxxxxxxxxxxxxxxxxxxxx")));
        assertNull(RecipeShare.encode(new Recipes.Recipe(Recipes.CUSTOM, "A", 13, 0, 0, 0, Params.WB_AUTO, 0, 0, 0, 0, 0, 6, 0)), "unknown style");
        assertNull(RecipeShare.encode(new Recipes.Recipe(Recipes.CUSTOM, "A", 1, 4, 0, 0, Params.WB_AUTO, 0, 0, 0, 0, 0, 6, 0)), "saturation 4");
        assertEquals(RecipeShare.PREFIX + "AQAAAwMDAAcHDwYAAEE", RecipeShare.encode(CustomRecipes.renamed(ok, " A ")), "trimmed");
    }

    @Test void base64UrlRoundTripsEveryLength() {
        for (int n = 1; n < 40; n++) {
            byte[] b = new byte[n];
            for (int i = 0; i < n; i++) b[i] = (byte) (i * 37 + n * 11);
            String s = RecipeShare.base64Url(b);
            assertFalse(s.contains("=") || s.contains("+") || s.contains("/"), s);
            int[] back = RecipeShare.unBase64Url(s);
            assertEquals(n, back.length);
            for (int i = 0; i < n; i++) assertEquals(b[i] & 0xff, back[i]);
        }
        assertEquals("_-8", RecipeShare.base64Url(new byte[] { (byte) 0xff, (byte) 0xef }));
        assertNull(RecipeShare.unBase64Url("A"));
        assertNull(RecipeShare.unBase64Url(""));
        assertNull(RecipeShare.unBase64Url("AA=="));
        assertNull(RecipeShare.unBase64Url("AB"));
    }

    @Test void theLongestLinkIsASmallQrCode() {
        Recipes.Recipe r = new Recipes.Recipe(Recipes.CUSTOM, "xxxxxxxxxxxxxxxxxxxxxxxx", 1, 0, 0, 0, Params.WB_KELVIN, 9900, 0, 0, 1, 0, 6, 4);
        assertTrue(QrCode.encodeText(RecipeShare.encode(r), QrCode.Ecc.MEDIUM).size <= 37, "version 1: a version 5 code");
        r = new Recipes.Recipe(Recipes.CUSTOM, "xxxxxxxxxxxxxxxxxxxxxxxx", 1, 0, 0, 0, Params.WB_KELVIN, 9900, 0, 0, 1, 0, 6, 4,
                new IspProfiles.Look(IspProfiles.HLG, IspProfiles.BT2020, 15, 7, IspProfiles.WIDE, 105, 5, 32, 7, 7));
        QrCode qr = QrCode.encodeText(RecipeShare.encode(r), QrCode.Ecc.MEDIUM);
        assertTrue(qr.size <= 41, "version 2: a version 6 code, modules " + qr.size);
        int[] m = new int[LutMix.COUNT], g = new int[LutGrade.COUNT];
        for (int i = 0; i < m.length; i++) m[i] = LutMix.max(i);
        for (int i = 0; i < g.length; i++) g[i] = LutGrade.max(i);
        String link = RecipeShare.encode(withLut(r, new LutLook(m, g, null, 100)));
        assertEquals(150, link.length());
        assertEquals(49, QrCode.encodeText(link, QrCode.Ecc.MEDIUM).size, "version 3 without a LUT: a version 8 code");
        // finder pattern in the top left corner
        for (int i = 0; i < 7; i++) { assertTrue(qr.getModule(i, 0)); assertTrue(qr.getModule(0, i)); }
        assertFalse(qr.getModule(1, 1));
        assertTrue(qr.getModule(3, 3));
    }

    @Test void aModuleIsAWholeNumberOfPixelsOnTheCamerasScreen() {
        // QrView.drawShare on the 640 x 480 screen, its key legend on one line or two
        for (int side : new int[] { 480 - 3 * 12 - 16, 480 - 3 * 12 - 34 }) {
            assertEquals(7, RecipeShare.modulePixels(side, 49), "the longest link's code on " + side);
            assertTrue(RecipeShare.modulePixels(side, 49) * (49 + 8) <= side, "with its quiet zone");
            assertTrue(RecipeShare.modulePixels(side, 41) >= 8);
        }
        assertEquals(1, RecipeShare.modulePixels(10, 49), "never none");
    }

    @Test void anotherFamilysLinkIsNewerInEveryVersion() throws IOException {
        for (String kind : new String[] { "valid", "profile", "lut" }) {
            int[] b = RecipeShare.unBase64Url(vectors(kind).get(0)[1]);
            b[1] = 1;
            assertNull(RecipeShare.decode(link(b)), kind);
            assertTrue(RecipeShare.needsNewerApp(link(b)), kind);
        }
    }

    @Test void theFamilyIsByteOneAndOnlyThisOneIsRead() {
        int[] b = RecipeShare.unBase64Url(RecipeShare.encode(RecipeShare.decode(RecipeShare.PREFIX + "AQAAAwMDAAcHDwYAAEE")).substring(RecipeShare.PREFIX.length()));
        assertEquals(1, b[0]);
        assertEquals(RecipeShare.FAMILY_CODE, b[1]);
        assertEquals(0, RecipeShare.FAMILY_CODE);
        assertNull(RecipeShare.decode(RecipeShare.PREFIX + "AQEAAwMDAAcHDwYAAEE"), "family 1");
        assertNull(RecipeShare.decode(RecipeShare.PREFIX + "AQA"), "a family and nothing after");
    }
}
