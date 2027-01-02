package com.voxivoid.recipelab;

/**
 * The colour mixer test (developer menu): finds, on the camera in hand, how it takes a 3D LUT, with the owner answering
 * what live view shows. MainActivity runs the helper commands and shows the questions; what comes next is decided here.
 * No android.* import may appear in this class (tools/test.sh).
 *
 * <p>On a body that can run a picture profile ({@code IspBodies.testsProfile}) it starts with a
 * profile, so one sitting and one report settle both: any profile goes off ({@code rlisp off}), the app takes a plain
 * photo and {@code rlisp status} logs the tables the camera made it with, then S-Log3 with a wide gamut goes on ({@code rlisp pptry}), the owner
 * says whether live view turned flat and pale, the app takes a photo with it on (the owner sends it: a photo may take
 * another route than live view), {@code rlisp status} says whether the registers still hold it, and {@code rlisp ppback}
 * puts the camera's own picture back. Whatever comes of it, the mixer's part follows.
 *
 * <p>Where live view has no 3D LUT ({@link #photoMixer}: the NEX-5R, 5T and 6) no question can settle the mixer, so its
 * part is a third photo: the test mix goes in ({@code rlisp lutmix}), the app takes a photo, {@code rlisp lutread} says
 * whether the mix is still there, and the camera's own table goes back. These steps work in the app's own storage: a
 * NEX-5R owner's helper left no log on the card for some time after a photo (2026-12-30). The last step asks the helper
 * for a sign of life there ({@code rlisp ping} in the card's folder), so the report says whether the card was the reason.
 *
 * <ol>
 * <li>Each rebuild candidate the helper knows for the body ({@code rlisp luttry <n>}: a cached copy flipped, or the LUT
 *     state set) is tried with a strong blue mix. One the camera never took (the helper's {@code LUT NOTRIGGER}: the copy
 *     came back unread) is passed over; for one it took, the owner says whether the blue turned pale. A yes is undone with
 *     the same candidate and the owner says whether the blue came back: that candidate is the body's trigger, kept for
 *     the mixer ({@code LUT/trigger}). A no to "is the blue back?" means it was not the trigger after all (or the owner
 *     misjudged the first answer): the candidate is dropped and the next one is tried.</li>
 * <li>The mix is stored and the camera switched off, its battery out and back: a cold start. The app sees the next
 *     opening by a new kernel boot id, takes the recipe's own profile off again where the test began with one (the
 *     power-on puts it back, and the blue is judged without it), and asks the helper what REF0 holds ({@code lutread}: kept or not) and the owner
 *     whether the blue is pale (the camera built its LUT from it, or not).</li>
 * <li>A cold start that comes back with the camera's own table (REF0 stock) is asked for once more, the mix stored again:
 *     the battery may have come out while the camera was still saving (an A6300 showed "Recovering…" and kept nothing,
 *     then kept the mix on the next try). The second answer is the one that counts.</li>
 * <li>The camera's own table goes back: at once with a trigger, else with one more cold start when anything was kept.
 *     Then the report is saved for the owner to send.</li>
 * </ol>
 * The step is kept in {@code LUT/test.txt} on the card ({@link #text}, format 1), since a power cycle is part of it.
 * Its {@code retried} line joined format 1 later: a reader that passes over it starts a fresh count, absent means no. So did
 * {@code profile}, {@code photo} and {@code back}, which only the summary reads, and {@code photos}, which the last screen
 * asks the owner for: absent means that part was not run.
 */
final class LutTest {
    /** the test mix: Aqua and Blue saturation at the minimum, so blue and light blue objects turn clearly less vivid (they stay blue:
     *  about a third to 60% of the chroma is left) */
    static int[] blueMix() {
        int[] m = new int[LutMix.COUNT];
        m[LutMix.index(4, LutMix.SAT)] = -LutMix.SAT_MAX;
        m[LutMix.index(5, LutMix.SAT)] = -LutMix.SAT_MAX;
        return m;
    }

    /** the file the step is kept in (in the mixer's folder) and its format */
    static final String FILE = "test.txt";
    static final int FORMAT = 1;

    /** the steps: a question on screen, a helper command running, or waiting for a cold start */
    static final int ASK_START = 0, TRYING = 1, ASK_CHANGED = 2, RESETTING = 3, ASK_BACK = 4, ARMING = 5, POWER = 6,
            READING = 7, ASK_POWER = 8, RESTORING = 9, POWER_RESTORE = 10, DONE = 11, STOPPING = 12, ENDED = 13,
            PP_TRY = 14, ASK_PP = 15, PP_SHOOT = 16, PP_CHECK = 17, PP_BACK = 18, ASK_PP_BACK = 19,
            PP_OFF = 20, PP_PLAIN = 21, PP_PLAIN_CHECK = 22,
            MIX_ON = 23, MIX_SHOOT = 24, MIX_CHECK = 25, MIX_BACK = 26, CARD_CHECK = 27, PP_OFF_AGAIN = 28;
    private static final String[] NAMES = { "ask-start", "trying", "ask-changed", "resetting", "ask-back", "arming", "power",
            "reading", "ask-power", "restoring", "power-restore", "done", "stopping", "ended",
            "profile-try", "ask-profile", "profile-photo", "profile-check", "profile-back", "ask-profile-back",
            "profile-off", "plain-photo", "plain-check",
            "mixer-on", "mixer-photo", "mixer-check", "mixer-back", "card-check", "profile-off-again" };

    /** what the app does at a step */
    static final int DO_ASK = 0, DO_RUN = 1, DO_WAIT_POWER = 2, DO_FINISH = 3, DO_SHOOT = 4;

    int step = ASK_START;
    /** the candidate being tried, and the one that worked (-1: none yet) */
    int cand = 0, found = -1;
    /** the kernel boot id when the cold start was asked for: the next opening with another one had it */
    String boot = "";
    /** what REF0 held after the cold start (stock, mix, other; "" before), and whether the owner saw the blue pale */
    String kept = "";
    boolean shown;
    /** a cold start already came back with the camera's own table, and one more was asked for */
    boolean retried;
    /** the same boot id came back: the camera only slept */
    boolean slept;
    /** the candidate that put the test mix on screen when the test was stopped before its yes (-1: none) */
    int undo = -1;
    /** whether this body's picture profile is tried too, before the mixer */
    boolean profile;
    /** what came of it: "" (not run), shown, unseen, or the helper's answer when it did not go on */
    String pp = "";
    /** whether the photo was taken with the profile on; whether the owner saw the picture come back */
    boolean photo, ppBack;
    /** whether only a photo can show the mixer (live view has no 3D LUT); the helper's answers of that part, "" before */
    boolean photoMixer;
    String mixOn = "", mixKept = "", mixBack = "", card = "";
    boolean mixPhoto;
    /** the photos the test took, all to be sent */
    int photos;
    /** the test was stopped with the profile on: nothing comes after putting the picture back */
    private boolean stopping;
    /** why the test ended early: the helper's answer, or "" */
    String error = "";
    /** it ended because the camera is in AdobeRGB: the last screen says how to fix that instead */
    boolean adobeRgb;

    /**
     * Whether the helper's {@code line} is a refusal that the camera's Color Space explains: in AdobeRGB ("expanded") it
     * builds its pictures from another table, so no owner of ours is found (an A6000, and an A6300's report, 2027-01-02).
     */
    static boolean adobeRgb(String line, String colorSpace) {
        return line != null && line.startsWith("LUT REFUSE owner") && "expanded".equals(colorSpace);
    }

    /** a test left with the profile on (the app was closed): only puts the camera's picture back */
    static LutTest undoProfile() {
        LutTest t = new LutTest();
        t.step = PP_BACK; t.stopping = true; t.profile = true;
        return t;
    }

    /** the test look: flat (S-Log3) and pale (a wide gamut), so both of the profile's tables show */
    static IspProfiles.Look look() { return new IspProfiles.Look(IspProfiles.SLOG3, IspProfiles.SGAMUT3_CINE); }

    /** whether the running step is the profile's: its files are in the profile's folder, not the mixer's */
    boolean onProfile() { return step >= PP_TRY && step <= PP_PLAIN_CHECK || step == PP_OFF_AGAIN; }

    /** whether the running step works in the app's own storage instead of the mixer's folder on the card */
    boolean offCard() { return step >= MIX_ON && step <= MIX_BACK; }

    /** how often the running step's command is sent again while there is no log: the mixer's photo steps wait about 90 s */
    int resends() { return offCard() ? 72 : IspProfiles.RESENDS; }

    /** the mixer's part starts */
    private int mixer() { return photoMixer ? MIX_ON : TRYING; }

    static String name(int step) { return step >= 0 && step < NAMES.length ? NAMES[step] : "?"; }

    /** what the app does now */
    int todo() {
        switch (step) {
            case TRYING: case RESETTING: case ARMING: case READING: case RESTORING: case STOPPING:
            case PP_TRY: case PP_CHECK: case PP_BACK: case PP_OFF: case PP_PLAIN_CHECK: case PP_OFF_AGAIN:
            case MIX_ON: case MIX_CHECK: case MIX_BACK: case CARD_CHECK: return DO_RUN;
            case PP_SHOOT: case PP_PLAIN: case MIX_SHOOT: return DO_SHOOT;
            case POWER: case POWER_RESTORE: return DO_WAIT_POWER;
            case ENDED: return DO_FINISH;
            default: return DO_ASK;
        }
    }

    /** the helper command a DO_RUN step runs: op and argument (null: none) */
    String op() {
        switch (step) {
            case TRYING: return "luttry";
            case RESETTING: return "luttry";
            case READING: case MIX_CHECK: return "lutread";
            case CARD_CHECK: return "ping";
            case PP_TRY: return "pptry";
            case PP_OFF: case PP_OFF_AGAIN: return "off";
            case PP_CHECK: case PP_PLAIN_CHECK: return "status";
            case PP_BACK: return "ppback";
            case STOPPING: return undo >= 0 ? "luttry" : "lutmix";
            default: return "lutmix";                            // ARMING, RESTORING, MIX_ON, MIX_BACK
        }
    }
    String arg() {
        int n = step == TRYING ? cand : step == RESETTING ? found : step == STOPPING ? undo : -1;
        return n >= 0 ? String.valueOf(n) : null;
    }

    /** the mix a DO_RUN step writes (lut.bin): the test mix, or the camera's own table */
    int[] mix() {
        boolean blue = step == TRYING || step == ARMING || step == READING || step == MIX_ON || step == MIX_CHECK;
        return blue ? blueMix() : new int[LutMix.COUNT];
    }

    /** whether this step is kept on the card: only the ones that outlive the app (a cold start) */
    boolean kept() { return step == POWER || step == POWER_RESTORE; }

    /** the helper's RESULT line for the running step; returns a line for the log */
    String result(String line) {
        String l = line == null ? "no answer" : line;
        String log = name(step) + (arg() != null ? " " + arg() : "") + ": " + l;
        boolean refused = line == null || line.startsWith("LUT REFUSE") || line.startsWith("ERR");
        switch (step) {
            case TRYING:
                if (refused) { error = l; step = DONE; }
                else if (l.equals("LUT TRY END")) step = ARMING;
                else if (l.equals("LUT NOTRIGGER")) cand++;   // the camera never took it (the copy came back unread): nothing to see, no question
                else step = ASK_CHANGED;
                break;
            case RESETTING: step = ASK_BACK; break;
            case ARMING:
                if (refused) { error = l; step = DONE; } else step = POWER;
                break;
            case READING:
                kept = l.equals("LUT READ stock") ? "stock" : l.equals("LUT READ mix") ? "mix" : refused ? "unread" : "other";
                if (kept.equals("stock") && !retried) {           // maybe not saved yet when the battery came out: once more
                    retried = true; kept = ""; step = ARMING;
                    log += " (the camera's own table came back: the mix is stored again for one more cold start)";
                } else step = ASK_POWER;
                break;
            case RESTORING:
                step = l.equals("OK") || !(kept.equals("mix") || shown) ? DONE : POWER_RESTORE;
                break;
            case STOPPING: step = ENDED; break;
            case PP_TRY:
                if (l.equals("OK")) step = ASK_PP;
                else { pp = l; step = PP_BACK; }                 // refused, or written halfway: put back whatever there is
                break;
            case PP_OFF: step = PP_PLAIN; break;
            case PP_OFF_AGAIN: step = READING; break;
            case PP_PLAIN_CHECK: step = PP_TRY; break;
            case PP_CHECK: step = PP_BACK; break;
            case PP_BACK: step = stopping ? ENDED : pp.equals("shown") ? ASK_PP_BACK : mixer(); break;
            case MIX_ON:
                mixOn = l;
                if (refused) { error = l; step = MIX_BACK; }     // maybe written halfway: the camera's own table goes back
                else step = MIX_SHOOT;                           // LUT NOTRIGGER is the usual answer: stored, live view can't show it
                break;
            case MIX_CHECK: mixKept = l; step = MIX_BACK; break;
            case MIX_BACK: mixBack = l; step = CARD_CHECK; break;
            case CARD_CHECK: card = l; step = DONE; break;
            default: break;
        }
        return log;
    }

    /** a photo (the plain one, the one with the profile on, the one with the mix) was taken, or the camera refused it; returns a line for the log */
    String shot(boolean taken) {
        String log = name(step) + ": " + (taken ? "taken" : "refused");
        if (taken) photos++;
        if (step == PP_PLAIN) { step = PP_PLAIN_CHECK; return log; }
        if (step == MIX_SHOOT) { mixPhoto = taken; step = MIX_CHECK; return log; }
        photo = taken;
        step = PP_CHECK;
        return log;
    }

    /** the owner's answer to the question on screen (an index into {@link #options}); returns a line for the log */
    String answer(int opt) {
        String log = name(step) + ": " + (opt == 0 ? "yes" : "no");
        switch (step) {
            case ASK_START: if (opt == 0) step = profile ? PP_OFF : mixer(); else { step = ENDED; log = "not started"; } break;
            case ASK_CHANGED: if (opt == 0) { found = cand; step = RESETTING; } else { cand++; step = TRYING; } break;
            case ASK_BACK:
                if (opt == 0) step = ARMING;
                else { found = -1; cand++; step = TRYING; log += " (this candidate did not undo it: not the trigger, the next one is tried)"; }
                break;
            case ASK_POWER: shown = opt == 0; step = RESTORING; break;
            case ASK_PP: pp = opt == 0 ? "shown" : "unseen"; step = PP_SHOOT; break;
            case ASK_PP_BACK: ppBack = opt == 0; step = mixer(); break;
            case DONE: step = ENDED; log = null; break;
            default: break;
        }
        return log;
    }

    /** the app opened again while waiting for a cold start: bootNow is the kernel's boot id now */
    String opened(String bootNow) {
        slept = boot.length() > 0 && boot.equals(bootNow);
        if (slept) return name(step) + ": same boot id, the camera only slept";
        step = step != POWER ? DONE : profile ? PP_OFF_AGAIN : READING;   // the power-on put the recipe's own profile back
        return name(step) + ": cold start";
    }

    /**
     * MENU on a question: stop, putting the camera's own table back. Before the yes no trigger is kept, so the candidate
     * that put the mix on screen is poked once more, or live view would keep it until a cold start.
     */
    void stop() {
        if (step == ASK_PP) { stopping = true; step = PP_BACK; return; }   // the mixer's part has not started
        if (step == ASK_PP_BACK) { step = ENDED; return; }
        undo = step == ASK_CHANGED ? cand : -1;
        step = STOPPING;
    }

    /** the summary the log ends with */
    String summary() {
        return (pp.length() > 0 ? "profile " + pp + (photo ? "  ·  photo taken" : "") + (pp.equals("shown") ? "  ·  picture back " + (ppBack ? "yes" : "no") : "") + "  ·  " : "")
                + (photoMixer ? "mixer " + orNone(mixOn) + "  ·  mixer photo " + (mixPhoto ? "taken" : "none") + "  ·  after it " + orNone(mixKept)
                        + "  ·  undone " + orNone(mixBack) + "  ·  helper on the card " + orNone(card) + (error.length() > 0 ? "  ·  ended: " + error : "") : mixerSummary());
    }

    private static String orNone(String s) { return s.length() > 0 ? s : "not run"; }

    private String mixerSummary() {
        return "trigger " + (found >= 0 ? String.valueOf(found) : "none") + "  ·  cold start REF0 " + (kept.length() > 0 ? kept : "untested")
                + "  ·  picture after cold start " + (kept.length() > 0 ? (shown ? "pale" : "unchanged") : "untested")
                + (retried ? "  ·  first cold start REF0 stock, asked again" : "")
                + (error.length() > 0 ? "  ·  ended: " + error : "");
    }

    // ------------------------------------------------------------ on screen
    static String title() { return Lang.t("lut_test_title"); }

    String body(String reportPath) {
        switch (step) {
            case ASK_START: return Lang.t("lut_test_intro");
            case ASK_PP: return Lang.t("lut_test_ask_profile");
            case ASK_PP_BACK: return Lang.t("lut_test_ask_profile_back");
            case ASK_CHANGED: return Lang.t("lut_test_ask_changed", cand + 1);
            case ASK_BACK: return Lang.t("lut_test_ask_back");
            case POWER: return (slept ? Lang.t("lut_test_slept") + " " : retried ? Lang.t("lut_test_again") + " " : "") + Lang.t("lut_test_power");
            case ASK_POWER: return Lang.t("lut_test_ask_power");
            case POWER_RESTORE: return (slept ? Lang.t("lut_test_slept") + " " : "") + Lang.t("lut_test_power_restore");
            case DONE: return adobeRgb ? Lang.t("lut_adobergb") : (error.length() > 0 ? Lang.t("lut_test_failed", error) + " " : "") + Lang.t("lut_test_done", reportPath)
                    + (photos > 0 ? " " + Lang.t("lut_test_photo", photos) : "");
            default: return Lang.t("lut_test_working");
        }
    }

    String[] options() {
        switch (step) {
            case ASK_START: return new String[] { Lang.t("lut_test_start"), Lang.t("button_cancel") };
            case ASK_CHANGED: case ASK_BACK: case ASK_POWER: case ASK_PP: case ASK_PP_BACK: return new String[] { Lang.t("button_yes"), Lang.t("button_no") };
            case POWER: case POWER_RESTORE: return new String[] { Lang.t("lut_test_stop") };
            case DONE: return new String[] { Lang.t("button_ok") };
            default: return new String[0];
        }
    }

    // ------------------------------------------------------------ the card file
    /** test.txt: written in the newest format only */
    String text() {
        return "format: " + FORMAT + "\nstep: " + name(step) + "\ncand: " + cand + "\nfound: " + found + "\nboot: " + boot
                + "\nkept: " + kept + "\nshown: " + (shown ? "yes" : "no") + "\nretried: " + (retried ? "yes" : "no") + "\n"
                + (pp.length() > 0 ? "profile: " + pp + "\nphoto: " + (photo ? "yes" : "no") + "\nback: " + (ppBack ? "yes" : "no") + "\nphotos: " + photos + "\n" : "");
    }

    /** a test.txt's format, 1 when it has none (the first) */
    static int format(String text) {
        String f = field(text, "format");
        try { return f == null ? 1 : Integer.parseInt(f); } catch (NumberFormatException e) { return -1; }
    }

    /** a test read back from test.txt, or null when it is unreadable or of a newer format (left alone: update the app) */
    static LutTest parse(String text) {
        if (text == null || format(text) != 1) return null;
        LutTest t = new LutTest();
        String s = field(text, "step");
        t.step = -1;
        for (int i = 0; i < NAMES.length; i++) if (NAMES[i].equals(s)) t.step = i;
        if (t.step != POWER && t.step != POWER_RESTORE) return null;   // only a cold start is waited for across openings
        try { t.cand = Integer.parseInt(field(text, "cand")); t.found = Integer.parseInt(field(text, "found")); }
        catch (RuntimeException e) { return null; }
        t.boot = orEmpty(field(text, "boot"));
        t.kept = orEmpty(field(text, "kept"));
        t.shown = "yes".equals(field(text, "shown"));
        t.retried = "yes".equals(field(text, "retried"));
        t.pp = orEmpty(field(text, "profile"));
        t.profile = t.pp.length() > 0;                           // the recipe's own stays off until the end
        try { t.photos = Integer.parseInt(field(text, "photos")); } catch (RuntimeException e) {}   // a file from before the line: none
        t.photo = "yes".equals(field(text, "photo"));
        t.ppBack = "yes".equals(field(text, "back"));
        return t;
    }

    private static String orEmpty(String s) { return s == null ? "" : s; }

    private static String field(String text, String key) {
        for (String line : text.split("\n")) {
            int c = line.indexOf(':');
            if (c > 0 && line.substring(0, c).trim().equals(key)) return line.substring(c + 1).trim();
        }
        return null;
    }
}
