package com.voxivoid.recipelab;

import static com.voxivoid.recipelab.Fixtures.indexOf;
import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The brand list's counted wheel: a step under the list moves the highlight only, and closing it (or the shutter)
 * brings the camera up to the highlight once. The simulation walks the real group order, so the count is checked
 * against what a burst of wheel steps actually moved.
 */
class BrowserWheelTest {
    /** no custom recipes: the table alone */
    private static final Library LIB = new Library();
    private final int[] live = new int[Params.N];

    private static List<Integer> favs(String... names) {
        List<Integer> f = new ArrayList<Integer>();
        for (String n : names) f.add(indexOf(n));
        return f;
    }

    // ------------------------------------------------------------ the count itself

    @Test void nothingIsPendingBeforeTheListOpens() {
        BrowserWheel w = new BrowserWheel();
        assertFalse(w.pending(), "a fresh count owes the camera nothing");
    }

    @Test void oneStepOwesTheCameraOneCatchUp() {
        BrowserWheel w = new BrowserWheel();
        w.opened();
        w.stage(live);
        assertTrue(w.pending());
    }

    @Test void aTwentyStepBurstIsStillOneCatchUp() {
        BrowserWheel w = new BrowserWheel();
        w.opened();
        for (int i = 0; i < 20; i++) w.stage(live);
        assertTrue(w.pending(), "the count is what the camera owes, not how many times it is asked");
        assertTrue(w.settle(live));
        assertFalse(w.pending(), "one catch-up covers the whole burst");
    }

    @Test void aReversalCountsEveryAcceptedStep() {
        BrowserWheel w = new BrowserWheel();
        w.opened();
        w.stage(live); w.stage(live); w.stage(live);
        w.stage(live); w.stage(live);
        assertTrue(w.pending());
        w.settle(live);
        assertFalse(w.pending(), "the catch-up is one, wherever the highlight ended");
    }

    @Test void aListOpenedWithoutAStepClosesWithoutTouchingTheCamera() {
        BrowserWheel w = new BrowserWheel();
        w.opened();
        assertFalse(w.pending(), "opened on the recipe the camera holds: closing must not re-apply it");
        w.stage(live);
        assertTrue(w.pending());
        w.settle(live);
        assertFalse(w.pending());
        w.opened();
        assertFalse(w.pending(), "a list that opens owes nothing until its wheel moves");
    }

    @Test void theShutterSettlesWhatTheListOwes() {
        BrowserWheel w = new BrowserWheel();
        w.opened();
        w.stage(live); w.stage(live);
        w.settle(live);                         // the shutter inside the list brought the camera up
        assertFalse(w.pending());
        w.stage(live);
        assertTrue(w.pending(), "steps after the shutter count again");
    }

    @Test void onlyTheFinalLookReachesLiveRowsButKeepInheritsThePreviousStep() {
        BrowserWheel w = new BrowserWheel();
        live[Params.R_WBMODE] = Params.WB_AUTO;
        int[] original = live.clone();
        Params.stage(new Recipes.Recipe(0, "Warm", 1, 2, 0, 0, 14, 5600, 0, 0), w.stage(live));
        Params.stage(new Recipes.Recipe(0, "Keep", 1, -2, 0, 0, 0, 0, 0, 0), w.stage(live));
        assertArrayEquals(original, live);
        assertTrue(w.settle(live));
        assertEquals(Params.WB_KELVIN, live[Params.R_WBMODE]);
        assertEquals(56, live[Params.R_KELVIN]);
        assertEquals(-2, live[Params.R_SAT]);
        assertFalse(w.settle(live));
    }

    @Test void reopeningDiscardsTheOldLandingAndStartsFromTheNewCameraState() {
        BrowserWheel w = new BrowserWheel();
        w.stage(live)[Params.R_SAT] = 3;
        w.opened();
        live[Params.R_SAT] = -1;
        assertFalse(w.settle(live));
        assertEquals(-1, w.stage(live)[Params.R_SAT]);
    }

    // ------------------------------------------------------------ a burst walked through the real group

    /** the highlight after walking a group's recipes {@code dir} steps at a time from {@code from}, and the count */
    private int[] walk(int group, int from, int steps, int dir, List<Integer> favs, Library lib, BrowserWheel w) {
        int r = from;
        for (int i = 0; i < steps; i++) {
            int to = Favorites.nextIn(group, r, dir, favs, lib);
            if (to < 0) continue;               // an empty group: the wheel does not move, and nothing is owed
            r = to;
            Params.stage(lib.get(to), w.stage(live));
        }
        return new int[] { r, w.owed() };
    }

    @Test void aBurstMovesTheHighlightExactlyAndOwesOneCatchUp() {
        int start = indexOf("Kodak Portra 400");
        int group = Recipes.ALL[start].group;
        int n = Recipes.GROUP_COUNT[group];
        BrowserWheel w = new BrowserWheel();
        w.opened();
        int[] out = walk(group, start, 20, +1, favs(), LIB, w);
        int expected = Recipes.GROUP_START[group] + (start - Recipes.GROUP_START[group] + 20) % n;
        assertEquals(expected, out[0], "twenty steps land twenty recipes on, wrapping through the group");
        assertEquals(20, out[1], "every step counts, and the camera is brought up once");
    }

    @Test void aReversalLandsWhereTheWheelEnded() {
        int start = indexOf("Kodak Portra 400");
        int group = Recipes.ALL[start].group;
        BrowserWheel w = new BrowserWheel();
        w.opened();
        int[] down = walk(group, start, 5, +1, favs(), LIB, w);
        int[] back = walk(group, down[0], 5, -1, favs(), LIB, w);
        assertEquals(start, back[0], "five down and five up end where they began");
        assertEquals(10, back[1], "ten steps were accepted, and the catch-up is still one");
    }

    @Test void aBurstPastTheEndWrapsAndLosesNothing() {
        int start = indexOf("Kodak Portra 400");
        int group = Recipes.ALL[start].group;
        int n = Recipes.GROUP_COUNT[group];
        BrowserWheel w = new BrowserWheel();
        w.opened();
        int[] out = walk(group, start, n + 3, +1, favs(), LIB, w);
        int expected = Recipes.GROUP_START[group] + (start - Recipes.GROUP_START[group] + 3) % n;
        assertEquals(expected, out[0], "the wheel wraps through the group's end");
        assertEquals(n + 3, out[1]);
    }

    @Test void theFavoritesGroupWalksInMarkingOrder() {
        List<Integer> f = favs("Kodak Portra 400", "Velvia", "Acros");
        BrowserWheel w = new BrowserWheel();
        w.opened();
        int[] out = walk(Favorites.GROUP, f.get(0), 4, +1, f, LIB, w);
        assertEquals(f.get(1), out[0], "four steps round three favorites land on the second");
        assertEquals(4, out[1]);
    }

    @Test void anEmptyGroupMovesNothingAndOwesNothing() {
        BrowserWheel w = new BrowserWheel();
        w.opened();
        int[] out = walk(Favorites.CUSTOM, Library.BASE, 6, +1, favs(), new Library(), w);
        assertEquals(Library.BASE, out[0], "the wheel stays put on an empty Custom list");
        assertEquals(0, out[1], "and the camera owes nothing");
    }
}
