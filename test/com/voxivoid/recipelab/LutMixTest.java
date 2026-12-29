package com.voxivoid.recipelab;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class LutMixTest {
    private static int[] zero() { return new int[LutMix.COUNT]; }
    private static int node(int y, int cb, int cr) { return y * 81 + cb * 9 + cr; }

    @Test void neutralMixIsAnAllZeroDelta() {
        byte[] d = LutMix.delta(zero());
        assertEquals(LutModel.BYTES, d.length);
        for (byte b : d) assertEquals(0, b);
    }

    @Test void bandsSitWhereTheColoursAreOnTheCameraWheel() {
        assertEquals(139, LutMix.centre(1), 1.0, "orange: the angle the hue-shift test used on the camera");
        double prev = -1;
        for (int b = 0; b < LutMix.BANDS; b++) assertNotEquals(prev, prev = LutMix.centre(b), 0.5);
    }

    @Test void aHueShiftMovesItsBandAndLeavesTheOppositeColourAndGreyAlone() {
        int[] m = zero();
        m[LutMix.index(1, LutMix.HUE)] = -30;                   // orange toward red, as on the camera
        byte[] d = LutMix.delta(m);
        double a = Math.toRadians(LutMix.centre(1));
        int i = (int) Math.round((Math.cos(a) * 100 + 128) / 32), j = (int) Math.round((Math.sin(a) * 100 + 128) / 32);
        assertTrue(d[LutModel.PLANE + node(2, i, j)] != 0 || d[2 * LutModel.PLANE + node(2, i, j)] != 0, "a node on the orange ray moves");
        assertEquals(0, d[LutModel.PLANE + node(2, 4, 4)], "grey stays grey");
        assertEquals(0, d[2 * LutModel.PLANE + node(2, 4, 4)]);
        double o = Math.toRadians(LutMix.centre(1) + 180);
        int oi = (int) Math.round((Math.cos(o) * 100 + 128) / 32), oj = (int) Math.round((Math.sin(o) * 100 + 128) / 32);
        assertEquals(0, d[LutModel.PLANE + node(2, oi, oj)], "the opposite colour is not touched");
        assertEquals(0, d[2 * LutModel.PLANE + node(2, oi, oj)]);
    }

    @Test void saturationScalesChromaAlongTheRay() {
        int[] m = zero();
        for (int b = 0; b < LutMix.BANDS; b++) m[LutMix.index(b, LutMix.SAT)] = LutMix.SAT_MAX;
        byte[] d = LutMix.delta(m);
        int n = node(2, 8, 4);                                   // Cb +128, Cr 0: pure chroma along Cb
        assertTrue(d[LutModel.PLANE + n] > 0, "more chroma pushes the node further out");
        assertEquals(0, d[node(2, 4, 4)], "grey has no chroma to scale");
    }

    @Test void luminanceMovesYOnlyForColouredNodes() {
        int[] m = zero();
        for (int b = 0; b < LutMix.BANDS; b++) m[LutMix.index(b, LutMix.LUM)] = -LutMix.LUM_MAX;
        byte[] d = LutMix.delta(m);
        assertTrue(d[node(2, 8, 4)] < 0, "a coloured node gets darker");
        assertEquals(0, d[node(2, 4, 4)], "grey keeps its Y");
        assertEquals(0, d[LutModel.PLANE + node(2, 8, 4)], "luminance leaves the chroma alone");
    }

    @Test void aTonePointMovesEveryNodeOfItsLevel() {
        int[] m = zero();
        m[LutMix.BANDS * LutMix.PER_BAND + 2] = 10;
        byte[] d = LutMix.delta(m);
        for (int i = 0; i < 9; i++) for (int j = 0; j < 9; j++) {
            assertEquals(30, d[node(2, i, j)], "Y 128 at every Cb/Cr");
            assertEquals(0, d[node(1, i, j)]);
            assertEquals(0, d[node(3, i, j)]);
        }
    }

    @Test void everyDeltaStaysInWhatTheCameraTakes() {
        int[] m = zero();
        Arrays.fill(m, 0, LutMix.BANDS * LutMix.PER_BAND, 1);
        for (int i = 0; i < LutMix.COUNT; i++) m[i] = LutMix.max(i);
        for (byte b : LutMix.delta(m)) assertTrue(b >= LutModel.LO && b <= LutModel.HI, "delta " + b);
        for (int i = 0; i < LutMix.COUNT; i++) m[i] = -LutMix.max(i);
        for (byte b : LutMix.delta(m)) assertTrue(b >= LutModel.LO && b <= LutModel.HI, "delta " + b);
    }

    @Test void eachEntryChipNamesItsBand() {
        assertEquals("RED HUE", LutMix.chipName(0));
        assertEquals("ORANGE SAT", LutMix.chipName(4));
        assertEquals("MAGENTA LUM", LutMix.chipName(23));
        assertEquals("BLACKS", LutMix.chipName(24));
        assertEquals("WHITES", LutMix.chipName(28));
        assertEquals("RED HUE", Params.ROW_NAME[Params.R_MIX0]);
        assertEquals("WHITES", Params.ROW_NAME[Params.R_MIXEND]);
        assertEquals(Params.N, Params.ROW_NAME.length);
    }

    @Test void theFirstEntryOutOfItsRangeIsTheProblem() {
        for (int i = 0; i < LutMix.COUNT; i++) {
            int[] m = zero(); m[i] = LutMix.max(i);
            assertEquals(-1, LutMix.problem(m));
            m[i]++;
            assertEquals(i, LutMix.problem(m));
            m[i] = -m[i];
            assertEquals(i, LutMix.problem(m));
        }
    }

    @Test void theRowsAreTheMixInOrder() {
        int[] rows = new int[Params.N];
        int[] m = zero(); m[0] = 5; m[28] = -3;
        assertNull(Params.putLut(LutLook.ofMix(m), rows), "a mix alone brings no cube");
        assertEquals(5, rows[Params.R_MIX0]);
        assertEquals(-3, rows[Params.R_TONE0 + LutMix.TONE - 1]);
        assertEquals(Params.R_MIXEND, Params.R_TONE0 + LutMix.TONE - 1);
        assertArrayEquals(m, Params.lut(rows, null).mix());
        assertEquals(LutMix.max(0), Params.ROW_MAX[Params.R_MIX0]);
        assertEquals(-LutMix.max(1), Params.ROW_MIN[Params.R_MIX0 + 1]);
    }

    @Test void theMixerChipsAlwaysShow() {
        int[] e = new int[Params.N];
        for (int r = Params.R_MIX0; r <= Params.R_MIXEND; r++) assertTrue(Params.rowVisible(r, e), "every entry shows, with no selector");
        assertEquals(Params.R_TONE0, Params.nextChip(Params.R_SCURVE, +1, e), "the tone points come first, after the profile");
        assertEquals(Params.R_MIX0, Params.nextChip(Params.R_MIXEND, +1, e), "then the colour bands, red first");
        assertEquals(Params.R_MIXEND, Params.nextChip(Params.R_MIX0, -1, e));
        assertEquals(Params.R_TONE0 - 1, Params.nextChip(Params.R_QUAL, -1, e), "the last band closes the strip");
        for (int r = Params.R_MIX0; r <= Params.R_MIXEND; r++) assertFalse(Params.rowDirty(r, e, new int[Params.N], 0), "same as stored: not dirty");
    }

    @Test void aMixerEditIsDirtyUntilKeptAndWritesNoStoreByte() {
        int[] cur = new int[Params.N], e = cur.clone();
        e[Params.R_MIX0] = 5;
        assertTrue(Params.rowDirty(Params.R_MIX0, cur, e, 0), "Apply must show for a mixer-only edit");
        assertTrue(Params.writes(cur, e, 0).isEmpty(), "the LUT is not the store");
    }

    // ---- format 4: the mixer in a recipe file
    private static Recipes.Recipe withMix(int[] mix, IspProfiles.Look look) {
        return new Recipes.Recipe(Recipes.CUSTOM, "Mixed", 1, 0, 0, 0, Params.WB_AUTO, 0, 0, 0, 0, 0, Recipes.DRO_AUTO, 0, look, mix == null ? null : LutLook.ofMix(mix));
    }

    @Test void aRecipeWithAMixerIsWrittenInFormat4AndReadsBack() {
        int[] m = zero(); m[LutMix.index(1, LutMix.HUE)] = -12; m[LutMix.index(5, LutMix.LUM)] = -20; m[LutMix.BANDS * 3 + 4] = 7;
        Recipes.Recipe r = withMix(m, null);
        assertEquals(4, RecipeFormats.writerFor(r).version());
        String file = RecipeFormats.write(r, "ILCE-6000");
        assertTrue(file.contains("format: 4"), file);
        assertTrue(file.contains("mixer-orange-hue: -12"), file);
        assertTrue(file.contains("mixer-blue-luminance: -20"), file);
        assertTrue(file.contains("tone-whites: +7"), file);
        assertFalse(file.contains("mixer-red"), "an entry at 0 is left out");
        CustomRecipes.Parsed p = RecipeFormats.parse(file, "x");
        assertNotNull(p.recipe, p.error);
        assertArrayEquals(m, p.recipe.lut.mix());
        assertEquals("Mixed", p.recipe.name);
    }

    @Test void theProfileSurvivesAlongsideTheMixer() {
        int[] m = zero(); m[0] = 3;
        Recipes.Recipe r = withMix(m, new IspProfiles.Look(IspProfiles.SLOG3, IspProfiles.SGAMUT3));
        CustomRecipes.Parsed p = RecipeFormats.parse(RecipeFormats.write(r, null), "x");
        assertNotNull(p.recipe, p.error);
        assertEquals(r.look, p.recipe.look);
        assertArrayEquals(m, p.recipe.lut.mix());
    }

    @Test void recipesWithoutAMixerStayInTheOlderFormats() {
        assertEquals(2, RecipeFormats.writerFor(withMix(null, null)).version());
        assertEquals(3, RecipeFormats.writerFor(withMix(zero(), new IspProfiles.Look(IspProfiles.SLOG3, IspProfiles.CAMERA))).version(), "an all-0 mix is no mixer");
        assertNull(withMix(zero(), null).lut);
    }

    @Test void aMixerValueOutOfItsRangeSkipsTheFile() {
        int[] m = zero(); m[0] = 5;
        String file = RecipeFormats.write(withMix(m, null), null).replace("mixer-red-hue: +5", "mixer-red-hue: +31");
        CustomRecipes.Parsed p = RecipeFormats.parse(file, "x");
        assertNull(p.recipe);
        assertNotNull(p.error);
    }

    @Test void aBuildThatKnowsOnlyFormat3SkipsAFormat4File() {
        int[] m = zero(); m[0] = 5;
        RecipeFormat[] old = { RecipeFormats.ALL[0], RecipeFormats.ALL[1], RecipeFormats.ALL[2] };
        assertNull(RecipeFormats.parse(RecipeFormats.write(withMix(m, null), null), "x", old).recipe);
    }

    @Test void theKeysAreStudiosNames() {
        assertEquals("mixer-red-hue", LutMix.key(0));
        assertEquals("mixer-magenta-luminance", LutMix.key(23));
        assertEquals("tone-blacks", LutMix.key(24));
        assertEquals("tone-midtones", LutMix.key(26));
        assertEquals("tone-whites", LutMix.key(28));
    }

    @Test void theMixerIsStagedWithItsRecipeAndResetByOneWithout() {
        int[] m = zero(); m[2] = 9;
        int[] rows = new int[Params.N];
        Params.stage(withMix(m, null), rows);
        assertArrayEquals(m, Params.lut(rows, null).mix());
        Params.stage(withMix(null, null), rows);
        assertArrayEquals(zero(), Params.lut(rows, null).mix());
        assertFalse(Params.differsFromRecipe(withMix(null, null), rows, null));
        rows[Params.R_MIX0 + 1] = 4;
        assertTrue(Params.differsFromRecipe(withMix(null, null), rows, null), "a staged mixer is an edit");
        assertEquals(Params.lut(rows, null), CustomRecipes.recipe("x", rows, null).lut, "and it is kept in a recipe made from the rows");
    }

    @Test void aLinkCannotCarryAMixerYet() {
        int[] m = zero(); m[0] = 5;
        assertNull(RecipeShare.encode(withMix(m, null)));
        assertNotNull(RecipeShare.encode(withMix(null, null)));
    }
}
