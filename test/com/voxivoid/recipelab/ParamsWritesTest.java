package com.voxivoid.recipelab;

import static com.voxivoid.recipelab.Fixtures.*;
import static com.voxivoid.recipelab.Params.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Which bytes ENTER writes, and that reading them back gives the recipe that was stored. */
class ParamsWritesTest {

    private static List<Write> writesFromFactory(String recipe, int baseQuality) {
        int[] cur = factoryRows();
        int[] edit = staged(Fixtures.recipe(recipe), cur, baseQuality);
        return writes(cur, edit, storedSub(factoryStore(), edit));
    }

    @Test void nothingToWriteWhenTheStagedValuesAreTheStoredOnes() {
        int[] cur = factoryRows();
        assertEquals(0, dirtyRows(cur, null, cur.clone(), null, 0));
        assertTrue(writes(cur, cur.clone(), 0).isEmpty());
        // the Factory recipe on a factory camera is the same thing
        assertTrue(writesFromFactory("FACTORY (ST)", Q_FINE).isEmpty());
    }

    @Test void portra400FromFactory() {
        assertEquals(Arrays.asList(
                w(ID_STYLE, Recipes.PORTRAIT),
                w(ID_SAT, -1), w(ID_CON, -1),
                w(ID_WB_AB, 3), w(ID_WB_AB_AWB, 3),
                w(ID_WB_GM, -1), w(ID_WB_GM_AWB, -1),   // G1 goes in magenta-positive
                w(ID_EV, 2), w(ID_EV2, 2)),            // exposure bias and its companion copy
                writesFromFactory("Kodak Portra 400", Q_FINE));
    }

    @Test void velviaLeavesThePictureProfileAlone() {
        assertEquals(Arrays.asList(w(ID_STYLE, Recipes.VIVID), w(ID_SAT, 3), w(ID_CON, 2)),
                writesFromFactory("Velvia", Q_FINE));
    }

    @Test void anyRecipeSwitchesOffAPictureProfileLeftOn() {
        // older matrix recipes stored PP3; on bodies with a Picture Profile menu it overrides Creative Style (#38)
        int[] cur = factoryRows(); cur[R_PP] = 1;
        int[] edit = staged(Fixtures.recipe("FACTORY (ST)"), cur, Q_FINE);
        assertEquals(Arrays.asList(w(ID_PP_NO, 0)), writes(cur, edit, 0));
    }

    @Test void eternaWritesBothDroBytes() {
        assertEquals(Arrays.asList(w(ID_STYLE, Recipes.NEUTRAL), w(ID_SAT, -3), w(ID_CON, -2), w(ID_SHARP, -1),
                w(ID_EV, -1), w(ID_EV2, -1), w(ID_DRO, 4), w(ID_DRO_LVL, 4)),
                writesFromFactory("Eterna", Q_FINE));
    }

    @Test void droOffIsZeroWithLevelOne() {
        int[] cur = factoryRows(), edit = cur.clone();
        edit[R_DRO] = Recipes.DRO_OFF;
        assertEquals(Arrays.asList(w(ID_DRO, 0), w(ID_DRO_LVL, 1)), writes(cur, edit, 0));
    }

    @Test void switchingToKelvinWritesTheColourTemperaturePairEvenWhenFineTuneIsUnchanged() {
        // Acros +R: mono, HC Mono effect, 2500K, no fine tune -- the K pair must still be written or the camera applies stale AWB values
        assertEquals(Arrays.asList(
                w(ID_STYLE, Recipes.MONO),
                w(ID_PE, Recipes.PE_HCMONO),
                w(ID_WB_MODE, WB_KELVIN), w(ID_WB_TEMP, 25),
                w(ID_WB_AB, 0), w(ID_WB_AB_K, 0),
                w(ID_WB_GM, 0), w(ID_WB_GM_K, 0)),
                writesFromFactory("Acros +R (red filter)", Q_FINE));
    }

    @Test void anEffectOverARawBaseAlsoSwitchesTheCameraToJpegFine() {
        List<Write> ws = writesFromFactory("Acros +R (red filter)", Q_RAW);
        // cur says JPEG Fine (factoryRows), the staged quality is JPEG Fine too -- no quality write
        assertFalse(ws.contains(w(ID_QFMT, 0)));

        int[] cur = factoryRows(); cur[R_QUAL] = Q_RAW;
        int[] edit = staged(Fixtures.recipe("Acros +R (red filter)"), cur, Q_RAW);
        assertEquals(Q_FINE, edit[R_QUAL]);
        ws = writes(cur, edit, 0);
        assertEquals(Arrays.asList(w(ID_QFMT, 0), w(ID_QFMT2, 0), w(ID_QJPG, 1), w(ID_QJPG2, 1)), ws.subList(ws.size() - 4, ws.size()),
                "the quality pair and its mirrors come last");
    }

    @Test void qualityCountsAsOneValueHoweverManyBytesItTakes() {
        int[] cur = factoryRows(), edit = cur.clone();
        edit[R_QUAL] = Q_RAWJPG;
        assertEquals(1, dirtyRows(cur, null, edit, null, 0));
        assertEquals(Arrays.asList(w(ID_QFMT, 2), w(ID_QFMT2, 2), w(ID_QJPG, 1), w(ID_QJPG2, 1)), writes(cur, edit, 0));
    }

    @Test void theSubParameterGoesToTheStagedEffectsSlot() {
        int[] cur = factoryRows();
        int[] edit = staged(Fixtures.recipe("Sony SH (soft high-key)"), cur, Q_FINE); edit[R_SUB] = 2;   // green tint; no recipe ships a non-zero sub today
        List<Write> ws = writes(cur, edit, 0);
        assertTrue(ws.contains(w(0x010709d8, 2)), "green tint of Soft High-key: " + ws);
        assertTrue(ws.contains(w(ID_PE, Recipes.PE_HIGHKEY)));
    }

    @Test void subIsOnlyDirtyAgainstTheByteInThatSlot() {
        int[] cur = factoryRows(), edit = cur.clone();
        edit[R_PE] = Recipes.PE_HIGHKEY; edit[R_SUB] = 0;
        assertFalse(rowDirty(R_SUB, cur, edit, 0), "blue tint already stored");
        assertTrue(rowDirty(R_SUB, cur, edit, 1), "pink stored, blue staged");
        edit[R_PE] = Recipes.PE_RETRO; edit[R_SUB] = 1;
        assertFalse(rowDirty(R_SUB, cur, edit, 0), "Retro has no sub-parameter, so SUB never needs writing");
        assertFalse(writes(cur, edit, 0).contains(w(0, 1)));
    }

    @Test void fineTuneIsRewrittenWhenTheWhiteBalanceModeChanges() {
        int[] cur = factoryRows(), edit = cur.clone();
        edit[R_WBMODE] = WB_KELVIN; edit[R_KELVIN] = 40;
        assertTrue(rowDirty(R_AB, cur, edit, 0));
        assertTrue(rowDirty(R_GM, cur, edit, 0));
        assertEquals(Arrays.asList(w(ID_WB_MODE, 14), w(ID_WB_TEMP, 40), w(ID_WB_AB, 0), w(ID_WB_AB_K, 0), w(ID_WB_GM, 0), w(ID_WB_GM_K, 0)), writes(cur, edit, 0));
    }

    @Test void theRecipeRowNeverWrites() {
        int[] cur = factoryRows(), edit = cur.clone();
        edit[R_RECIPE] = 5;
        assertFalse(rowDirty(R_RECIPE, cur, edit, 0));
        assertTrue(writes(cur, edit, 0).isEmpty());
    }

    @Test void stagingLeavesWhiteBalanceAloneWhenTheRecipeSaysSo() {
        int[] edit = factoryRows();
        edit[R_WBMODE] = WB_KELVIN; edit[R_KELVIN] = 32;
        Params.stage(new Recipes.Recipe(0, "wb as is", Recipes.VIVID, 1, 0, 0, 0, 0, 0, 0), edit);
        assertEquals(WB_KELVIN, edit[R_WBMODE]);
        assertEquals(32, edit[R_KELVIN]);
        assertEquals(Recipes.VIVID, edit[R_STYLE]);
    }

    @Test void stagingAKelvinRecipeConvertsToHundreds() {
        int[] edit = factoryRows();
        Params.stage(Fixtures.recipe("Acros +Ye (yellow filter)"), edit);
        assertEquals(WB_KELVIN, edit[R_WBMODE]);
        assertEquals(40, edit[R_KELVIN]);
    }

    /** Store every recipe over a factory camera, read the store back: it must say what was staged. */
    @Test void everyRecipeReadsBackAsItWasStored() {
        for (int base : new int[] { Q_RAW, Q_RAWJPG, Q_FINE, Q_STD }) {
            for (Recipes.Recipe r : Recipes.ALL) {
                Map<Integer, Integer> store = factoryStore();
                int[] cur = load(store);
                assertArrayEquals(factoryRows(), cur, "the factory store decodes to the factory rows");
                cur[R_QUAL] = base;           // a camera set to this quality
                int[] edit = staged(r, cur, base);
                apply(store, writes(cur, edit, storedSub(store, edit))); storeLook(store, edit);
                store.put(ID_QFMT, Q_FMT_CODE[edit[R_QUAL]]); store.put(ID_QJPG, Q_JPG_CODE[edit[R_QUAL]]);   // when quality was not dirty the store already held it
                assertArrayEquals(edit, load(store), r.name + " over " + Q_LABEL[base] + ": what was stored is not what reads back");
            }
        }
    }

    /** Scroll through the whole table storing each recipe on top of the previous one, then back to factory. */
    @Test void storingRecipesOnTopOfEachOtherNeverLeavesAStaleByteBehind() {
        Map<Integer, Integer> store = factoryStore();
        int[] path = new int[Recipes.ALL.length + 1];
        for (int i = 0; i < Recipes.ALL.length; i++) path[i] = i;
        path[Recipes.ALL.length] = 0;
        for (int i : path) {
            int[] cur = load(store);
            int[] edit = staged(Recipes.ALL[i], cur, Q_FINE);
            apply(store, writes(cur, edit, storedSub(store, edit))); storeLook(store, edit);
            int[] back = load(store);
            assertArrayEquals(edit, back, Recipes.ALL[i].name + " after " + (i > 0 ? Recipes.ALL[i - 1].name : "factory"));
            // and a second ENTER has nothing left to do
            assertEquals(0, dirtyRows(back, null, edit, null, storedSub(store, edit)), Recipes.ALL[i].name + " still dirty after storing");
        }
        // back at the factory look -- except the colour temperature on the dial, which an AWB recipe leaves as the
        // last kelvin recipe set it (Classic Cinema, 6000K); the Factory recipe says "auto", not "5500K"
        int[] expected = factoryRows(); expected[R_KELVIN] = 60;
        assertArrayEquals(expected, load(store), "back at the factory look");
    }

    @Test void aWriteIsItsSlotAndItsValue() {
        assertEquals(new Write(0x01070175, 1), new Write(0x01070175, 1));
        assertEquals(new Write(0x01070175, 1).hashCode(), new Write(0x01070175, 1).hashCode());
        assertNotEquals(new Write(0x01070175, 1), new Write(0x01070175, 2));
        assertNotEquals(new Write(0x01070175, 1), new Write(0x01070187, 1));
        assertNotEquals(new Write(0x01070175, 1), "01070175=1");
        assertEquals(1, new HashSet<Write>(Arrays.asList(new Write(0x01070175, 1), new Write(0x01070175, 1))).size());
    }

    // ------------------------------------------------------------ NEX-5T: an adjustment per style (issue #174)

    @Test void theStyleSlotsAreTheOnesTheNex5tMenuDiffsShowed() {
        // Standard: contrast +3, saturation -2, sharpness +1 landed in 0735, 0742, 074f
        assertEquals(0x01070735, styleAdjSlot(R_CON, Recipes.STD));
        assertEquals(0x01070742, styleAdjSlot(R_SAT, Recipes.STD));
        assertEquals(0x0107074f, styleAdjSlot(R_SHARP, Recipes.STD));
        // Sunset: 073c, 0749, 0756
        assertEquals(0x0107073c, styleAdjSlot(R_CON, Recipes.SUNSET));
        assertEquals(0x01070749, styleAdjSlot(R_SAT, Recipes.SUNSET));
        assertEquals(0x01070756, styleAdjSlot(R_SHARP, Recipes.SUNSET));
        // contrast of the other four
        assertEquals(0x01070736, styleAdjSlot(R_CON, Recipes.VIVID));
        assertEquals(0x0107073a, styleAdjSlot(R_CON, Recipes.PORTRAIT));
        assertEquals(0x0107073b, styleAdjSlot(R_CON, Recipes.LANDSCAPE));
        assertEquals(0x0107073d, styleAdjSlot(R_CON, Recipes.MONO));
    }

    @Test void everyStyleTheNex6FirmwareListsHasItsOwnPosition() {
        // order of the NEX-5R/5T/6 firmware table: menu order, then B&W and Sepia
        int[] styles = {Recipes.STD, Recipes.VIVID, Recipes.NEUTRAL, Recipes.CLEAR, Recipes.DEEP, Recipes.LIGHT,
                Recipes.PORTRAIT, Recipes.LANDSCAPE, Recipes.SUNSET, Recipes.NIGHT, Recipes.AUTUMN, Recipes.MONO, Recipes.SEPIA};
        int[] pos = {0, 1, 9, 10, 11, 12, 5, 6, 7, 2, 3, 8, 4};
        for (int i = 0; i < styles.length; i++)
            assertEquals(ID_STYLE_ADJ + pos[i], styleAdjSlot(R_CON, styles[i]), "style " + styles[i]);
    }

    @Test void monochromeStylesHaveNoSaturationSlot() {
        assertEquals(0, styleAdjSlot(R_SAT, Recipes.MONO));
        assertEquals(0, styleAdjSlot(R_SAT, Recipes.SEPIA));
        assertEquals(0x01070757, styleAdjSlot(R_SHARP, Recipes.MONO));
        assertEquals(0x01070739, styleAdjSlot(R_CON, Recipes.SEPIA));
    }

    @Test void aStyleWithNoPositionHasNoSlotAndNeitherDoesAnotherRow() {
        assertEquals(0, styleAdjSlot(R_CON, 99));
        assertEquals(0, styleAdjSlot(R_EV, Recipes.STD));
    }

    @Test void onlyTheThreeNexBodiesKeepTheirAdjustmentsPerStyle() {
        assertTrue(perStyleAdjust("NEX-5R"));
        assertTrue(perStyleAdjust("NEX-5T"));
        assertTrue(perStyleAdjust("NEX-6"));
        assertFalse(perStyleAdjust("ILCE-6000"));
        assertFalse(perStyleAdjust("ILCE-5000"));
        assertFalse(perStyleAdjust("DSC-HX60"));
        assertFalse(perStyleAdjust(null));
    }

    @Test void onANex5tTheAdjustmentsGoToTheStylesOwnSlots() {
        int[] cur = factoryRows();
        int[] edit = staged(Fixtures.recipe("Velvia"), cur, Q_FINE);
        // the style moved, so all three go in, sharpness too: Vivid holds values of its own
        assertEquals(Arrays.asList(w(ID_STYLE, Recipes.VIVID),
                w(styleAdjSlot(R_SAT, Recipes.VIVID), 3), w(styleAdjSlot(R_CON, Recipes.VIVID), 2), w(styleAdjSlot(R_SHARP, Recipes.VIVID), 0)),
                writes(cur, edit, 0, true));
    }

    @Test void onANex5tTheSameStyleWritesOnlyTheAdjustmentThatChanged() {
        int[] cur = factoryRows(), edit = cur.clone();
        edit[R_CON] = cur[R_CON] + 1;
        assertEquals(Arrays.asList(w(styleAdjSlot(R_CON, cur[R_STYLE]), edit[R_CON])), writes(cur, edit, 0, true));
    }

    @Test void onAPerStyleBodyAStyleWithNoMappedSlotKeepsTheSharedOnes() {
        int[] cur = factoryRows(), edit = cur.clone();
        edit[R_STYLE] = 99; edit[R_SAT] = -1;
        assertEquals(Arrays.asList(w(ID_STYLE, 99), w(ID_SAT, -1)), writes(cur, edit, 0, true));
    }

    @Test void aPerStyleSlotIsNamedForItsRow() {
        assertEquals(rowName(R_SHARP), slotName(styleAdjSlot(R_SHARP, Recipes.SUNSET)));
        assertEquals(-1, styleAdjRowOf(ID_STYLE_ADJ + 3 * STYLE_ADJ_RUN));
    }
}
