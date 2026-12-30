package com.voxivoid.recipelab;

import static com.voxivoid.recipelab.Params.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The mixer and grading pages: which row the highlight is on, what every key does there, and the colours they show. */
class LutPageTest {
    private final LutPage mixer = new LutPage(LutPage.MIXER), grading = new LutPage(LutPage.GRADING);
    private int[] e;

    @BeforeEach void neutral() { e = new int[N]; Params.putLut(null, e); }

    private int[] press(LutPage p, int... keys) { for (int k : keys) p.key(k, e); return e; }

    @Test void onlyTheMixerAndGradeChipsOpenAPage() {
        for (int r = 0; r < N; r++) assertEquals(r == R_MIXER ? LutPage.MIXER : r == R_GRADE ? LutPage.GRADING : -1, LutPage.of(r), ROW_NAME[r]);
    }

    @Test void everyRowIsReachedOnceAndNoOther() {
        for (LutPage p : new LutPage[] { mixer, grading }) {
            Set<Integer> seen = new HashSet<Integer>();
            for (int t = 0; t < p.tabs(); t++) {
                assertEquals(t, p.tab());
                assertFalse(p.onValue());
                press(p, Keys.K_DOWN);
                for (int i = 0; i < p.items(); i++) {
                    assertTrue(p.onValue()); assertEquals(i, p.item());
                    assertTrue(seen.add(p.row()), ROW_NAME[p.row()] + " twice");
                    press(p, Keys.K_DOWN);
                }
                assertFalse(p.onValue(), "down from the last value goes to the tabs");
                press(p, Keys.K_RIGHT);
            }
            assertEquals(0, p.tab(), "right from the last tab goes to the first");
            Set<Integer> want = new HashSet<Integer>();
            for (int r = 0; r < N; r++) if (p == mixer ? mixRow(r) : gradeRow(r)) want.add(r);
            assertEquals(want, seen);
        }
    }

    @Test void theRowsAreTheOnesTheirNamesSay() {
        assertEquals("RED HUE", ROW_NAME[mixer.row()]);
        press(mixer, Keys.K_DOWN, Keys.K_DOWN); assertEquals("RED SAT", ROW_NAME[mixer.row()]);
        press(mixer, Keys.K_ENTER, Keys.K_RIGHT, Keys.K_RIGHT); assertEquals("YELLOW SAT", ROW_NAME[mixer.row()], "the value picked stays from colour to colour");
        press(mixer, Keys.K_LEFT, Keys.K_LEFT, Keys.K_LEFT);
        assertEquals(LutPage.TAB_TONE, mixer.tab(), "left from red goes to tone");
        assertEquals("BLACKS", ROW_NAME[mixer.row()]);
        press(mixer, Keys.K_UP); assertEquals("WHITES", ROW_NAME[mixer.row()], "up from the tabs goes to the value just above them");
        press(mixer, Keys.K_ENTER, Keys.K_LEFT); assertEquals("MAGENTA SAT", ROW_NAME[mixer.row()], "the tone point does not move the colours' value");
        press(mixer, Keys.K_RIGHT); assertEquals("WHITES", ROW_NAME[mixer.row()], "nor the other way round");

        press(grading, Keys.K_UP); assertEquals("SHADOWS LUM", ROW_NAME[grading.row()]);
        press(grading, Keys.K_ENTER, Keys.K_RIGHT, Keys.K_RIGHT, Keys.K_RIGHT); assertEquals("GLOBAL LUM", ROW_NAME[grading.row()]);
        press(grading, Keys.K_RIGHT); assertEquals(LutPage.TAB_BLEND, grading.tab()); assertEquals("BLENDING", ROW_NAME[grading.row()]);
        assertEquals(2, grading.items());
        press(grading, Keys.K_DOWN, Keys.K_DOWN); assertEquals("BALANCE", ROW_NAME[grading.row()]);
    }

    @Test void theNamesAreTheRowsNames() {
        for (int t = 0; t < LutMix.BANDS; t++) assertEquals(LutMix.BAND[t], mixer.tabName(t));
        assertEquals("Tone", mixer.tabName(LutPage.TAB_TONE));
        for (int t = 0; t < LutGrade.RANGES; t++) assertEquals(LutGrade.RANGE[t], grading.tabName(t));
        assertEquals("Blending", grading.tabName(LutPage.TAB_BLEND));
        for (LutPage p : new LutPage[] { mixer, grading })
            for (int i = 0; i < 3; i++) assertEquals(LutMix.PROP_NAME[i], p.itemName(i).toLowerCase(java.util.Locale.US));
        press(mixer, Keys.K_LEFT);
        for (int i = 0; i < LutMix.TONE; i++) assertEquals(LutMix.TONE_NAME[i], mixer.itemName(i));
        press(grading, Keys.K_LEFT);
        assertEquals("Blending", grading.itemName(0)); assertEquals("Balance", grading.itemName(1));
        assertEquals("MIXER", mixer.title()); assertEquals("GRADE", grading.title());
        assertEquals(Keys.H_MIXER, mixer.legend()); assertEquals(Keys.H_GRADING, grading.legend());
        press(mixer, Keys.K_ENTER); press(grading, Keys.K_ENTER);
        assertEquals(Keys.H_MIXER_VALUE, mixer.legend()); assertEquals(Keys.H_GRADING_VALUE, grading.legend());
    }

    @Test void everyWheelAndDialAndLeftRightChangeTheValueAndNothingElse() {
        int[] up = { Keys.K_WHEEL_CW, Keys.K_DIAL_CW, Keys.K_DIAL2_CW, Keys.K_DIAL3_CW, Keys.K_RIGHT }, down = { Keys.K_WHEEL_CCW, Keys.K_DIAL_CCW, Keys.K_DIAL2_CCW, Keys.K_DIAL3_CCW, Keys.K_LEFT };
        press(mixer, Keys.K_RIGHT, Keys.K_DOWN, Keys.K_DOWN);
        int row = mixer.row();
        for (int i = 0; i < up.length; i++) {
            int[] want = e.clone();
            want[row]++;
            assertEquals(LutPage.CHANGED, mixer.key(up[i], e)); assertArrayEquals(want, e);
            want[row]--;
            assertEquals(LutPage.CHANGED, mixer.key(down[i], e)); assertArrayEquals(want, e);
        }
        assertEquals(row, mixer.row(), "the cursor stays"); assertTrue(mixer.onValue());
    }

    @Test void centreGoesFromTheColourToItsValueAndBack() {
        assertFalse(mixer.onValue(), "it opens on the colours");
        press(mixer, Keys.K_DOWN, Keys.K_DOWN, Keys.K_ENTER);
        assertFalse(mixer.onValue()); assertEquals(0, mixer.tab());
        press(mixer, Keys.K_RIGHT); assertEquals(1, mixer.tab());
        press(mixer, Keys.K_ENTER);
        assertTrue(mixer.onValue()); assertEquals("ORANGE SAT", ROW_NAME[mixer.row()], "to the value picked last");
        press(mixer, Keys.K_RIGHT, Keys.K_RIGHT);
        assertEquals(1, mixer.tab(), "left and right are the value's now"); assertEquals(2, e[mixer.row()]);
        press(mixer, Keys.K_UP, Keys.K_UP); assertFalse(mixer.onValue(), "up from the first value goes to the colours");
    }

    @Test void theWheelOnAColourTakesTheCursorToTheValueItChanges() {
        press(mixer, Keys.K_RIGHT);
        assertEquals(LutPage.CHANGED, mixer.key(Keys.K_WHEEL_CW, e));
        assertTrue(mixer.onValue()); assertEquals(1, mixer.tab()); assertEquals(1, e[mixer.row()]);
        press(mixer, Keys.K_ENTER);
        e[mixer.row()] = LutMix.HUE_MAX;
        assertEquals(LutPage.MOVED, mixer.key(Keys.K_WHEEL_CW, e), "against the stop the cursor still moves, and must be drawn");
        assertTrue(mixer.onValue());
    }

    @Test void trashOnAColourChangesNothing() {
        e[R_MIX0] = 7;
        assertEquals(LutPage.NOTHING, mixer.key(Keys.K_DELETE, e)); assertEquals(7, e[R_MIX0]);
    }

    @Test void thePageOpensOnTheColoursAgain() {
        press(mixer, Keys.K_RIGHT, Keys.K_ENTER, Keys.K_MENU);
        assertFalse(mixer.onValue()); assertEquals(1, mixer.tab(), "the colour is the one it was left on");
    }

    @Test void theMixerStopsAtItsLimits() {
        for (int k = 0; k < LutMix.HUE_MAX; k++) assertEquals(LutPage.CHANGED, mixer.key(Keys.K_WHEEL_CW, e));
        assertEquals(LutPage.NOTHING, mixer.key(Keys.K_WHEEL_CW, e), "no redraw and no helper run for a turn against the stop");
        assertEquals(LutMix.HUE_MAX, e[R_MIX0]);
        for (int k = 0; k < 2 * LutMix.HUE_MAX + 5; k++) mixer.key(Keys.K_WHEEL_CCW, e);
        assertEquals(-LutMix.HUE_MAX, e[R_MIX0]);
    }

    @Test void theGradesHueGoesRoundAndTheRestStop() {
        assertEquals(LutPage.CHANGED, grading.key(Keys.K_WHEEL_CCW, e)); assertEquals(355, e[R_GRADE0]);
        assertEquals(LutPage.CHANGED, grading.key(Keys.K_WHEEL_CW, e)); assertEquals(0, e[R_GRADE0]);
        press(grading, Keys.K_DOWN);                            // the wheel took the cursor to the hue
        assertEquals(LutPage.NOTHING, grading.key(Keys.K_WHEEL_CCW, e)); assertEquals(0, e[R_GRADE0 + 1]);
        assertEquals(LutPage.CHANGED, grading.key(Keys.K_WHEEL_CW, e)); assertEquals(LUT_STEP, e[R_GRADE0 + 1]);
    }

    @Test void trashPutsOneValueAtItsDefault() {
        Arrays.fill(e, R_MIX0, R_GRADEEND + 1, 7);
        press(mixer, Keys.K_ENTER);
        for (int k : new int[] { Keys.K_DELETE, Keys.K_SK2 }) {
            e[R_MIX0] = 7;
            int[] want = e.clone(); want[R_MIX0] = 0;
            assertEquals(LutPage.CHANGED, mixer.key(k, e)); assertArrayEquals(want, e);
            assertEquals(LutPage.NOTHING, mixer.key(k, e), "already there");
        }
        press(grading, Keys.K_LEFT, Keys.K_ENTER, Keys.K_DELETE);
        assertEquals(LutGrade.BLENDING_DEFAULT, e[R_GRADE0 + LutGrade.BLENDING], "blending's default is 50, not 0");
        press(grading, Keys.K_DOWN, Keys.K_DELETE);
        assertEquals(0, e[R_GRADEEND]);
    }

    @Test void menuLeavesTheShutterStaysAndNothingElseGetsOut() {
        int[] was = e.clone();
        for (LutPage p : new LutPage[] { mixer, grading }) {
            for (int k : new int[] { Keys.K_MENU, Keys.K_SK1 }) assertEquals(LutPage.BACK, p.key(k, e), Keys.name(k));
            for (int k : new int[] { Keys.K_S1, Keys.K_S2, Keys.K_MOVIE, Keys.K_ZOOM_T }) assertEquals(LutPage.PASS, p.key(k, e), Keys.name(k));
            for (int k : new int[] { Keys.K_FN, Keys.K_PLAY, Keys.K_AEL, Keys.K_C1, Keys.K_DISP }) assertEquals(LutPage.NOTHING, p.key(k, e), Keys.name(k));
            for (int k : new int[] { Keys.K_LEFT, Keys.K_RIGHT, Keys.K_UP, Keys.K_DOWN, Keys.K_ENTER, Keys.K_ENTER }) assertEquals(LutPage.MOVED, p.key(k, e), Keys.name(k));
        }
        assertArrayEquals(was, e, "moving the cursor touches no value");
    }

    // ---- what it shows
    @Test void aTabIsMarkedForItsOwnValuesOnly() {
        for (int t = 0; t < mixer.tabs(); t++) assertFalse(mixer.changed(t, e));
        for (int t = 0; t < grading.tabs(); t++) assertFalse(grading.changed(t, e), "blending at 50 is its default");
        for (LutPage p : new LutPage[] { mixer, grading })
            for (int t = 0; t < p.tabs(); t++) for (int i = 0; i < (t < p.tabs() - 1 ? 3 : p == mixer ? 5 : 2); i++) {
                int r = p.row(t, i);
                e[r]++;
                for (int u = 0; u < p.tabs(); u++) assertEquals(u == t, p.changed(u, e), ROW_NAME[r] + " tab " + u);
                e[r]--;
            }
    }

    @Test void theMarkSitsWhereTheValueIs() {
        assertEquals(0.5f, mixer.place(0, e)); assertEquals(0.5f, mixer.defaultPlace(0));
        e[R_MIX0] = LutMix.HUE_MAX; assertEquals(1f, mixer.place(0, e));
        e[R_MIX0] = -LutMix.HUE_MAX; assertEquals(0f, mixer.place(0, e)); assertEquals(0.5f, mixer.defaultPlace(0));
        e[R_GRADE0 + 1] = 25; assertEquals(0.25f, grading.place(1, e)); assertEquals(0f, grading.defaultPlace(1));
        press(grading, Keys.K_LEFT);
        assertEquals(0.5f, grading.defaultPlace(0), "blending: 50 of 100"); assertEquals(0.5f, grading.defaultPlace(1), "balance: 0 between -100 and 100");
        assertEquals("50", grading.value(0, e)); e[R_GRADEEND] = 5; assertEquals("+5", grading.value(1, e));
    }

    @Test void theWheelsColours() {
        assertEquals(0xFFFF0000, LutPage.hsv(0, 1, 1)); assertEquals(0xFFFFFF00, LutPage.hsv(60, 1, 1));
        assertEquals(0xFF00FF00, LutPage.hsv(120, 1, 1)); assertEquals(0xFF00FFFF, LutPage.hsv(180, 1, 1));
        assertEquals(0xFF0000FF, LutPage.hsv(240, 1, 1)); assertEquals(0xFFFF00FF, LutPage.hsv(300, 1, 1));
        assertEquals(0xFFFF8000, LutPage.hsv(30, 1, 1)); assertEquals(0xFFFF0080, LutPage.hsv(-30, 1, 1)); assertEquals(0xFFFF0000, LutPage.hsv(360, 1, 1));
        assertEquals(0xFFFFFFFF, LutPage.hsv(200, 0, 1)); assertEquals(0xFF000000, LutPage.hsv(200, 1, 0)); assertEquals(0xFF808040, LutPage.hsv(60, 0.5f, 128 / 255f));
    }

    @Test void theSwatchesAndTracksShowWhatTheValueColours() {
        assertEquals(0xFFFF0000, mixer.swatch(0, e)); assertEquals(0xFF0000FF, mixer.swatch(5, e)); assertEquals(LutPage.GREY, mixer.swatch(LutPage.TAB_TONE, e));
        press(mixer, Keys.K_RIGHT, Keys.K_RIGHT);               // yellow
        assertArrayEquals(new int[] { 0xFFFF8000, 0xFFFFFF00, 0xFF80FF00 }, mixer.track(0, e), "towards orange, towards green");
        assertArrayEquals(new int[] { LutPage.GREY, 0xFFFFFF00 }, mixer.track(1, e));
        assertArrayEquals(new int[] { LutPage.BLACK, 0xFFFFFF00, LutPage.WHITE }, mixer.track(2, e));
        press(mixer, Keys.K_LEFT, Keys.K_LEFT, Keys.K_LEFT);
        assertArrayEquals(new int[] { LutPage.BLACK, LutPage.WHITE }, mixer.track(0, e));

        int shadows = R_GRADE0;
        e[shadows] = 240;
        assertEquals(LutPage.GREY, grading.swatch(0, e), "a hue without saturation tints nothing");
        e[shadows + 1] = 100;
        assertEquals(0xFF0000FF, grading.swatch(0, e)); assertEquals(LutPage.GREY, grading.swatch(1, e)); assertEquals(LutPage.GREY, grading.swatch(LutPage.TAB_BLEND, e));
        e[shadows + 1] = 5;
        assertNotEquals(LutPage.GREY, grading.swatch(0, e));
        int[] round = grading.track(0, e);
        assertEquals(7, round.length); assertEquals(0xFFFF0000, round[0]); assertEquals(0xFF00FF00, round[2]); assertEquals(0xFFFF0000, round[6]);
        assertArrayEquals(new int[] { LutPage.GREY, 0xFF0000FF }, grading.track(1, e));
        assertArrayEquals(new int[] { LutPage.BLACK, LutPage.GREY, LutPage.WHITE }, grading.track(2, e));
        press(grading, Keys.K_LEFT);
        assertNull(grading.track(0, e)); assertNull(grading.track(1, e));
    }
}
