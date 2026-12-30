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
        assertEquals(21, vectors("lut").size());
        assertEquals(21, vectors("qr").size());
        assertTrue(vectors("rounded").size() >= 4);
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
        }
    }

    @Test void onlyAMixerAGradeOrALutMakesAVersionThreeLink() throws IOException {
        for (String[] v : vectors("lut")) assertEquals(3, RecipeShare.unBase64Url(v[1])[0], v[2]);
        for (String kind : new String[] { "valid", "profile" })
            for (String[] v : vectors(kind)) {
                assertTrue(RecipeShare.unBase64Url(v[1])[0] < 3, v[2]);
                Recipes.Recipe r = kind.equals("valid") ? recipe(v) : profiled(v);
                int[] hue = LutGrade.none(); hue[0] = 200;
                assertEquals(RecipeShare.PREFIX + v[1], RecipeShare.encode(withLut(r, new LutLook(null, hue, null, 100))), "a grade that changes nothing: " + v[2]);
            }
    }

    /** {@code r} comes back whole from its link and from its QR code */
    private static void assertGoesRound(Recipes.Recipe r, String why) {
        String link = RecipeShare.encode(r);
        assertSameRecipe(r, RecipeShare.decode(link), why);
        assertSameRecipe(r, RecipeShare.decode(RecipeShare.qrText(link)), "digits, " + why);
        assertEquals(link, RecipeShare.encode(RecipeShare.decode(link)), why);
    }

    @Test void everyValueOfTheLookComesBack() {
        Recipes.Recipe plain = RecipeShare.decode(PLAIN);
        for (int i = 0; i < LutMix.COUNT; i++)
            for (int n : new int[] { -LutMix.max(i), -1, 1, LutMix.max(i) }) {
                int[] m = new int[LutMix.COUNT]; m[i] = n;
                assertGoesRound(withLut(plain, LutLook.ofMix(m)), LutMix.key(i) + " " + n);
            }
        for (int i = 0; i < LutGrade.COUNT; i++)
            for (int n : new int[] { LutGrade.min(i), LutGrade.max(i), LutGrade.isHue(i) ? 256 : 7, LutGrade.def(i) }) {
                int[] g = LutGrade.none(); g[1] = 1; g[i] = n;
                if (LutGrade.neutral(g)) g[2] = 1;
                assertGoesRound(withLut(plain, new LutLook(null, g, null, 100)), LutGrade.key(i) + " " + n);
            }
        for (int strength : new int[] { 0, 1, 99, 100 })
            assertGoesRound(withLut(plain, new LutLook(null, null, new LutLook.Cube(new byte[LutModel.BYTES], "A look"), strength)), "strength " + strength);
    }

    /** every setting of version 1 and 2, now beside a mixer: each value there is, one at a time */
    @Test void everySettingComesBackBesideAMixer() {
        LutLook lut = LutLook.ofMix(new int[] { 5, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0 });
        List<int[]> all = new ArrayList<>();                          // style, sat, con, sharp, wb, kelvin, ab, gm, ev, dro, pe, sub
        int[] usual = { 1, 0, 0, 0, Params.WB_AUTO, 0, 0, 0, 0, 6, 0, 0 };
        for (int k : new int[] { 1, 2, 3 }) for (int n = -3; n <= 3; n++) { int[] c = usual.clone(); c[k] = n; all.add(c); }
        for (int k : new int[] { 6, 7 }) for (int n = -7; n <= 7; n++) { int[] c = usual.clone(); c[k] = n; all.add(c); }
        for (int n = -15; n <= 15; n++) { int[] c = usual.clone(); c[8] = n; all.add(c); }
        for (int n = 0; n <= 6; n++) { int[] c = usual.clone(); c[9] = n; all.add(c); }
        for (int n = 2500; n <= 9900; n += 100) { int[] c = usual.clone(); c[4] = Params.WB_KELVIN; c[5] = n; all.add(c); }
        int[] keep = usual.clone(); keep[4] = 0; all.add(keep);
        for (String s : RecipeShare.STYLES) { int[] c = usual.clone(); c[0] = indexOf(Recipes.STYLE_NAMES, s); all.add(c); }
        for (int pe = 0; pe < Recipes.PE_KEYS.length; pe++)
            for (int sub = 0; sub < (Recipes.subValues(pe) == null ? 1 : Recipes.subValues(pe).length); sub++) { int[] c = usual.clone(); c[10] = pe; c[11] = sub; all.add(c); }
        for (int[] c : all)
            assertGoesRound(new Recipes.Recipe(Recipes.CUSTOM, "A", c[0], c[1], c[2], c[3], c[4], c[5], c[6], c[7], c[10], c[8], c[9], c[11], null, lut), java.util.Arrays.toString(c));
        Recipes.Recipe plain = RecipeShare.decode(PLAIN);
        List<IspProfiles.Look> looks = new ArrayList<>();
        for (int n = 1; n < IspProfiles.CURVES; n++) looks.add(new IspProfiles.Look(n, 0));
        for (int n = 0; n < IspProfiles.GAMUTS; n++) looks.add(new IspProfiles.Look(1, n));
        for (int n = -IspProfiles.SAT_MAX; n <= IspProfiles.SAT_MAX; n++) {
            int black = Math.max(-IspProfiles.BLACK_MAX, Math.min(IspProfiles.BLACK_MAX, n)), seven = Math.max(-7, Math.min(7, n));
            looks.add(new IspProfiles.Look(2, 1, black, seven, Math.abs(n) % 3, 75 + Math.abs(n) % 31, n % 6, n, seven, -seven).normal());
            looks.add(new IspProfiles.Look(2, 1, -black, 0, IspProfiles.MIDDLE, IspProfiles.KNEE_OFF, 0, -n, -seven, seven));
        }
        for (IspProfiles.Look l : looks)
            assertGoesRound(new Recipes.Recipe(Recipes.CUSTOM, "A", 1, 0, 0, 0, Params.WB_AUTO, 0, 0, 0, 0, 0, 6, 0, l, lut), l.toString());
    }

    @Test void everyNameComesBackBesideALut() {
        for (int i = 0; i < 128; i++) {
            char c = (char) i;
            assertEquals(CustomRecipes.nameChar(c), RecipeShareV3.CHARS.indexOf(c) >= 0, "a name's character: " + i);
            if (!CustomRecipes.nameChar(c) || c == ' ') continue;
            for (String name : new String[] { "" + c, "a" + c + "a", " .".charAt(1) + " " + c, "xxxxxxxxxxxxxxxxxxxxxxx" + c })
                for (String own : new String[] { "LUT", name, "b" + c })
                    assertGoesRound(withLut(CustomRecipes.renamed(RecipeShare.decode(PLAIN), name), new LutLook(null, null, new LutLook.Cube(new byte[LutModel.BYTES], own), 100)), name + ", " + own);
        }
    }

    @Test void theChancesOfEveryRowAddUp() throws Exception {
        for (String table : new String[] { "RESIDUALS", "LETTERS" }) {
            java.lang.reflect.Field f = RecipeShareV3.class.getDeclaredField(table);
            f.setAccessible(true);
            for (int[] row : (int[][]) f.get(null)) {
                int sum = 0;
                for (int n : row) { assertTrue(n > 0, table); sum += n; }
                assertEquals(1024, sum, table);
                assertEquals(table.equals("LETTERS") ? RecipeShareV3.CHARS.length() : 11, row.length, table);
            }
        }
    }

    @Test void aCodeInDigitsIsTheSameRecipe() throws IOException {
        for (String[] v : vectors("qr")) {
            assertEquals(RecipeShare.PREFIX + v[1], RecipeShare.qrText(RecipeShare.PREFIX + v[2]));
            assertEquals(0, v[1].length() % 4, "an app that predates it takes it for base64url, whose first byte is a version it does not know");
            assertEquals(0xDC, RecipeShare.unBase64Url(v[1])[0] & 0xFC, "and so says to update");
            for (String prefix : new String[] { RecipeShare.PREFIX, "https://www.recipelab.io/r#" }) {
                assertSameRecipe(RecipeShare.decode(prefix + v[2]), RecipeShare.decode(prefix + v[1]), v[1]);
                assertFalse(RecipeShare.needsNewerApp(prefix + v[1]));
                assertEquals(QrScan.RECIPE, QrScan.kind(prefix + v[1]));
            }
        }
        for (String kind : new String[] { "valid", "profile" })
            for (String[] v : vectors(kind)) assertEquals(RecipeShare.PREFIX + v[1], RecipeShare.qrText(RecipeShare.PREFIX + v[1]), "older versions stay letters");
    }

    @Test void aLutIsRoundedOnce() throws IOException {
        for (String[] v : vectors("rounded")) {
            byte[] exact = java.util.Base64.getDecoder().decode(v[1]), rounded = java.util.Base64.getDecoder().decode(v[2]);
            assertArrayEquals(rounded, RecipeShareV3.rounded(exact));
            assertArrayEquals(rounded, RecipeShareV3.rounded(rounded), "again: nothing changes");
            Recipes.Recipe r = withLut(RecipeShare.decode(PLAIN), new LutLook(null, null, new LutLook.Cube(exact, "LUT"), 100));
            assertArrayEquals(rounded, RecipeShare.decode(RecipeShare.encode(r)).lut.cube.table());
        }
    }

    /** a link with one character wrong, or without its end, is refused: 1 in 65521 would pass by chance, none of these does */
    @Test void aDamagedVersionThreeLinkIsInvalid() throws IOException {
        String letters = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_";
        for (String kind : new String[] { "lut", "qr" })
            for (String[] v : vectors(kind)) {
                String code = v[1];
                for (int n = 1; n < code.length(); n++) assertNull(RecipeShare.decode(RecipeShare.PREFIX + code.substring(0, n)), code + " cut to " + n);
                for (int i = 2; i < code.length(); i++) {
                    char c = kind.equals("lut") ? letters.charAt((letters.indexOf(code.charAt(i)) + 1 + i % 60) % 64) : (char) ('0' + (code.charAt(i) - '0' + 1 + i % 9) % 10);
                    String wrong = RecipeShare.PREFIX + code.substring(0, i) + c + code.substring(i + 1);
                    assertNull(RecipeShare.decode(wrong), wrong);
                    assertFalse(RecipeShare.needsNewerApp(wrong), wrong);
                }
            }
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
        assertTrue(RecipeShare.qr(RecipeShare.encode(r)).size <= 37, "version 1: a version 5 code");
        r = new Recipes.Recipe(Recipes.CUSTOM, "xxxxxxxxxxxxxxxxxxxxxxxx", 1, 0, 0, 0, Params.WB_KELVIN, 9900, 0, 0, 1, 0, 6, 4,
                new IspProfiles.Look(IspProfiles.HLG, IspProfiles.BT2020, 15, 7, IspProfiles.WIDE, 105, 5, 32, 7, 7));
        QrCode qr = RecipeShare.qr(RecipeShare.encode(r));
        assertTrue(qr.size <= 41, "version 2: a version 6 code, modules " + qr.size);
        // finder pattern in the top left corner
        for (int i = 0; i < 7; i++) { assertTrue(qr.getModule(i, 0)); assertTrue(qr.getModule(0, i)); }
        assertFalse(qr.getModule(1, 1));
        assertTrue(qr.getModule(3, 3));
    }

    /** a recipe with no value the usual one, the least likely names there are, and {@code table} */
    static Recipes.Recipe largest(byte[] table) {
        int[] m = new int[LutMix.COUNT], g = new int[LutGrade.COUNT];
        for (int i = 0; i < m.length; i++) m[i] = LutMix.max(i);
        for (int i = 0; i < g.length; i++) g[i] = LutGrade.max(i);
        return new Recipes.Recipe(Recipes.CUSTOM, "&&&&&&&&&&&&&&&&&&&&&&&&", 2, 3, 3, 3, Params.WB_KELVIN, 9900, 7, 7, 1, 15, 5, 4,
                new IspProfiles.Look(IspProfiles.HLG, IspProfiles.BT2020, 15, 7, IspProfiles.WIDE, 105, 5, 32, 7, 7),
                new LutLook(m, g, table == null ? null : new LutLook.Cube(table, "++++++++++++++++++++++++"), 99));
    }

    /** Whatever the recipe holds: a table of noise is the worst, and is written plain, so it has a size no other goes past. */
    @Test void anyRecipeWithAnyLutFitsAQrCode() {
        java.util.Random rnd = new java.util.Random(3);
        int longest = 0;
        for (int k = 0; k < 60; k++) {
            byte[] t = new byte[LutModel.BYTES];
            rnd.nextBytes(t);
            int[] ends = { LutModel.LO, LutModel.HI };
            for (int i = 0; i < t.length; i++)
                t[i] = (byte) (k % 4 == 0 ? t[i] >> 1 : k % 4 == 1 ? ends[t[i] & 1] : k % 4 == 2 ? ends[i % 2] : LutModel.HI);
            Recipes.Recipe r = largest(t);
            String link = RecipeShare.encode(r);
            longest = Math.max(longest, link.length());
            assertTrue(RecipeShare.qr(link).size <= RecipeShare.LARGEST, k + ": " + RecipeShare.qr(link).size + " modules");
            Recipes.Recipe back = RecipeShare.decode(RecipeShare.qrText(link));
            assertArrayEquals(RecipeShareV3.rounded(t), back.lut.cube.table(), "table " + k);
            assertEquals(r.look, back.look);
        }
        assertTrue(longest <= RecipeShare.LONGEST && longest > RecipeShare.LONGEST - 3, "the longest is " + longest);
        assertEquals(41, RecipeShare.qr(RecipeShare.encode(largest(null))).size, "without a LUT: a version 6 code");
    }

    /** a film look's LUT: smooth, so most values are told from the ones before them */
    @Test void aLookOfAnOrdinaryLutIsAboutHalfOfThat() throws IOException {
        for (String[] v : vectors("lut")) if (v[2].equals("Kodak Portra 400")) {
            assertTrue(v[1].length() < 380, v[1].length() + " characters");
            assertTrue(RecipeShare.qr(RecipeShare.PREFIX + v[1]).size <= 69);
            return;
        }
        fail("no such vector");
    }

    @Test void aModuleIsAWholeNumberOfPixelsOnTheCamerasScreen() {
        // QrView.drawShare on the 640 x 480 screen, its key legend on one line or two
        for (int side : new int[] { 480 - 3 * 12 - 16, 480 - 3 * 12 - 34 }) {
            assertEquals(4, RecipeShare.modulePixels(side, RecipeShare.LARGEST), "the largest code on " + side);
            assertTrue(RecipeShare.modulePixels(side, RecipeShare.LARGEST) * (RecipeShare.LARGEST + 8) <= side, "with its quiet zone");
            assertEquals(5, RecipeShare.modulePixels(side, 73), "a film look's");
            assertTrue(RecipeShare.modulePixels(side, 41) >= 8);
        }
        assertEquals(1, RecipeShare.modulePixels(10, 49), "never none");
    }

    @Test void anotherFamilysLinkIsNewerInEveryVersion() throws IOException {
        for (String kind : new String[] { "valid", "profile" }) {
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
