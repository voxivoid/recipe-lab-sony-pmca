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

    private static LutTest profileTest() {
        LutTest t = new LutTest();
        t.profile = true;
        t.answer(YES);
        t.result("OFF"); t.shot(true); t.result("STATUS off");   // the plain photo, before the profile
        return t;
    }

    @Test void aPlainPhotoComesFirstWithAnyProfileOff() {
        LutTest t = new LutTest();
        t.profile = true;
        t.answer(YES);
        assertEquals("off", t.op()); assertTrue(t.onProfile());
        t.result("OFF");
        assertEquals(LutTest.DO_SHOOT, t.todo());
        t.shot(false);                                          // refused: the rest goes on, and it does not count as the profile's photo
        assertFalse(t.photo);
        assertEquals("status", t.op());
        t.result("STATUS off");
        assertEquals("pptry", t.op());
    }

    @Test void theProfileIsTriedPhotographedAndUndoneBeforeTheMixer() {
        LutTest t = profileTest();
        assertEquals("pptry", t.op()); assertNull(t.arg()); assertTrue(t.onProfile());
        t.result("OK");
        assertEquals(LutTest.ASK_PP, t.step);
        t.answer(YES);
        assertEquals(LutTest.DO_SHOOT, t.todo());
        t.shot(true);
        assertEquals("status", t.op());
        t.result("STATUS on");
        assertEquals("ppback", t.op());
        t.result("OFF");
        assertEquals(LutTest.ASK_PP_BACK, t.step);
        t.answer(YES);
        assertEquals(LutTest.TRYING, t.step);
        assertFalse(t.onProfile());
        assertEquals("luttry", t.op());
        assertTrue(t.summary().startsWith("profile shown  ·  photo taken  ·  picture back yes  ·  trigger none"), t.summary());
    }

    @Test void thePhotosAreAskedForAfterTheColdStart() {
        LutTest t = profileTest();
        t.result("OK"); t.answer(YES); t.shot(true); t.result("STATUS on"); t.result("OFF"); t.answer(YES);
        t.result("LUT TRIGGERED"); t.answer(YES); t.result("LUT TRIGGERED"); t.answer(YES); t.result("OK");
        assertEquals(LutTest.POWER, t.step);
        t.boot = "aaaa";
        LutTest back = LutTest.parse(t.text());
        assertTrue(back.profile, "the recipe's own profile stays off");
        assertEquals(2, back.photos);
        back.opened("bbbb");
        assertEquals("off", back.op(), "the power-on put the recipe's own profile back");
        assertTrue(back.onProfile()); assertEquals(LutTest.DO_RUN, back.todo());
        back.result("OFF");
        assertEquals("lutread", back.op()); assertFalse(back.onProfile());
        back.result("LUT READ mix"); back.answer(YES); back.result("OK");
        assertEquals(LutTest.DONE, back.step);
        assertTrue(back.body("R").endsWith(Lang.t("lut_test_photo", 2)), back.body("R"));
        assertTrue(back.summary().startsWith("profile shown  ·  photo taken  ·  picture back yes  ·  trigger 0"), back.summary());

        LutTest old = LutTest.parse(t.text().replace("photos: 2\n", ""));   // written before the line joined format 1
        assertNotNull(old);
        assertEquals(0, old.photos);
        assertFalse(LutTest.parse(waiting(0).text()).profile);
    }

    @Test void aProfileNotSeenIsStillPhotographedAndUndone() {
        LutTest t = profileTest();
        t.result("OK"); t.answer(NO);
        assertEquals(LutTest.DO_SHOOT, t.todo());
        t.shot(false);
        t.result("STATUS on");
        assertEquals("ppback", t.op());
        t.result("OFF");
        assertEquals(LutTest.TRYING, t.step, "nothing was seen, so nothing to ask");
        assertTrue(t.summary().startsWith("profile unseen  ·  trigger"));
    }

    @Test void aRefusedProfileDoesNotStopTheMixersPart() {
        for (String r : new String[] { "REFUSE map", "REFUSE sig", "MISMATCH", null }) {
            LutTest t = profileTest();
            t.result(r);
            assertEquals("ppback", t.op(), "whatever was written goes back");
            t.result("OFF");
            assertEquals(LutTest.TRYING, t.step);
            assertTrue(t.summary().startsWith("profile " + (r == null ? "no answer" : r)));
        }
    }

    @Test void stoppingWithTheProfileOnPutsThePictureBackAndEnds() {
        LutTest t = profileTest();
        t.result("OK");
        t.stop();
        assertEquals("ppback", t.op());
        t.result("OFF");
        assertEquals(LutTest.DO_FINISH, t.todo());
        LutTest left = LutTest.undoProfile();
        assertEquals("ppback", left.op());
        left.result("OFF");
        assertEquals(LutTest.DO_FINISH, left.todo());
    }

    @Test void whereLiveViewHasNoLutThePhotoSettlesTheMixer() {
        LutTest t = profileTest();
        t.photoMixer = true;
        t.result("OK"); t.answer(NO); t.shot(true); t.result("STATUS on");
        assertFalse(t.offCard());
        t.result("OFF");
        assertEquals("lutmix", t.op()); assertNull(t.arg());
        assertTrue(t.offCard()); assertFalse(t.onProfile());
        assertTrue(t.resends() > IspProfiles.RESENDS);
        assertArrayEquals(LutTest.blueMix(), t.mix());
        t.result("LUT NOTRIGGER");
        assertEquals(LutTest.DO_SHOOT, t.todo());
        t.shot(true);
        assertEquals(3, t.photos);
        assertEquals("lutread", t.op());
        assertArrayEquals(LutTest.blueMix(), t.mix(), "lutread compares with it");
        t.result("LUT READ mix");
        assertEquals("lutmix", t.op()); assertArrayEquals(new int[LutMix.COUNT], t.mix(), "the camera's own table goes back");
        t.result("LUT NOTRIGGER");
        assertEquals("ping", t.op()); assertFalse(t.offCard(), "in the card's folder");
        assertEquals(IspProfiles.RESENDS, t.resends());
        t.result(null);
        assertEquals(LutTest.DONE, t.step);
        assertEquals("", t.error, "a silent card is a finding, not a failed test");
        assertTrue(t.summary().endsWith("mixer LUT NOTRIGGER  ·  mixer photo taken  ·  after it LUT READ mix  ·  undone LUT NOTRIGGER  ·  helper on the card no answer"), t.summary());
    }

    @Test void aMixThatDidNotGoInIsStillUndone() {
        for (String r : new String[] { null, "ERR REF0 readback", "LUT REFUSE base" }) {
            LutTest t = new LutTest();
            t.photoMixer = true;
            t.answer(YES);
            t.result(r);
            assertEquals("lutmix", t.op()); assertArrayEquals(new int[LutMix.COUNT], t.mix());
            t.result("LUT NOTRIGGER"); t.result("PONG uid=0");
            assertEquals(LutTest.DONE, t.step);
            assertTrue(t.summary().endsWith("ended: " + (r == null ? "no answer" : r)), t.summary());
        }
    }

    @Test void withoutAProfileRowTheTestStartsWithTheMixer() {
        LutTest t = new LutTest();
        t.answer(YES);
        assertEquals(LutTest.TRYING, t.step);
        assertTrue(t.summary().startsWith("trigger"));
    }

    @Test void theProfilesAnswerOutlivesTheColdStart() {
        LutTest t = waiting(0);
        t.pp = "shown"; t.photo = true; t.ppBack = true;
        LutTest back = LutTest.parse(t.text());
        assertEquals("shown", back.pp);
        assertTrue(back.photo); assertTrue(back.ppBack);
        LutTest old = LutTest.parse(waiting(0).text());         // as written before these lines joined format 1
        assertEquals("", old.pp); assertFalse(old.photo);
    }

    @Test void theOwnerIsAskedForThePhotoOnlyWhenOneWasTaken() {
        LutTest t = new LutTest();
        t.step = LutTest.DONE;
        assertFalse(t.body("R").contains("photos"));
        t.photos = 3;
        assertTrue(t.body("R").contains(Lang.t("lut_test_photo", 3)));
    }

    @Test void everyQuestionHasTextAndOptions() {
        LutTest t = new LutTest();
        for (int s : new int[] { LutTest.ASK_START, LutTest.ASK_CHANGED, LutTest.ASK_BACK, LutTest.POWER, LutTest.ASK_POWER,
                LutTest.POWER_RESTORE, LutTest.DONE, LutTest.ASK_PP, LutTest.ASK_PP_BACK }) {
            t.step = s;
            assertFalse(t.body("RECIPLAB/REPORT.TXT").isEmpty(), LutTest.name(s));
            assertTrue(t.options().length > 0, LutTest.name(s));
        }
    }

    @Test void adobeRgbExplainsAnOwnerRefusalAndNothingElse() {
        assertTrue(LutTest.adobeRgb("LUT REFUSE owner", "expanded"));
        assertTrue(LutTest.adobeRgb("LUT REFUSE owner state", "expanded"));
        assertFalse(LutTest.adobeRgb("LUT REFUSE owner", "standard"));
        assertFalse(LutTest.adobeRgb("LUT REFUSE owner", null));
        assertFalse(LutTest.adobeRgb("LUT REFUSE ref0", "expanded"));
        assertFalse(LutTest.adobeRgb(null, "expanded"));
        LutTest t = new LutTest();
        t.step = LutTest.DONE;
        t.error = "LUT REFUSE owner";
        t.adobeRgb = true;
        assertEquals(Lang.t("lut_adobergb"), t.body("R"));
    }
}
