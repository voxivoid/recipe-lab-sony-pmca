package com.voxivoid.recipelab;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class LutTestTest {
    private static final int YES = 0, NO = 1;

    @Test void theTestMixFadesBlueAndNothingElse() {
        int[] m = LutTest.blueMix();
        assertEquals(-LutMix.SAT_MAX, m[LutMix.index(5, LutMix.SAT)]);
        assertEquals(-LutMix.SAT_MAX, m[LutMix.index(4, LutMix.SAT)]);
        int set = 0; for (int v : m) if (v != 0) set++;
        assertEquals(2, set);
        assertEquals(-1, LutMix.problem(m), "the mixer itself accepts it");
    }

    @Test void startAsksFirstAndCancelChangesNothing() {
        LutTest t = new LutTest();
        assertEquals(LutTest.DO_ASK, t.todo());
        assertEquals(2, t.options().length);
        t.answer(NO);
        assertEquals(LutTest.DO_FINISH, t.todo());
    }

    @Test void eachCandidateIsTriedWithTheBlueMixUntilTheOwnerSeesIt() {
        LutTest t = new LutTest();
        t.answer(YES);
        assertEquals(LutTest.DO_RUN, t.todo());
        assertEquals("luttry", t.op()); assertEquals("0", t.arg());
        assertArrayEquals(LutTest.blueMix(), t.mix());
        t.result("LUT NOTRIGGER");
        assertEquals(LutTest.TRYING, t.step, "one the camera never took is passed over without a question");
        assertEquals("1", t.arg());
        t.result("LUT TRIGGERED");
        assertEquals(LutTest.ASK_CHANGED, t.step, "one it took is asked about");
        t.answer(NO);
        assertEquals("2", t.arg());
        t.result("LUT TRIGGERED");
        t.answer(YES);
        assertEquals(2, t.found);
        assertEquals(LutTest.RESETTING, t.step);
        assertEquals("2", t.arg(), "undone with the candidate that worked");
        assertArrayEquals(new int[LutMix.COUNT], t.mix(), "the camera's own table");
        t.result("LUT TRIGGERED");
        t.answer(YES);
        assertEquals(LutTest.ARMING, t.step);
        assertEquals("lutmix", t.op());
        assertArrayEquals(LutTest.blueMix(), t.mix(), "the mix stored for the cold start");
        t.result("LUT NOTRIGGER");
        assertEquals(LutTest.DO_WAIT_POWER, t.todo());
        assertTrue(t.kept());
    }

    @Test void aNoAtIsItBackDropsTheCandidateAndTriesTheNext() {
        LutTest t = new LutTest();
        t.answer(YES);
        t.result("LUT TRIGGERED");
        t.answer(YES);
        assertEquals(0, t.found);
        t.result("LUT TRIGGERED");
        t.answer(NO);
        assertEquals(-1, t.found, "not the trigger after all");
        assertEquals(LutTest.TRYING, t.step);
        assertEquals("luttry", t.op()); assertEquals("1", t.arg());
        assertArrayEquals(LutTest.blueMix(), t.mix());
        t.result("LUT TRY END");
        assertEquals(LutTest.ARMING, t.step, "no candidate left: the cold start, with no trigger");
        assertTrue(t.summary().startsWith("trigger none"));
    }

    @Test void noCandidateLeftGoesStraightToTheColdStart() {
        LutTest t = new LutTest();
        t.answer(YES);
        t.result("LUT TRY END");
        assertEquals(LutTest.ARMING, t.step);
        assertEquals(-1, t.found);
    }

    @Test void aRefusalEndsWithTheReport() {
        LutTest t = new LutTest();
        t.answer(YES);
        t.result("LUT REFUSE owner");
        assertEquals(LutTest.DONE, t.step);
        assertTrue(t.summary().contains("LUT REFUSE owner"));
        t.answer(YES);
        assertEquals(LutTest.DO_FINISH, t.todo());
    }

    private static LutTest waiting(int found) {
        LutTest t = new LutTest();
        t.step = LutTest.POWER; t.found = found; t.boot = "aaaa";
        return t;
    }

    @Test void theSameBootIdIsOnlySleepAndAsksAgain() {
        LutTest t = waiting(-1);
        t.opened("aaaa");
        assertTrue(t.slept);
        assertEquals(LutTest.POWER, t.step);
    }

    @Test void aColdStartReadsTheTableAndAsksThenPutsItBack() {
        LutTest t = waiting(-1);
        t.opened("bbbb");
        assertEquals(LutTest.READING, t.step);
        assertEquals("lutread", t.op());
        assertArrayEquals(LutTest.blueMix(), t.mix(), "compared with the test mix");
        t.result("LUT READ mix");
        assertEquals("mix", t.kept);
        t.answer(YES);
        assertTrue(t.shown);
        assertEquals(LutTest.RESTORING, t.step);
        assertArrayEquals(new int[LutMix.COUNT], t.mix());
        t.result("LUT NOTRIGGER");
        assertEquals(LutTest.POWER_RESTORE, t.step, "no trigger and something was kept: one more cold start");
        t.boot = "bbbb";
        t.opened("cccc");
        assertEquals(LutTest.DONE, t.step);
        assertTrue(t.summary().contains("cold start REF0 mix"));
        assertTrue(t.summary().contains("pale"));
    }

    @Test void withATriggerTheRestoreIsAtOnce() {
        LutTest t = waiting(0);
        t.retried = true;                                       // the second cold start: its answer counts
        t.opened("bbbb");
        t.result("LUT READ stock");
        t.answer(NO);
        t.result("OK");
        assertEquals(LutTest.DONE, t.step);
        assertTrue(t.summary().startsWith("trigger 0"));
    }

    @Test void nothingKeptNeedsNoSecondColdStart() {
        LutTest t = waiting(-1);
        t.retried = true;
        t.opened("bbbb");
        t.result("LUT READ stock");
        t.answer(NO);
        t.result("LUT NOTRIGGER");
        assertEquals(LutTest.DONE, t.step);
    }

    @Test void aColdStartWithTheOwnTableIsAskedOnceMore() {
        LutTest t = waiting(0);
        t.opened("bbbb");
        String log = t.result("LUT READ stock");
        assertTrue(t.retried);
        assertEquals(LutTest.ARMING, t.step, "the mix is stored again, no question");
        assertEquals("", t.kept);
        assertArrayEquals(LutTest.blueMix(), t.mix());
        assertTrue(log.contains("one more cold start"));
        t.result("OK");
        assertEquals(LutTest.POWER, t.step);
        assertTrue(t.body("R").startsWith(Lang.t("lut_test_again")));
        t.boot = "bbbb";
        t.opened("cccc");
        assertEquals(LutTest.READING, t.step);
        t.result("LUT READ mix");
        assertEquals(LutTest.ASK_POWER, t.step, "the second answer counts");
        t.answer(YES);
        t.result("OK");
        assertEquals(LutTest.DONE, t.step);
        assertTrue(t.summary().contains("cold start REF0 mix"));
        assertTrue(t.summary().contains("first cold start REF0 stock, asked again"));
    }

    @Test void theOwnTableTwiceIsTheAnswer() {
        LutTest t = waiting(0);
        t.retried = true;
        t.opened("bbbb");
        t.result("LUT READ stock");
        assertEquals(LutTest.ASK_POWER, t.step, "asked once more only");
        assertEquals("stock", t.kept);
    }

    @Test void theRetryIsKeptAcrossThePowerCycle() {
        LutTest t = waiting(0);
        t.retried = true;
        LutTest back = LutTest.parse(t.text());
        assertTrue(back.retried);
        String old = t.text().replace("retried: yes\n", "");   // a test.txt written before the line joined format 1
        LutTest first = LutTest.parse(old);
        assertNotNull(first);
        assertFalse(first.retried);
        assertEquals(LutTest.POWER, first.step);
    }

    @Test void stopPutsTheOwnTableBack() {
        LutTest t = waiting(-1);
        t.stop();
        assertEquals("lutmix", t.op());
        assertArrayEquals(new int[LutMix.COUNT], t.mix());
        t.result("LUT NOTRIGGER");
        assertEquals(LutTest.DO_FINISH, t.todo());
    }

    @Test void stopBeforeTheYesUndoesWithTheCandidateOnScreen() {
        LutTest t = new LutTest();
        t.answer(YES);
        t.result("LUT NOTRIGGER");
        t.result("LUT TRIGGERED");
        t.stop();
        assertEquals("luttry", t.op(), "no trigger is kept yet, lutmix would not rebuild");
        assertEquals("1", t.arg());
        assertArrayEquals(new int[LutMix.COUNT], t.mix());
        t.result("LUT TRIGGERED");
        assertEquals(LutTest.DO_FINISH, t.todo());
    }

    @Test void theCardFileKeepsAWaitingTestAcrossAPowerCycle() {
        LutTest t = waiting(2);
        t.kept = "mix"; t.shown = true;
        String s = t.text();
        assertTrue(s.startsWith("format: 1\n"));
        LutTest back = LutTest.parse(s);
        assertNotNull(back);
        assertEquals(LutTest.POWER, back.step);
        assertEquals(2, back.found);
        assertEquals("aaaa", back.boot);
        assertEquals("mix", back.kept);
        assertTrue(back.shown);
    }

    @Test void aFileWithNoFormatIsTheFirst() {
        assertEquals(1, LutTest.format("step: power\ncand: 0\nfound: -1\n"));
        assertNotNull(LutTest.parse("step: power\ncand: 0\nfound: -1\nboot: x\n"));
    }

    @Test void aNewerFormatIsLeftAlone() {
        String s = "format: 2\nstep: power\ncand: 0\nfound: -1\n";
        assertEquals(2, LutTest.format(s));
        assertNull(LutTest.parse(s));
    }

    @Test void onlyAWaitIsResumedFromTheCard() {
        LutTest t = new LutTest();
        t.step = LutTest.ASK_CHANGED;
        assertNull(LutTest.parse(t.text()));
    }

    @Test void everyQuestionHasTextAndOptions() {
        LutTest t = new LutTest();
        for (int s : new int[] { LutTest.ASK_START, LutTest.ASK_CHANGED, LutTest.ASK_BACK, LutTest.POWER, LutTest.ASK_POWER,
                LutTest.POWER_RESTORE, LutTest.DONE }) {
            t.step = s;
            assertFalse(t.body("RECIPLAB/REPORT.TXT").isEmpty(), LutTest.name(s));
            assertTrue(t.options().length > 0, LutTest.name(s));
        }
    }
}
