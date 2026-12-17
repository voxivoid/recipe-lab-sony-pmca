package com.voxivoid.recipelab;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/**
 * The brand list's burst timing: the gaps between steps, the redraws' durations split into the wait for the frame and
 * the drawing itself, and the wait a step endures to hand its frame to the view, kept in memory and summarised in one
 * line when the list closes. The timestamps are the ones the camera's monotonic clock would give; the tests hand them
 * over.
 */
class BrowserTimingTest {

    @Test void aFreshBurstHasNothingToReport() {
        BrowserTiming t = new BrowserTiming();
        assertEquals(0, t.steps());
        assertEquals(0, t.draws());
        assertEquals("", t.report(), "a list opened and closed without a step logs nothing");
    }

    @Test void oneStepHasNoGapAndOneRedrawIsMeasured() {
        BrowserTiming t = new BrowserTiming();
        t.opened();
        t.step(1000);
        assertEquals(1, t.steps());
        t.drawStart(1010);
        t.drawFrame(1012);
        t.drawEnd(1030);
        assertEquals(1, t.draws());
        String r = t.report();
        assertTrue(r.startsWith("1 step in 0.0 s"), r);
        assertTrue(r.contains("1 redraw 20-20 ms (avg 20.0)"), r);
        assertTrue(r.contains("in onDraw 18-18 ms (avg 18.0)"), r);
        assertTrue(r.contains("before onDraw 2-2 ms (avg 2.0)"), r);
        assertTrue(r.contains("step-invalidate max 10 ms"), r);
    }

    @Test void theWaitForTheFrameIsSplitFromTheDrawingItself() {
        BrowserTiming t = new BrowserTiming();
        t.opened();
        t.step(1000); t.drawStart(1000); t.drawFrame(1150); t.drawEnd(1180);   // 150 ms waiting, 30 ms drawing
        t.step(1200); t.drawStart(1200); t.drawFrame(1210); t.drawEnd(1240);   // 10 ms waiting, 30 ms drawing
        String r = t.report();
        assertTrue(r.contains("2 redraws 40-180 ms (avg 110.0)"), r);
        assertTrue(r.contains("in onDraw 30-30 ms (avg 30.0)"), r);
        assertTrue(r.contains("before onDraw 10-150 ms (avg 80.0)"), r);
    }

    @Test void aBurstReportsItsGapsMedianAndExtremes() {
        BrowserTiming t = new BrowserTiming();
        t.opened();
        long[] at = { 1000, 1061, 1122, 1362 };            // gaps 61, 61, 240 — one slow frame in the middle
        for (long now : at) t.step(now);
        assertEquals(4, t.steps());
        String r = t.report();
        assertTrue(r.contains("4 steps in 0.4 s"), r);
        assertTrue(r.contains("gaps min 61 med 61.0 max 240 ms"), r);
        assertTrue(r.contains("0 redraws"), "no frame was drawn while the wheel ran: nothing to measure yet — " + r);
        assertFalse(r.contains("onDraw"), "no redraw: no split to report — " + r);
    }

    @Test void redrawsAreMeasuredAndAveraged() {
        BrowserTiming t = new BrowserTiming();
        t.opened();
        t.step(1000); t.drawStart(1005); t.drawFrame(1005); t.drawEnd(1025);  // 20 ms
        t.step(1060); t.drawStart(1062); t.drawFrame(1062); t.drawEnd(1082);  // 20 ms
        t.step(1120); t.drawStart(1150); t.drawFrame(1152); t.drawEnd(1171);  // 21 ms — the slow one
        assertEquals(3, t.draws());
        String r = t.report();
        assertTrue(r.contains("3 redraws 20-21 ms (avg 20.3)"), r);
        assertTrue(r.contains("in onDraw 19-20 ms (avg 19.7)"), r);
        assertTrue(r.contains("before onDraw 0-2 ms (avg 0.7)"), r);
        assertTrue(r.contains("step-invalidate max 30 ms"), r);
    }

    @Test void aReversalKeepsEveryAcceptedStep() {
        BrowserTiming t = new BrowserTiming();
        t.opened();
        t.step(1000); t.step(1050); t.step(1100);          // down, down, down
        t.step(1140); t.step(1190);                        // up, up before the hand leaves the wheel
        assertEquals(5, t.steps());
        assertTrue(t.report().contains("5 steps"), "every accepted step is in the summary");
    }

    @Test void openingAgainStartsAFreshBurst() {
        BrowserTiming t = new BrowserTiming();
        t.opened();
        t.step(1000); t.step(1060); t.drawStart(1065); t.drawFrame(1065); t.drawEnd(1090);
        assertTrue(t.report().contains("2 steps"));
        t.opened();                                        // the list closed, its summary taken, and opened again
        assertEquals(0, t.steps());
        assertEquals(0, t.draws());
        assertEquals("", t.report());
        t.step(5000);
        assertEquals(1, t.steps(), "the new burst counts from its own first step");
        assertFalse(t.report().contains("onDraw"), "the old split is gone with the burst");
    }

    @Test void aLongBurstKeepsTheSummaryNotEveryGap() {
        BrowserTiming t = new BrowserTiming();
        t.opened();
        for (int i = 0; i < 400; i++) t.step(1000 + i * 30);
        assertEquals(400, t.steps());
        String r = t.report();
        assertTrue(r.contains("400 steps in 12.0 s"), r);
        assertTrue(r.contains("gaps min 30 med 30.0 (first 256) max 30 ms"), r);
        t.step(14000);
        assertTrue(t.report().contains("max 1030 ms"));
    }

    @Test void openingAndSystemDrawsDoNotDiluteTheWheelAverage() {
        BrowserTiming t = new BrowserTiming();
        t.opened();
        t.drawStart(100); t.drawFrame(110); t.drawEnd(140);   // the list's first frame, before any wheel step
        assertEquals("", t.report());
        t.step(150); t.drawStart(151); t.drawFrame(160); t.drawEnd(171);
        t.drawFrame(200); t.drawEnd(300);
        t.drawStart(500); t.drawFrame(530); t.drawEnd(550);
        assertEquals(1, t.draws());
        assertTrue(t.report().contains("1 redraw 20-20 ms (avg 20.0)"));
        assertTrue(t.report().contains("step-invalidate max 1 ms"));
    }

    @Test void aDrawWithoutADrawFrameHasNoSplit() {
        BrowserTiming t = new BrowserTiming();
        t.opened();
        t.step(100); t.drawStart(100); t.drawEnd(140);     // an old-style draw hook with no onDraw entry seen
        String r = t.report();
        assertTrue(r.contains("1 redraw 40-40 ms (avg 40.0)"), r);
        assertFalse(r.contains("in onDraw"), "no entry timestamp: no split claimed — " + r);
        assertFalse(r.contains("before onDraw"), r);
    }

    @Test void coalescedStepsKeepBothWaitBoundariesAndTheEvenMedian() {
        BrowserTiming t = new BrowserTiming();
        t.step(0); t.drawStart(1);
        t.step(6); t.drawStart(7);
        t.step(15); t.drawStart(17);
        t.drawStart(18); // unrelated render
        t.preDraw(27); t.drawFrame(32); t.drawEnd(50);
        String r = t.report();
        assertTrue(r.contains("3 steps") && r.contains("med 7.5") && r.contains("1 redraw 33-33"), r);
        assertTrue(r.contains("first-last invalidate 16-16"), r);
        assertTrue(r.contains("before onDraw 15-15"), r);
        assertTrue(r.contains("to preDraw 10-10") && r.contains("preDraw-onDraw 5-5"), r);
    }

    @Test void phasesPartitionTheBodyIncludingAZeroDurationFill() {
        BrowserTiming t = new BrowserTiming();
        t.step(0); t.drawStart(1); t.drawFrame(10); t.drawEnd(70, 12, 32, 40);
        t.step(80); t.drawStart(80); t.drawFrame(90); t.drawEnd(130, 92, 92, 100);
        String r = t.report();
        assertTrue(r.contains("in onDraw 40-60 ms (avg 50.0)"), r);
        assertTrue(r.contains("fill 0-20 ms (avg 10.0)"), r);
        assertTrue(r.contains("chrome 8-8 ms (avg 8.0)"), r);
        assertTrue(r.contains("right 30-30 ms (avg 30.0)"), r);
        assertTrue(r.contains("other 2-2 ms (avg 2.0)"), r);
        assertFalse(r.contains("\n") || r.contains("preDraw"), r);
    }

    @Test void clipReportsActualPartialAndExpandedFramesOnlyForWheelDraws() {
        BrowserTiming t = new BrowserTiming();
        t.drawFrame(1); t.clip(100, 100); t.drawEnd(2);
        t.step(3); t.drawStart(4); t.drawFrame(5); t.clip(70, 100); t.drawEnd(6);
        t.step(7); t.drawStart(8); t.drawFrame(9); t.clip(100, 100); t.drawEnd(10);
        assertTrue(t.report().contains("partial 1/2 (avg area 85.0%)"));
        t.opened();
        t.step(11);
        assertFalse(t.report().contains("partial"));
    }

    @Test void settlingBeforeTheFrameCannotChargeItToTheNextBurst() {
        BrowserTiming t = new BrowserTiming();
        t.step(1); t.drawStart(2); t.preDraw(5);
        assertTrue(t.report().contains("0 redraws"));
        t.opened();
        t.drawFrame(10); t.drawEnd(40, 11, 20, 30);
        t.step(50); t.drawStart(51); t.drawFrame(60); t.drawEnd(90, 60, 60, 70);
        String r = t.report();
        assertTrue(r.contains("1 redraw 39-39") && r.contains("fill 0-0 ms (avg 0.0)"), r);
        assertFalse(r.contains("preDraw"), r);
    }
}
