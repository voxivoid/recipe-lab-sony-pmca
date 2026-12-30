package com.voxivoid.recipelab;

import static com.voxivoid.recipelab.Params.*;
import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A recipe's 3D LUT look through its file and through the staged rows, the cube beside them included. */
class LutRecipeTest {
    /** the recipe files Recipe Lab Studio reads and writes too, byte for byte: written with RECIPELAB_WRITE_GOLDEN=1 */
    static final Path MIXED = Paths.get("test/fixtures/recipe-lut-mixed.yml"), LARGEST = Paths.get("test/fixtures/recipe-lut-largest.yml");

    private static Recipes.Recipe recipe(String name, LutLook lut) {
        return new Recipes.Recipe(Recipes.CUSTOM, name, Recipes.NEUTRAL, -1, 1, 0, WB_KELVIN, 5200, 2, -1, 0, 1, 3, 0, null, lut);
    }
    private static LutLook.Cube cube(int seed, String name) { return new LutLook.Cube(LutLookTest.table(seed), name); }

    /** the look of the mixed file: some mixer, tone and grade, a named cube at 80 */
    static LutLook mixedLook() {
        int[] m = new int[LutMix.COUNT], g = LutLookTest.grade(LutGrade.SHADOWS, 215, 30, -5);
        m[LutMix.index(1, LutMix.HUE)] = -12; m[LutMix.index(5, LutMix.LUM)] = 7; m[LutMix.COUNT - 1] = -4;
        g[LutGrade.index(LutGrade.MIDTONES, LutGrade.HUE)] = 40; g[LutGrade.BALANCE] = 20;
        return new LutLook(m, g, new LutLook.Cube(LutLookGoldenTest.film(), "Teal and Orange"), 80);
    }

    private static Recipes.Recipe largest(int style, int pe, int sub) {
        int[] m = new int[LutMix.COUNT], g = new int[LutGrade.COUNT];
        for (int i = 0; i < m.length; i++) m[i] = -LutMix.max(i);
        for (int i = 0; i < g.length; i++) g[i] = LutGrade.signed(i) ? LutGrade.min(i) : LutGrade.max(i);
        IspProfiles.Look look = new IspProfiles.Look(IspProfiles.indexOf(IspProfiles.CURVE_CODES, "itu709-800"), IspProfiles.indexOf(IspProfiles.GAMUT_CODES, "s-gamut3-cine"),
                -IspProfiles.BLACK_MAX, -IspProfiles.BGAMMA_MAX, 1, IspProfiles.KNEE_MAX, -IspProfiles.SLOPE_MAX, -IspProfiles.SAT_MAX, -IspProfiles.PHASE_MAX, -IspProfiles.CONTRAST_MAX);
        return new Recipes.Recipe(Recipes.CUSTOM, "Kodak Vision3 500T (day)", style, -3, -3, -3, WB_KELVIN, 9900, -7, -7, pe, -14, Recipes.DRO_AUTO, sub, look,
                new LutLook(m, g, cube(3, "Kodak Vision3 500T (day)"), 99));   // strength 0..99: 100 is left out
    }
    private static String file(Recipes.Recipe r) { return RecipeFormats.write(r, "DSC-RX100M5A"); }

    @Test void theSharedRecipeFilesAreWhatThisAppWrites() throws Exception {
        Recipes.Recipe[] r = { recipe("Mixed", mixedLook()), largest(Recipes.LANDSCAPE, 3, 0) };
        Path[] at = { MIXED, LARGEST };
        for (int i = 0; i < r.length; i++) {
            if ("1".equals(System.getenv("RECIPELAB_WRITE_GOLDEN"))) Files.write(at[i], file(r[i]).getBytes(StandardCharsets.UTF_8));
            String on = new String(Files.readAllBytes(at[i]), StandardCharsets.UTF_8);
            assertEquals(file(r[i]), on, "run RECIPELAB_WRITE_GOLDEN=1 tools/test.sh LutRecipe, then copy the file to Studio");
            CustomRecipes.Parsed p = RecipeFormats.parse(on, "x");
            assertNotNull(p.recipe, p.error);
            assertEquals(r[i].lut, p.recipe.lut);
            assertEquals(r[i].look, p.recipe.look);
            assertEquals(file(r[i]), file(p.recipe));
        }
    }

    @Test void theLargestFileFitsWhereRecipeFilesAreRead() {
        int most = 0;
        for (int style = 1; style < Recipes.STYLE_NAMES.length; style++) if (Recipes.styleKnown(style))
            for (int pe = 0; pe < Recipes.PE_KEYS.length; pe++) {
                String[] sv = Recipes.subValues(pe);
                for (int sub = 0; sub < (sv == null ? 1 : sv.length); sub++) most = Math.max(most, file(largest(style, pe, sub)).getBytes(StandardCharsets.UTF_8).length);
            }
        assertTrue(most < CustomRecipes.MAX_BYTES, most + " bytes");
        assertEquals(CustomRecipes.MAX_BYTES, com.voxivoid.recipelab.transfer.Protocol.MAX_RECIPE_BYTES);
        assertTrue(largest(1, 0, 0).lut.fileText().length() > 3000, "and look.txt is most of it: its reader takes as much");
        assertTrue(file(largest(Recipes.LANDSCAPE, 3, 0)).length() > most - 40, "the shared file is about as large as they get");
    }

    @Test void theFolderKeepsTheLargestRecipe(@TempDir File dir) throws Exception {
        Recipes.Recipe r = largest(Recipes.LANDSCAPE, 3, 0);
        CustomRecipes.save(dir, r, "DSC-RX100M5A", null);
        CustomRecipes.Loaded l = CustomRecipes.load(dir);
        assertEquals(Collections.<String>emptyList(), l.skipped);
        assertEquals(r.lut, l.entries.get(0).recipe.lut);
    }

    // ------------------------------------------------------------ which format, and what it refuses
    @Test void anyPartOfTheLookMakesItFormat4() {
        int[] m = new int[LutMix.COUNT]; m[0] = 1;
        LutLook[] some = { LutLook.ofMix(m), new LutLook(null, LutLookTest.grade(3, 0, 0, 1), null, 100), new LutLook(null, null, new LutLook.Cube(new byte[LutModel.BYTES], "LUT"), 0) };
        for (LutLook l : some) {
            Recipes.Recipe r = recipe("x", l);
            assertTrue(r.hasLut());
            assertEquals(4, RecipeFormats.writerFor(r).version());
            assertEquals(l, RecipeFormats.parse(RecipeFormats.write(r, null), "x").recipe.lut);
            assertEquals(l, RecipeShare.decode(RecipeShare.encode(r)).lut, "and its link carries it");
        }
        Recipes.Recipe idle = recipe("x", new LutLook(null, LutLookTest.grade(0, 200, 0, 0), null, 100));
        assertFalse(idle.hasLut());
        assertEquals(2, RecipeFormats.writerFor(idle).version(), "a hue alone is no grade");
    }

    @Test void aFormat4FileWithoutALookIsAPlainRecipe() {
        String s = RecipeFormats.write(recipe("x", null), null).replace("format: 2", "format: 4");
        CustomRecipes.Parsed p = RecipeFormats.parse(s, "x");
        assertNotNull(p.recipe, p.error);
        assertFalse(p.recipe.hasLut());
    }

    @Test void aBadValueRefusesTheFileAndNamesItsKey() {
        String s = file(recipe("x", mixedLook())), cube = LutLook.base64(LutLookGoldenTest.film());
        String[][] bad = { { "grade-shadows-hue: 215", "grade-shadows-hue: 360" }, { "grade-shadows-saturation: 30", "grade-shadows-saturation: -1" },
            { "grade-shadows-luminance: -5", "grade-shadows-luminance: -101" }, { "grade-balance: +20", "grade-balance: +101" }, { "mixer-orange-hue: -12", "mixer-orange-hue: -31" },
            { "lut-strength: 80", "lut-strength: 101" }, { "lut-name: \"Teal and Orange\"", "lut-name: \"Teal/Orange\"" }, { "lut: " + cube, "lut: " + cube.substring(4) }, { "lut: " + cube, "" } };
        for (String[] b : bad) {
            assertTrue(s.contains(b[0]), b[0]);
            CustomRecipes.Parsed p = RecipeFormats.parse(s.replace(b[0], b[1]), "x");
            assertNull(p.recipe, b[1]);
            String key = b[1].isEmpty() ? "lut-name" : b[1].substring(0, b[1].indexOf(':'));
            assertTrue(p.error.startsWith(key + ": "), p.error);
            assertTrue(p.error.length() < 80, "a message, not the table: " + p.error);
        }
    }

    @Test void aRecipeOutOfRangeIsAProblemByItsKey() {
        assertNull(CustomRecipes.problem(recipe("x", mixedLook())));
        assertTrue(CustomRecipes.problem(recipe("x", new LutLook(null, null, cube(1, "x"), 101))).startsWith("lut-strength: "));
    }

    @Test void aRenamedRecipeKeepsItsLook() { assertEquals(mixedLook(), CustomRecipes.renamed(recipe("a", mixedLook()), "b").lut); }

    @Test void aSharedRecipeIsNotTheOneWithALookOnTop() {
        assertFalse(CustomRecipes.sameLook(recipe("a", mixedLook()), recipe("a", null)));
        assertFalse(CustomRecipes.sameLook(recipe("a", null), recipe("a", mixedLook())));
        assertTrue(CustomRecipes.sameLook(recipe("a", mixedLook()), recipe("b", mixedLook())));
    }

    /** RECIPES/LINKS.TXT: the only place a recipe with a LUT is shared from, as no QR code holds it */
    @Test void theLinksFileHoldsARecipeWithALutToo() {
        Recipes.Recipe r = largest(Recipes.LANDSCAPE, 3, 0);
        assertFalse(RecipeShare.fitsQr(r));
        String text = CustomRecipes.linksText(java.util.Arrays.asList(new CustomRecipes.Entry(recipe("Plain", null), "PLAIN.YML"), new CustomRecipes.Entry(r, "BIG.YML")));
        String[] lines = text.split("\r\n");
        assertEquals("Plain", lines[2]);
        assertEquals(r.name, lines[5]);
        assertEquals(r.lut, RecipeShare.decode(lines[6]).lut, "one line, whole");
        assertTrue(lines[6].length() > 1700 && lines[6].length() < 1900, lines[6].length() + " characters");
    }

    @Test void aScannedRecipeIsNewNextToOneWithAnotherLookOfItsName() {
        java.util.List<CustomRecipes.Entry> have = Collections.singletonList(new CustomRecipes.Entry(recipe("a", null), "A.YML"));
        assertEquals("a 2", CustomRecipes.sharedName(recipe("a", mixedLook()), have));
        assertNull(CustomRecipes.sharedName(recipe("A", null), have));
    }

    // ------------------------------------------------------------ the rows, and the cube beside them
    @Test void theRowsAndTheCubeAreTheWholeLook() {
        int[] rows = Fixtures.factoryRows();
        LutLook l = mixedLook();
        LutLook.Cube c = Params.putLut(l, rows);
        assertSame(l.cube, c);
        assertEquals(l, Params.lut(rows, c));
        assertEquals(-12, rows[R_MIX0 + 3]);
        assertEquals(215, rows[R_GRADE0]);
        assertEquals(20, rows[R_GRADEEND]);
        assertEquals(80, rows[R_STRENGTH]);
        assertEquals(R_GRADEEND + 1, R_STRENGTH);
        assertNull(Params.putLut(null, rows));
        assertEquals(LutLook.NONE, Params.lut(rows, null));
        assertEquals(50, rows[R_GRADE0 + LutGrade.BLENDING]);
        assertEquals(100, rows[R_STRENGTH]);
        assertEquals(0, rows[R_GRADE0], "a recipe without a look resets every row");
    }

    @Test void theRowsNameAndRangeAreTheLooks() {
        for (int i = 0; i < LutGrade.COUNT; i++) {
            assertEquals(LutGrade.rowName(i), ROW_NAME[R_GRADE0 + i]);
            assertEquals(LutGrade.min(i), ROW_MIN[R_GRADE0 + i]);
            assertEquals(LutGrade.max(i), ROW_MAX[R_GRADE0 + i]);
        }
        assertEquals("LUT", ROW_NAME[R_STRENGTH]);
        assertEquals(0, ROW_MIN[R_STRENGTH]);
        assertEquals(100, ROW_MAX[R_STRENGTH]);
        assertEquals("LOOK", ROW_NAME[R_LOOK]);
        assertEquals(N, ROW_NAME.length); assertEquals(N, ROW_MIN.length); assertEquals(N, ROW_MAX.length);
        for (int r = R_MIX0; r < N; r++) assertEquals(NO_SLOT, ROW_ID[r]);
    }

    @Test void stagingAnotherRecipeTakesItsCubeAndLeavesNoneBehind() {
        int[] rows = Fixtures.factoryRows();
        Recipes.Recipe with = recipe("a", mixedLook()), other = recipe("b", new LutLook(null, null, cube(5, "Other"), 40)), plain = recipe("c", null);
        LutLook.Cube c = Params.stage(with, rows);
        assertEquals(with.lut, Params.lut(rows, c));
        assertFalse(differsFromRecipe(with, rows, c));
        assertTrue(differsFromRecipe(with, rows, null), "without its cube it is another look");
        assertTrue(differsFromRecipe(with, rows, cube(5, "Teal and Orange")));
        c = Params.stage(other, rows);
        assertEquals(other.lut, Params.lut(rows, c));
        c = Params.stage(plain, rows);
        assertNull(c);
        assertFalse(differsFromRecipe(plain, rows, c));
        assertNull(CustomRecipes.recipe("d", rows, c).lut);
    }

    @Test void aCopyOfTheRowsKeepsTheCube() {
        int[] rows = Fixtures.factoryRows();
        LutLook.Cube c = Params.stage(recipe("a", mixedLook()), rows);
        rows[R_STRENGTH] = 35; rows[R_GRADE0 + 1] = 90;
        Recipes.Recipe copy = CustomRecipes.recipe("copy", rows, c);
        assertEquals(35, copy.lut.strength);
        assertEquals(90, copy.lut.grade()[1]);
        assertEquals(mixedLook().cube, copy.lut.cube);
        assertFalse(differsFromRecipe(copy, rows, c));
        assertTrue(differsFromRecipe(recipe("a", mixedLook()), rows, c));
    }

    @Test void anotherCubeIsOneValueToApply() {
        int[] cur = Fixtures.factoryRows(), e;
        Params.putLut(null, cur); e = cur.clone();
        assertEquals(0, dirtyRows(cur, null, e, null, 0));
        assertEquals(1, dirtyRows(cur, null, e, cube(1, "x"), 0));
        assertEquals(1, dirtyRows(cur, cube(1, "x"), e, null, 0), "and taking it off");
        assertEquals(1, dirtyRows(cur, cube(1, "x"), e, cube(1, "y"), 0));
        assertEquals(0, dirtyRows(cur, cube(1, "x"), e, cube(1, "x"), 0));
        e[R_STRENGTH] = 60;
        assertEquals(1, dirtyRows(cur, cube(1, "x"), e, cube(1, "x"), 0));
        assertEquals(1, dirtyRows(cur, null, e, cube(1, "x"), 0), "its strength is not counted with it");
        assertEquals(0, dirtyRows(cur, null, e, null, 0), "no cube, nothing to be strong");
        assertTrue(rowDirty(R_STRENGTH, cur, e, 0));
        assertTrue(writes(cur, e, 0).isEmpty(), "the LUT is not the store");
    }

    @Test void aGradeEditIsDirtyOnceItDoesSomething() {
        int[] cur = Fixtures.factoryRows(), e;
        Params.putLut(null, cur); e = cur.clone();
        e[R_GRADE0] = 200; e[R_GRADE0 + LutGrade.BLENDING] = 80;
        assertEquals(0, dirtyRows(cur, null, e, null, 0), "a hue without saturation");
        e[R_GRADE0 + 1] = 5;
        assertEquals(3, dirtyRows(cur, null, e, null, 0));
        assertEquals(3, dirtyRows(e, null, cur, null, 0), "taking it off again");
        assertTrue(writes(cur, e, 0).isEmpty());
    }

    @Test void theAppliedEditComesBackOnlyWithItsCube() {
        int[] rows = Fixtures.factoryRows();
        LutLook.Cube c = Params.stage(recipe("a", mixedLook()), rows);
        int[] kept = rowsFrom(rowsText(rows));
        LutLook.Cube keptCube = LutLook.Cube.from(c.text());
        assertTrue(showsAppliedEdit("a", kept, keptCube, "a", rows, c));
        assertFalse(showsAppliedEdit("a", kept, null, "a", rows, c));
        assertFalse(showsAppliedEdit("a", kept, keptCube, "a", rows, cube(2, c.name)));
    }

    @Test void aStepWrapsAHueAndStopsTheRest() {
        int[] e = Fixtures.factoryRows();
        Params.putLut(null, e);
        for (int range = 0; range < LutGrade.RANGES; range++) {
            int r = R_GRADE0 + LutGrade.index(range, LutGrade.HUE);
            step(e, r, -1, Q_FINE); assertEquals(355, e[r]);
            step(e, r, +1, Q_FINE); assertEquals(0, e[r]);
            e[r] = 358; step(e, r, +1, Q_FINE); assertEquals(0, e[r], "a step lands on a multiple of 5");
            e[r] = 2; step(e, r, -1, Q_FINE); assertEquals(0, e[r]);
            step(e, r, +1, Q_FINE); assertEquals(5, e[r]);
            step(e, r + 1, +1, Q_FINE); assertEquals(5, e[r + 1]); e[r + 1] = 0;
            step(e, r + 1, -1, Q_FINE); assertEquals(0, e[r + 1]);
            e[r + 2] = 100; step(e, r + 2, +1, Q_FINE); assertEquals(100, e[r + 2]);
            step(e, r + 2, -1, Q_FINE); assertEquals(95, e[r + 2]);
            e[r + 2] = -3; step(e, r + 2, +1, Q_FINE); assertEquals(0, e[r + 2], "through 0, not over it");
            e[r + 2] = -3; step(e, r + 2, -1, Q_FINE); assertEquals(-5, e[r + 2]);
            e[r + 2] = -100; step(e, r + 2, -1, Q_FINE); assertEquals(-100, e[r + 2]);
        }
        step(e, R_STRENGTH, +1, Q_FINE); assertEquals(100, e[R_STRENGTH]);
        step(e, R_STRENGTH, -1, Q_FINE); assertEquals(95, e[R_STRENGTH]);
        e[R_STRENGTH] = 97; step(e, R_STRENGTH, -1, Q_FINE); assertEquals(95, e[R_STRENGTH]);
        e[R_STRENGTH] = 97; step(e, R_STRENGTH, +1, Q_FINE); assertEquals(100, e[R_STRENGTH]);
        int[] before = e.clone();
        step(e, R_MIXER, +1, Q_FINE); step(e, R_GRADE, -1, Q_FINE);
        assertArrayEquals(before, e, "a chip that opens a page has no value to step");
        e[R_STRENGTH] = 3; step(e, R_STRENGTH, -1, Q_FINE); assertEquals(0, e[R_STRENGTH]);
    }

    @Test void threeChipsStandForTheWholeLook() {
        int[] e = Fixtures.factoryRows();
        for (int r = R_MIX0; r <= R_GRADEEND; r++) {
            assertFalse(rowVisible(r, e, cube(1, "x")), ROW_NAME[r]);
            for (int o : ORDER) assertNotEquals(r, o);
            assertTrue(lutRow(r));
        }
        assertTrue(lutRow(R_STRENGTH)); assertFalse(lutRow(R_MIXER)); assertFalse(lutRow(R_GRADE));
        assertArrayEquals(new int[] { R_MIXER, R_GRADE, R_STRENGTH }, java.util.Arrays.copyOfRange(ORDER, 14, 17));
        assertEquals(R_DRO, ORDER[13]); assertEquals(R_GAMMA, ORDER[17], "between the exposure and the profile");
        assertEquals("MIXER", ROW_NAME[R_MIXER]); assertEquals("GRADE", ROW_NAME[R_GRADE]);
        for (int r : new int[] { R_MIXER, R_GRADE, R_STRENGTH }) assertEquals(G_MIX, chipGroup(r));
        assertEquals(G_PROFILE, chipGroup(R_SCURVE));
        assertTrue(separatorBefore(R_MIXER, e, null)); assertFalse(separatorBefore(R_GRADE, e, null)); assertFalse(separatorBefore(R_STRENGTH, e, cube(1, "x")));
        assertTrue(separatorBefore(R_GAMMA, e, null)); assertTrue(separatorBefore(R_GAMMA, e, cube(1, "x")));
    }

    @Test void theLutChipShowsOnlyWithACube() {
        int[] e = Fixtures.factoryRows();
        assertFalse(rowVisible(R_STRENGTH, e, null)); assertTrue(rowVisible(R_STRENGTH, e, cube(1, "x")));
        assertEquals(R_GAMMA, nextChip(R_GRADE, +1, e, null));
        assertEquals(R_STRENGTH, nextChip(R_GRADE, +1, e, cube(1, "x")));
        assertEquals(R_STRENGTH, nextChip(R_GAMMA, -1, e, cube(1, "x")));
        assertEquals(R_STRENGTH, enterChips(R_STRENGTH, e, cube(1, "x")));
        assertEquals(R_QUAL, enterChips(R_STRENGTH, e, null), "the recipe under it has none now");
    }

    @Test void mixerAndGradeShowUnderBlackAndWhiteAndAnEffect() {
        int[] e = Fixtures.factoryRows();
        e[R_STYLE] = Recipes.MONO;
        assertTrue(rowVisible(R_MIXER, e, null)); assertTrue(rowVisible(R_GRADE, e, null));
        e[R_PE] = Recipes.PE_TOY;
        assertTrue(rowVisible(R_MIXER, e, null)); assertTrue(rowVisible(R_GRADE, e, null));
    }

    @Test void theChipsSayOnOnceSomethingShows() {
        int[] e = Fixtures.factoryRows();
        Params.putLut(null, e);
        assertEquals("off", fmt(R_MIXER, 0, e)); assertEquals("off", fmt(R_GRADE, 0, e));
        for (int r : new int[] { R_MIX0, R_TONE0, R_MIXEND }) {
            e[r] = -1; assertEquals("on", fmt(R_MIXER, 0, e)); assertEquals("off", fmt(R_GRADE, 0, e)); e[r] = 0;
        }
        e[R_GRADE0] = 90; e[R_GRADEEND] = 10;
        assertEquals("off", fmt(R_GRADE, 0, e), "a hue and a balance colour nothing");
        e[R_GRADE0 + 1] = 5;
        assertEquals("on", fmt(R_GRADE, 0, e)); assertEquals("off", fmt(R_MIXER, 0, e));
    }

    @Test void aChipIsDirtyForAnyOfItsRowsAndIsNotCounted() {
        int[] cur = Fixtures.factoryRows(), e;
        Params.putLut(null, cur); e = cur.clone();
        assertFalse(rowDirty(R_MIXER, cur, e, 0)); assertFalse(rowDirty(R_GRADE, cur, e, 0));
        for (int r : new int[] { R_MIX0, R_MIXEND }) {
            e[r] = 1;
            assertTrue(rowDirty(R_MIXER, cur, e, 0)); assertFalse(rowDirty(R_GRADE, cur, e, 0));
            assertEquals(1, dirtyRows(cur, null, e, null, 0), "the value, not its chip too");
            assertTrue(writes(cur, e, 0).isEmpty());
            e[r] = 0;
        }
        e[R_GRADEEND] = 20;
        assertFalse(rowDirty(R_GRADE, cur, e, 0), "a balance alone does nothing");
        cur[R_GRADE0 + 2] = e[R_GRADE0 + 2] = 40;
        assertTrue(rowDirty(R_GRADE, cur, e, 0), "the last grade value counts");
        assertFalse(rowDirty(R_MIXER, cur, e, 0));
        e[R_GRADEEND] = 0; e[R_GRADE0] = 5;
        assertTrue(rowDirty(R_GRADE, cur, e, 0), "and the first");
    }

    @Test void theLutChipIsDirtyForAnotherCubeOrStrength() {
        int[] cur = Fixtures.factoryRows(), e;
        Params.putLut(null, cur); e = cur.clone();
        LutLook.Cube a = cube(1, "x");
        assertFalse(cubeDirty(cur, a, e, cube(1, "x"))); assertFalse(cubeDirty(cur, null, e, null));
        assertTrue(cubeDirty(cur, null, e, a)); assertTrue(cubeDirty(cur, a, e, cube(2, "x")));
        e[R_STRENGTH] = 95;
        assertTrue(cubeDirty(cur, a, e, a)); assertFalse(cubeDirty(cur, null, e, null));
    }

    @Test void theLutChipCutsALongNameAndKeepsTheStrength() {
        TextFit.Width px = new TextFit.Width() { public float of(String s, int a, int b) { return 10 * (b - a); } };
        assertEquals("Teal 80%", lutChip(cube(1, "Teal"), 80, px, 80), "just fits");
        assertEquals("Te… 80%", lutChip(cube(1, "Teal"), 80, px, 70));
        assertEquals("T… 100%", lutChip(cube(1, "Teal"), 100, px, 70));
        assertEquals("55%", lutChip(cube(1, LutLook.CUBE_NAME), 55, px, 500), "a cube nobody named: the chip says LUT already");
        assertEquals("100%", lutChip(null, 100, px, 500));
    }

    @Test void theDefaultsAreTheNeutralLook() {
        int[] want = new int[N], got = new int[N];
        Params.putLut(null, want);
        for (int r = R_MIX0; r <= R_STRENGTH; r++) got[r] = Params.def(r);
        assertArrayEquals(want, got);
    }

    @Test void theRowsKnowTheirPart() {
        assertFalse(lutRow(R_LOOK));
        assertTrue(lutRow(R_MIX0));
    }

    @Test void aGradeValueShowsASignOnlyWhenItGoesBothWays() {
        int[] e = Fixtures.factoryRows();
        assertEquals("200", fmt(R_GRADE0, 200, e));
        assertEquals("30", fmt(R_GRADE0 + 1, 30, e));
        assertEquals("+30", fmt(R_GRADE0 + 2, 30, e));
        assertEquals("-30", fmt(R_GRADE0 + 2, -30, e));
        assertEquals("50", fmt(R_GRADE0 + LutGrade.BLENDING, 50, e));
        assertEquals("+5", fmt(R_GRADEEND, 5, e));
        assertEquals("80%", fmt(R_STRENGTH, 80, e));
        assertEquals("+3", fmt(R_MIX0, 3, e));
    }

    @Test void everyRowBelongsToItsPart() {
        for (int r = 0; r < Params.ROW_MIN.length; r++) {
            assertEquals(r >= Params.R_MIX0 && r < Params.R_MIX0 + LutMix.COUNT, Params.mixRow(r), "mix " + r);
            assertEquals(r >= Params.R_GRADE0 && r < Params.R_GRADE0 + LutGrade.COUNT, Params.gradeRow(r), "grade " + r);
        }
    }

    @Test void theLogNamesTheCubeOnlyWhenThereIsOne() {
        int[] e = Fixtures.factoryRows();
        LutLook.Cube c = Params.putLut(mixedLook(), e);
        String with = CardLog.state(e, c), without = CardLog.state(e, null);
        assertTrue(with.endsWith(" LUT=80 CUBE=Teal_and_Orange"), with);
        assertTrue(with.contains(" SHADOWS_HUE=215 "), with);
        assertFalse(without.contains("LUT=") || without.contains("CUBE"), without);
        assertFalse(with.contains("MIXER=") || with.contains("GRADE="), "the chips have no value of their own: " + with);
    }
}
