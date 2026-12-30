package com.voxivoid.recipelab;

import static com.voxivoid.recipelab.Params.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The tabs of the recipe's settings: which value the cursor is on, what every key does there, and what is marked and drawn. */
class EditPageTest {
    private static final LutLook.Cube CUBE = new LutLook.Cube(new byte[LutModel.BYTES], "Teal");
    private final EditPage p = new EditPage();
    private int[] e;
    private LutLook.Cube cube;

    @BeforeEach void neutral() { e = Fixtures.factoryRows(); Params.putLut(null, e); cube = null; }

    private int press(int... keys) { int r = -1; for (int k : keys) r = p.key(k, e, cube, Q_FINE); return r; }
    private void open(int tab) { p.home(); while (p.tab() != tab) press(Keys.K_RIGHT); }
    private int row() { return p.rows(e)[p.item(e)]; }
    private void at(int row) { assertEquals(EditPage.ON_VALUE, p.on()); assertEquals(ROW_NAME[row], ROW_NAME[row()]); }

    // ------------------------------------------------------------ the tabs
    @Test void theTabsAreStudiosThenQuality() {
        String[] want = { "Style", "Light", "Color", "Grading", "Mixer", "Profile", "Quality" };
        int[] t = EditPage.tabs(null);
        assertEquals(want.length, t.length);
        for (int i = 0; i < t.length; i++) assertEquals(want[i], EditPage.tabName(t[i]));
        assertEquals(EditPage.TABS, EditPage.tabs(CUBE).length);
        assertEquals("LUT", EditPage.tabName(EditPage.tabs(CUBE)[5]));
    }

    @Test void leftRightAndTheWheelWalkTheTabsAndWrap() {
        for (int[] keys : new int[][] { { Keys.K_RIGHT, Keys.K_LEFT }, { Keys.K_WHEEL_CW, Keys.K_WHEEL_CCW }, { Keys.K_DIAL_CW, Keys.K_DIAL_CCW } }) {
            int[] was = e.clone();
            for (int t : EditPage.tabs(cube)) { assertEquals(t, p.tab()); assertEquals(EditPage.MOVED, press(keys[0])); }
            assertEquals(EditPage.STYLE, p.tab());
            press(keys[1]); assertEquals(EditPage.QUALITY, p.tab());
            press(keys[0]);
            assertEquals(EditPage.ON_TAB, p.on()); assertArrayEquals(was, e);
        }
    }

    @Test void theLutTabGoesWithItsRecipe() {
        cube = CUBE; open(EditPage.LUT); press(Keys.K_ENTER);
        at(R_STRENGTH);
        p.settle(null);
        assertEquals(EditPage.STYLE, p.tab()); assertEquals(EditPage.ON_TAB, p.on());
        for (int i = 0; i < 20; i++) { p.key(Keys.K_RIGHT, e, null, Q_FINE); assertNotEquals(EditPage.LUT, p.tab()); }
    }

    @Test void onTheTabThePanelKeepsItsKeys() {
        for (int k : new int[] { Keys.K_UP, Keys.K_MENU, Keys.K_SK1, Keys.K_FN, Keys.K_DELETE, Keys.K_SK2, Keys.K_S1, Keys.K_S2 }) assertEquals(EditPage.PASS, press(k), Keys.name(k));
        assertEquals(EditPage.BELOW, press(Keys.K_DOWN));
        assertEquals(EditPage.ON_TAB, p.on());
    }

    // ------------------------------------------------------------ the values
    @Test void everyRowIsOnOneTabAndOnlyOnce() {
        Set<Integer> seen = new HashSet<Integer>();
        cube = CUBE;
        e[R_WBMODE] = WB_KELVIN; e[R_GAMMA] = IspProfiles.SLOG3; e[R_BGAMMA] = 1; e[R_KNEE] = 90;
        for (int pe : new int[] { 0, Recipes.PE_TOY }) {
            e[R_PE] = pe;
            for (int t : EditPage.tabs(cube)) {
                if (pe != 0 && t != EditPage.STYLE) continue;
                open(t);
                for (int g = 0; g < Math.max(1, p.groups()); g++) {
                    p.home(); press(Keys.K_ENTER);
                    if (p.groups() > 0) { assertEquals(EditPage.ON_GROUP, p.on()); if (g > 0) press(Keys.K_RIGHT); assertEquals(g, p.group()); }
                    if (p.groups() > 0) press(Keys.K_ENTER);
                    int n = p.rows(e).length, first = p.item(e);
                    for (int i = 0; i < n; i++) {
                        assertEquals(EditPage.ON_VALUE, p.on()); assertEquals((first + n - i) % n, p.item(e));
                        assertTrue(seen.add(row()) || row() == R_LOOK, ROW_NAME[row()] + " twice");
                        press(Keys.K_UP);
                    }
                    assertEquals(EditPage.ON_VALUE, p.on()); assertEquals(first, p.item(e), "up goes round the values");
                }
            }
        }
        for (int r = 1; r < N; r++) assertEquals(r != R_PP, seen.contains(r), ROW_NAME[r]);
    }

    @Test void styleShowsAStyleOrAnEffect() {
        open(EditPage.STYLE);
        assertArrayEquals(new int[] { R_LOOK, R_STYLE, R_SAT, R_CON, R_SHARP }, p.rows(e));
        e[R_PE] = Recipes.PE_TOY; assertArrayEquals(new int[] { R_LOOK, R_PE, R_SUB }, p.rows(e));
        e[R_PE] = Recipes.PE_RETRO; assertArrayEquals(new int[] { R_LOOK, R_PE }, p.rows(e));
    }

    @Test void centreGoesInToTheValuePickedLastAndBackOut() {
        press(Keys.K_ENTER); at(R_LOOK);
        press(Keys.K_DOWN, Keys.K_DOWN); at(R_SAT);
        assertEquals(EditPage.MOVED, press(Keys.K_ENTER)); assertEquals(EditPage.ON_TAB, p.on());
        press(Keys.K_ENTER); at(R_SAT);
        press(Keys.K_MENU); assertEquals(EditPage.ON_TAB, p.on());
        press(Keys.K_RIGHT, Keys.K_LEFT, Keys.K_ENTER); at(R_SAT);
        for (int k : new int[] { Keys.K_MENU, Keys.K_SK1 }) { assertEquals(EditPage.MOVED, press(k)); assertEquals(EditPage.ON_TAB, p.on()); press(Keys.K_ENTER); }
        press(Keys.K_DOWN, Keys.K_DOWN); at(R_SHARP);
        press(Keys.K_DOWN); at(R_LOOK);
        press(Keys.K_UP); at(R_SHARP);
        open(EditPage.QUALITY); press(Keys.K_ENTER);
        assertEquals(EditPage.NOTHING, press(Keys.K_UP)); assertEquals(EditPage.NOTHING, press(Keys.K_DOWN)); at(R_QUAL);
    }

    @Test void everyWheelAndDialAndLeftRightChangeTheValueAndNothingElse() {
        int[] up = { Keys.K_WHEEL_CW, Keys.K_DIAL_CW, Keys.K_DIAL2_CW, Keys.K_DIAL3_CW, Keys.K_RIGHT }, down = { Keys.K_WHEEL_CCW, Keys.K_DIAL_CCW, Keys.K_DIAL2_CCW, Keys.K_DIAL3_CCW, Keys.K_LEFT };
        open(EditPage.LIGHT); press(Keys.K_ENTER); at(R_EV);
        for (int i = 0; i < up.length; i++) {
            int[] want = e.clone();
            want[R_EV]++;
            assertEquals(EditPage.CHANGED, press(up[i])); assertArrayEquals(want, e);
            want[R_EV]--;
            assertEquals(EditPage.CHANGED, press(down[i])); assertArrayEquals(want, e);
        }
        at(R_EV);
        e[R_EV] = ROW_MAX[R_EV];
        assertEquals(EditPage.NOTHING, press(Keys.K_WHEEL_CW), "no redraw for a turn against the stop");
    }

    @Test void aValueThatGoesAwayLeavesTheCursorOnAnother() {
        press(Keys.K_ENTER); at(R_LOOK);
        press(Keys.K_RIGHT); at(R_LOOK); assertNotEquals(0, e[R_PE]);
        press(Keys.K_DOWN, Keys.K_DELETE);
        assertEquals(0, e[R_PE], "an effect's default is none"); at(R_LOOK);
        open(EditPage.PROFILE); press(Keys.K_ENTER, Keys.K_RIGHT, Keys.K_DOWN); at(R_GAMUT);
        e[R_GAMMA] = IspProfiles.OFF; at(R_GAMMA);
    }

    @Test void pickingTheQualityIsToldApart() {
        open(EditPage.QUALITY); press(Keys.K_ENTER); at(R_QUAL);
        assertEquals(EditPage.QUALITY_PICKED, press(Keys.K_RIGHT));
    }

    @Test void trashPutsOneValueAtItsDefault() {
        int[] neutral = e.clone();
        e[R_WBMODE] = WB_KELVIN; e[R_KELVIN] = 70; e[R_AB] = 3; e[R_GM] = -2; e[R_EV] = 4; e[R_SAT] = 1; e[R_STYLE] = Recipes.VIVID; e[R_TONE0 + 4] = 9; e[R_DRO] = 3; e[R_QUAL] = Q_STD;
        for (int t : new int[] { EditPage.STYLE, EditPage.LIGHT, EditPage.COLOR, EditPage.QUALITY }) {
            open(t); press(Keys.K_ENTER);
            Set<Integer> done = new HashSet<Integer>();
            while (done.add(row())) {
                int r = row(), was = e[r];
                int did = press(Keys.K_DELETE);
                assertEquals(was != e[r] ? EditPage.CHANGED : EditPage.NOTHING, did, ROW_NAME[r]);
                assertEquals(r == R_QUAL ? Q_FINE : Params.def(r), e[r], ROW_NAME[r]);
                assertEquals(EditPage.NOTHING, press(Keys.K_SK2), "already there");
                press(Keys.K_UP);
            }
        }
        neutral[R_KELVIN] = e[R_KELVIN]; neutral[R_QUAL] = Q_FINE;
        assertArrayEquals(neutral, e);
        open(EditPage.PROFILE); press(Keys.K_ENTER, Keys.K_RIGHT); assertEquals(IspProfiles.SGAMUT3, e[R_GAMUT]);
        press(Keys.K_DELETE); assertEquals(IspProfiles.OFF, e[R_GAMMA]); assertEquals(IspProfiles.CAMERA, e[R_GAMUT], "its colour mode goes with it");
        press(Keys.K_RIGHT, Keys.K_DOWN, Keys.K_RIGHT, Keys.K_DELETE); assertEquals(IspProfiles.SGAMUT3, e[R_GAMUT], "a colour mode's default is its curve's");
    }

    @Test void theQualitysDefaultUnderAnEffectIsAJpeg() {
        e[R_PE] = Recipes.PE_TOY; e[R_QUAL] = Q_STD;
        Params.reset(e, R_QUAL, Q_RAWJPG); assertEquals(Q_FINE, e[R_QUAL]);
        e[R_PE] = 0; Params.reset(e, R_QUAL, Q_RAWJPG); assertEquals(Q_RAWJPG, e[R_QUAL]);
    }

    @Test void offTheTabTheShutterWorksAndNoOtherKeyGetsOut() {
        for (int t : new int[] { EditPage.STYLE, EditPage.MIXER }) {
            open(t); press(Keys.K_ENTER);
            for (int n = 0; n < (t == EditPage.MIXER ? 2 : 1); n++, press(Keys.K_ENTER)) {
                assertNotEquals(EditPage.ON_TAB, p.on());
                for (int k : new int[] { Keys.K_S1, Keys.K_S2, Keys.K_MOVIE, Keys.K_ZOOM_T }) assertEquals(EditPage.PASS, press(k), Keys.name(k));
                for (int k : new int[] { Keys.K_FN, Keys.K_PLAY, Keys.K_AEL, Keys.K_C1, Keys.K_DISP }) assertEquals(EditPage.NOTHING, press(k), Keys.name(k));
            }
        }
    }

    @Test void aLongTabScrollsWithThePickedValueInView() {
        e[R_GAMMA] = IspProfiles.SLOG3; e[R_BGAMMA] = 1; e[R_KNEE] = 90;
        for (int t : EditPage.tabs(null)) {
            open(t); press(Keys.K_ENTER); if (p.groups() > 0) press(Keys.K_ENTER);
            int n = p.rows(e).length;
            for (int i = 0; i < 2 * n; i++, press(Keys.K_UP)) {
                int first = p.first(e);
                assertTrue(first >= 0 && first <= Math.max(0, n - EditPage.SHOWN));
                assertTrue(p.item(e) >= first && p.item(e) < first + EditPage.SHOWN);
            }
        }
    }

    // ------------------------------------------------------------ Mixer and Grading: a line of colours or ranges between
    @Test void centreGoesFromTheMixerTabToTheColoursAndTheirValuesAndUpDownDoNot() {
        open(EditPage.MIXER);
        press(Keys.K_ENTER); assertEquals(EditPage.ON_GROUP, p.on());
        press(Keys.K_RIGHT); assertEquals(1, p.group());
        for (int k : new int[] { Keys.K_UP, Keys.K_DOWN }) { assertEquals(EditPage.NOTHING, press(k)); assertEquals(EditPage.ON_GROUP, p.on()); }
        press(Keys.K_ENTER); at(R_MIX0 + 3);
        press(Keys.K_UP); at(R_MIX0 + 3 + 2);
        press(Keys.K_UP); assertEquals("ORANGE SAT", ROW_NAME[row()]);
        press(Keys.K_ENTER); assertEquals(EditPage.ON_GROUP, p.on(), "centre on a value goes back to its colour");
        press(Keys.K_RIGHT, Keys.K_ENTER); assertEquals("YELLOW SAT", ROW_NAME[row()], "the value picked stays from colour to colour");
        press(Keys.K_MENU); assertEquals(EditPage.ON_GROUP, p.on(), "MENU goes back one step");
        press(Keys.K_MENU); assertEquals(EditPage.ON_TAB, p.on());
        press(Keys.K_ENTER, Keys.K_LEFT, Keys.K_LEFT, Keys.K_LEFT); assertEquals(LutMix.BANDS - 1, p.group(), "left from red goes to magenta");
    }

    @Test void theWheelOnAColourTakesTheCursorToTheValueItChanges() {
        open(EditPage.MIXER); press(Keys.K_ENTER, Keys.K_RIGHT);
        assertEquals(EditPage.CHANGED, press(Keys.K_WHEEL_CW));
        assertEquals(EditPage.ON_VALUE, p.on()); assertEquals(1, p.group()); assertEquals(1, e[row()]);
        press(Keys.K_ENTER);
        e[row()] = LutMix.HUE_MAX;
        assertEquals(EditPage.MOVED, press(Keys.K_WHEEL_CW), "against the stop the cursor still moves, and must be drawn");
        at(row());
    }

    @Test void trashOnAColourChangesNothing() {
        e[R_MIX0] = 7; open(EditPage.MIXER); press(Keys.K_ENTER);
        assertEquals(EditPage.NOTHING, press(Keys.K_DELETE)); assertEquals(7, e[R_MIX0]);
        press(Keys.K_ENTER, Keys.K_DELETE); assertEquals(0, e[R_MIX0]);
    }

    @Test void theBlendingGroupHasItsOwnTwoValues() {
        open(EditPage.GRADING); press(Keys.K_ENTER, Keys.K_ENTER, Keys.K_UP); assertEquals("SHADOWS LUM", ROW_NAME[row()]);
        press(Keys.K_ENTER, Keys.K_LEFT); assertEquals(EditPage.GROUP_BLEND, p.group());
        press(Keys.K_ENTER, Keys.K_DOWN); at(R_GRADEEND);
        press(Keys.K_UP, Keys.K_RIGHT); assertEquals(LutGrade.BLENDING_DEFAULT + LUT_STEP, e[R_GRADE0 + LutGrade.BLENDING]);
        press(Keys.K_DELETE); assertEquals(LutGrade.BLENDING_DEFAULT, e[R_GRADE0 + LutGrade.BLENDING], "blending's default is 50, not 0");
        press(Keys.K_ENTER, Keys.K_LEFT, Keys.K_ENTER); assertEquals("GLOBAL LUM", ROW_NAME[row()], "it does not move the ranges' value");
    }

    @Test void theGradesHueGoesRoundAndTheRestStop() {
        open(EditPage.GRADING); press(Keys.K_ENTER);
        assertEquals(EditPage.CHANGED, press(Keys.K_WHEEL_CCW)); assertEquals(355, e[R_GRADE0]);
        assertEquals(EditPage.CHANGED, press(Keys.K_WHEEL_CW)); assertEquals(0, e[R_GRADE0]);
        press(Keys.K_DOWN);
        assertEquals(EditPage.NOTHING, press(Keys.K_WHEEL_CCW)); assertEquals(EditPage.CHANGED, press(Keys.K_WHEEL_CW)); assertEquals(LUT_STEP, e[R_GRADE0 + 1]);
    }

    // ------------------------------------------------------------ what it shows
    @Test void theNamesAreStudios() {
        for (int g = 0; g < LutMix.BANDS; g++) { open(EditPage.MIXER); assertEquals(LutMix.BAND[g], p.groupName(g)); }
        open(EditPage.GRADING);
        for (int g = 0; g < LutGrade.RANGES; g++) assertEquals(LutGrade.RANGE[g], p.groupName(g));
        for (int i = 0; i < LutMix.TONE; i++) assertEquals(LutMix.TONE_NAME[i], EditPage.name(R_TONE0 + i));
        String[] prop = { "Hue", "Saturation", "Luminance" };
        for (int r = R_MIX0; r < R_TONE0; r++) assertEquals(prop[(r - R_MIX0) % 3], EditPage.name(r));
        for (int r = R_GRADE0; r < R_GRADE0 + 12; r++) assertEquals(prop[(r - R_GRADE0) % 3], EditPage.name(r));
        assertEquals("Blending", EditPage.name(R_GRADEEND - 1)); assertEquals("Balance", EditPage.name(R_GRADEEND));
        assertEquals("Creative Style", EditPage.name(R_STYLE)); assertEquals("Colour temperature", EditPage.name(R_KELVIN)); assertEquals("Strength", EditPage.name(R_STRENGTH));
    }

    @Test void theLegendFollowsTheCursor() {
        open(EditPage.STYLE);
        assertEquals(Keys.H_TABS, p.legend(false)); assertEquals(Keys.H_TABS_EDITED, p.legend(true));
        press(Keys.K_ENTER); assertEquals(Keys.H_VALUE, p.legend(true));
        open(EditPage.MIXER); press(Keys.K_ENTER); assertEquals(Keys.H_MIXER, p.legend(false)); press(Keys.K_ENTER); assertEquals(Keys.H_MIXER_VALUE, p.legend(false));
        open(EditPage.GRADING); press(Keys.K_ENTER); assertEquals(Keys.H_GRADING, p.legend(false)); press(Keys.K_ENTER); assertEquals(Keys.H_GRADING_VALUE, p.legend(false));
    }

    @Test void aTabIsMarkedForItsOwnSettingsOnly() {
        for (int t = 0; t < EditPage.TABS; t++) assertFalse(EditPage.changed(t, e, null), EditPage.tabName(t) + " on the factory look");
        int[][] rows = { { R_STYLE, Recipes.VIVID }, { R_SAT, 1 }, { R_PE, 1 }, { R_EV, 1 }, { R_DRO, Recipes.DRO_OFF }, { R_TONE0, 1 }, { R_MIXEND, 1 }, { R_WBMODE, WB_KELVIN }, { R_AB, 1 }, { R_GM, -1 },
                { R_GRADE0, 5 }, { R_GRADEEND, 5 }, { R_MIX0, 1 }, { R_TONE0 - 1, 1 }, { R_GAMMA, IspProfiles.SLOG2 }, { R_QUAL, Q_STD } };
        int[] tab = { EditPage.STYLE, EditPage.STYLE, EditPage.STYLE, EditPage.LIGHT, EditPage.LIGHT, EditPage.LIGHT, EditPage.LIGHT, EditPage.COLOR, EditPage.COLOR, EditPage.COLOR,
                EditPage.GRADING, EditPage.GRADING, EditPage.MIXER, EditPage.MIXER, EditPage.PROFILE, -1 };
        for (int i = 0; i < rows.length; i++) {
            int was = e[rows[i][0]];
            e[rows[i][0]] = rows[i][1];
            for (int t = 0; t < EditPage.TABS; t++) assertEquals(t == tab[i], EditPage.changed(t, e, null), ROW_NAME[rows[i][0]] + " on " + EditPage.tabName(t));
            e[rows[i][0]] = was;
        }
        e[R_KELVIN] = 80; e[R_LOOK] = 3;
        assertFalse(EditPage.changed(EditPage.COLOR, e, null), "a temperature auto white balance does not use"); assertFalse(EditPage.changed(EditPage.STYLE, e, null));
        assertTrue(EditPage.changed(EditPage.LUT, e, CUBE));
    }

    @Test void aColourIsMarkedForItsOwnValuesOnly() {
        for (int t : new int[] { EditPage.MIXER, EditPage.GRADING }) {
            open(t); press(Keys.K_ENTER);
            for (int g = 0; g < p.groups(); g++, press(Keys.K_RIGHT)) for (int r : p.rows(e)) {
                e[r]++;
                for (int u = 0; u < p.groups(); u++) assertEquals(u == g, p.groupChanged(u, e), ROW_NAME[r] + " group " + u);
                e[r]--;
            }
        }
    }

    @Test void aRowOffTheNeutralLookIsMarked() {
        for (int r = 1; r < N; r++) assertFalse(EditPage.rowChanged(r, e), ROW_NAME[r] + " on the factory look");
        e[R_SAT] = 1; e[R_KELVIN] = 80; e[R_QUAL] = Q_STD; e[R_LOOK] = 3; e[R_STRENGTH] = 50;
        assertTrue(EditPage.rowChanged(R_SAT, e)); assertTrue(EditPage.rowChanged(R_KELVIN, e), "its row shows only when it is used");
        assertTrue(EditPage.rowChanged(R_STRENGTH, e)); assertFalse(EditPage.rowChanged(R_CON, e));
        assertFalse(EditPage.rowChanged(R_QUAL, e), "quality is not part of a look"); assertFalse(EditPage.rowChanged(R_LOOK, e));
    }

    @Test void theMarkSitsWhereTheValueIs() {
        assertEquals(0.5f, EditPage.place(R_MIX0, e)); assertEquals(0.5f, EditPage.defaultPlace(R_MIX0));
        e[R_MIX0] = LutMix.HUE_MAX; assertEquals(1f, EditPage.place(R_MIX0, e));
        e[R_GRADE0 + 1] = 25; assertEquals(0.25f, EditPage.place(R_GRADE0 + 1, e)); assertEquals(0f, EditPage.defaultPlace(R_GRADE0 + 1));
        assertEquals(0.5f, EditPage.defaultPlace(R_GRADEEND - 1), "blending: 50 of 100"); assertEquals(1f, EditPage.defaultPlace(R_STRENGTH));
        e[R_SAT] = 9; assertEquals(1f, EditPage.place(R_SAT, e), "a value past the menu's stays on the track");
        for (int r = 1; r < N; r++) if (r != R_PE) assertTrue(Params.def(r) >= ROW_MIN[r] && Params.def(r) <= ROW_MAX[r], ROW_NAME[r]);
    }

    @Test void theWheelsColours() {
        assertEquals(0xFFFF0000, EditPage.hsv(0, 1, 1)); assertEquals(0xFFFFFF00, EditPage.hsv(60, 1, 1));
        assertEquals(0xFF00FF00, EditPage.hsv(120, 1, 1)); assertEquals(0xFF00FFFF, EditPage.hsv(180, 1, 1));
        assertEquals(0xFF0000FF, EditPage.hsv(240, 1, 1)); assertEquals(0xFFFF00FF, EditPage.hsv(300, 1, 1));
        assertEquals(0xFFFF8000, EditPage.hsv(30, 1, 1)); assertEquals(0xFFFF0080, EditPage.hsv(-30, 1, 1)); assertEquals(0xFFFF0000, EditPage.hsv(360, 1, 1));
        assertEquals(0xFFFFFFFF, EditPage.hsv(200, 0, 1)); assertEquals(0xFF000000, EditPage.hsv(200, 1, 0)); assertEquals(0xFF808040, EditPage.hsv(60, 0.5f, 128 / 255f));
    }

    @Test void theSwatchesAndTracksShowWhatTheValueColours() {
        open(EditPage.MIXER); press(Keys.K_ENTER);
        assertEquals(0xFFFF0000, p.swatch(0, e)); assertEquals(0xFF0000FF, p.swatch(5, e));
        press(Keys.K_RIGHT, Keys.K_RIGHT);                      // yellow
        int y = p.rows(e)[0];
        assertArrayEquals(new int[] { 0xFFFF8000, 0xFFFFFF00, 0xFF80FF00 }, p.track(y, e), "towards orange, towards green");
        assertArrayEquals(new int[] { EditPage.GREY, 0xFFFFFF00 }, p.track(y + 1, e));
        assertArrayEquals(new int[] { EditPage.BLACK, 0xFFFFFF00, EditPage.WHITE }, p.track(y + 2, e));

        open(EditPage.GRADING);
        e[R_GRADE0] = 240;
        assertEquals(EditPage.GREY, p.swatch(0, e), "a hue without saturation tints nothing");
        e[R_GRADE0 + 1] = 100;
        assertEquals(0xFF0000FF, p.swatch(0, e)); assertEquals(EditPage.GREY, p.swatch(1, e)); assertEquals(EditPage.GREY, p.swatch(EditPage.GROUP_BLEND, e));
        e[R_GRADE0 + 1] = 5;
        assertNotEquals(EditPage.GREY, p.swatch(0, e));
        int[] round = p.track(R_GRADE0, e);
        assertEquals(7, round.length); assertEquals(0xFFFF0000, round[0]); assertEquals(0xFF00FF00, round[2]); assertEquals(0xFFFF0000, round[6]);
        assertArrayEquals(new int[] { EditPage.GREY, 0xFF0000FF }, p.track(R_GRADE0 + 1, e));
        assertArrayEquals(new int[] { EditPage.BLACK, EditPage.GREY, EditPage.WHITE }, p.track(R_GRADE0 + 2, e));
        press(Keys.K_ENTER, Keys.K_LEFT);
        assertNull(p.track(R_GRADEEND, e));

        open(EditPage.LIGHT);
        assertArrayEquals(new int[] { EditPage.BLACK, EditPage.WHITE }, p.track(R_TONE0, e)); assertNull(p.track(R_EV, e));
        open(EditPage.COLOR);
        for (int r : new int[] { R_KELVIN, R_AB }) { assertEquals(EditPage.COLD, p.track(r, e)[0]); assertEquals(EditPage.WARM, p.track(r, e)[2]); }
    }
}
