package com.voxivoid.recipelab;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The self test (developer menu): goes through the recipe settings with the app's own keys, stores five looks and takes a
 * photo of each, has the camera switched off and its battery taken out, resets, and puts the owner's settings back.
 * For a body nobody has confirmed the mixer on, and for changes to the keys, the store or the 3D LUT (docs/MIXER-TEST.md).
 * Where the helper refuses the 3D LUT, those checks fail with its reason in the report. Its words are English only, as the
 * key logger's are.
 *
 * This class decides what comes next and what counts as passed; {@link App} is what it needs of the running app, so a test
 * can stand in for the camera. {@link #tick} does one bounded piece of work and says when to call again.
 *
 * RECIPLAB/SELFTEST.TXT gets one line per check as it happens, so a crash loses nothing. The owner's settings and the step
 * are in {@link #STATE}, in the mixer's folder on the card, from before the first change until they are back: an opening that
 * finds it goes on after a power cycle, or puts the settings back.
 *
 * A pass here is what the app and the root helper say. Whether the photos have the right colours, tools/selftest-check.py
 * says.
 *
 * No android.* import may appear in this class (tools/test.sh).
 */
final class SelfTest {
    /** what the test needs of the app; every call returns at once */
    interface App {
        /** one press and release, through the app's own key handler */
        void key(int scan);
        /** nothing open, the full panel, the cursor on the recipe line, the Factory recipe highlighted */
        void home();
        EditPage page();
        int line();
        /** the staged values and cube, and the ones the camera holds */
        int[] edit();
        LutLook.Cube editCube();
        int[] stored();
        LutLook.Cube storedCube();
        /** the edit buttons on screen, which one the cursor is on, and whether the values differ from the recipe's */
        int[] actions();
        int action();
        boolean edited();
        /** whether a question is up, its highlighted answer; the quality question; the name editor, and what it holds */
        boolean asking();
        int answer();
        boolean asksQuality();
        String naming();
        /** the custom recipe of that name read back from the card, or null */
        Recipes.Recipe custom(String name);
        /** keeps and deletes a custom recipe; null when it worked, else why not */
        String keep(String name, int[] rows, LutLook.Cube cube);
        String delete(String name);
        /** puts values on screen and in live view, and stores what is on screen */
        void stage(int[] rows, LutLook.Cube cube);
        void apply();
        void askReset();
        /** whether live view is up and the card may be written */
        boolean ready();
        /** whether a helper command is running or waiting */
        boolean busy();
        /** whether the camera's 3D LUT has the staged look, as far as the app knows; and asking for it once more */
        boolean lutTaken();
        void lutAgain();
        /** asks the helper what the 3D LUT holds against {@code look}; its answer, null while it runs */
        void read(LutLook look);
        String readAnswer();
        /** the look PROFILES.TXT last says the 3D LUT holds ({@link LutOn}), "" for none; {@code now}: brought up to date first */
        String logged(boolean now);
        /** whether the camera's saved table is the one with {@code look}; null when it is, else what was read */
        String saved(LutLook look);
        /** the shutter; then the new JPEG's path from the card's root, null while there is none yet, "" when none came */
        void shoot(String what);
        String photo();
        String bootId();
        /** one line for SELFTEST.TXT; the state file written, or deleted (null) */
        void report(String line);
        boolean save(String state);
        /** the app's own memory of recipe and edits, to put back at the end */
        Map<String, String> memory();
        void remember(Map<String, String> memory);
    }

    static final String FILE = "SELFTEST.TXT", STATE = "selftest.txt", STATE_NEW = "selftest.new";   // 8.3: the card takes no longer names
    static final int FORMAT = 1;
    /** what {@link #tick} returns when an answer or a power cycle is waited for, and when the test is over */
    static final int WAIT = -1, OVER = -2;
    static final int UI_MS = 120, POLL_MS = 250, SETTLE_MS = 1500, RETRY_MS = 1000, LUT_TRIES = 8, POLLS = 240;

    // ------------------------------------------------------------ the steps
    /** a tab to walk is "tab <tab> <group>", a look "look <name>" */
    static final String START = "start", DISCARD = "discard", SAVE_NEW = "save-new", FILE_LUT = "file-lut", OFF = "power-off", AFTER_OFF = "after-off",
            BATTERY = "battery", AFTER_BATTERY = "after-battery", RESET = "reset", KEEP = "keep-recipe", RESTORE = "restore", DONE = "done";

    /** {@code names}: only what tells whether Studio can name a photo by its look */
    static List<String> steps(boolean names) {
        List<String> s = new ArrayList<String>();
        s.add(START);
        if (names) {
            s.add(KEEP); s.add("look all"); s.add(BATTERY); s.add(AFTER_BATTERY); s.add("look plain-again"); s.add(RESTORE); s.add(DONE);
            return s;
        }
        for (int t = 0; t < EditPage.TABS; t++) {
            int groups = t == EditPage.MIXER ? LutMix.BANDS : t == EditPage.GRADING ? EditPage.GROUP_BLEND + 1 : 1;
            for (int g = 0; g < groups; g++) s.add("tab " + t + " " + g);
        }
        s.add(DISCARD); s.add(SAVE_NEW); s.add(FILE_LUT);
        for (String l : new String[] { "plain", "mixer", "grading", "lut", "all" }) s.add("look " + l);
        s.add(OFF); s.add(AFTER_OFF); s.add(BATTERY); s.add(AFTER_BATTERY); s.add(RESET);
        s.add("look plain-again");
        s.add(RESTORE); s.add(DONE);
        return s;
    }

    // ------------------------------------------------------------ the looks
    /** the rows every photo is taken with, the chart shots' neutral ones, and {@code name}'s mixer and grading in them */
    static int[] rows(String name) {
        int[] r = new int[Params.N], mix = new int[LutMix.COUNT], grade = LutGrade.none();
        LutChart.neutral(r);
        boolean all = name.equals("all");
        if (all || name.equals("mixer")) {
            mix[LutMix.index(0, LutMix.HUE)] = 20;
            mix[LutMix.index(3, LutMix.SAT)] = -LutMix.SAT_MAX;
            mix[LutMix.index(5, LutMix.LUM)] = 15;
        }
        if (all || name.equals("grading")) {
            grade[LutGrade.index(LutGrade.SHADOWS, LutGrade.HUE)] = 220;
            grade[LutGrade.index(LutGrade.SHADOWS, LutGrade.SAT)] = 100;
            grade[LutGrade.index(LutGrade.HIGHLIGHTS, LutGrade.HUE)] = 40;
            grade[LutGrade.index(LutGrade.HIGHLIGHTS, LutGrade.SAT)] = 100;
            grade[LutGrade.index(LutGrade.MIDTONES, LutGrade.HUE)] = 130;
            grade[LutGrade.index(LutGrade.MIDTONES, LutGrade.SAT)] = 100;
            grade[LutGrade.index(LutGrade.SHADOWS, LutGrade.LUM)] = 30;
            grade[LutGrade.index(LutGrade.HIGHLIGHTS, LutGrade.LUM)] = -30;
        }
        LutLook.Cube c = cube(name);
        Params.putLut(new LutLook(mix, grade, c, c == null ? LutLook.STRENGTH_MAX : 80), r);
        return r;
    }

    /** the LUT of the looks that have one: blue against yellow held back, red against green pushed, a little contrast */
    static LutLook.Cube cube(String name) {
        if (!name.equals("lut") && !name.equals("all")) return null;
        byte[] t = new byte[LutModel.BYTES];
        for (int n = 0; n < LutModel.PLANE; n++) {
            int y = n / (LutModel.C_NODES * LutModel.C_NODES), cb = n / LutModel.C_NODES % LutModel.C_NODES, cr = n % LutModel.C_NODES;
            t[n] = (byte) (8 * (y - 2));
            t[LutModel.PLANE + n] = (byte) (-14 * (cb - 4));
            t[2 * LutModel.PLANE + n] = (byte) (11 * (cr - 4));
        }
        return new LutLook.Cube(t, "Self test");
    }

    static LutLook look(String name) { return Params.lut(rows(name), cube(name)); }

    // ------------------------------------------------------------ the state
    private boolean names;
    private List<String> steps = steps(false);
    /** the recipe the short test leaves on the card, with the look of its photos, for Studio to name them by */
    static final String KEPT = "Photo test";
    private int at;
    private int phase, tries, polls;
    int passed, failed;
    /** the kernel's boot id when a power cycle was asked for; whether the last one was only a sleep */
    private String boot = "";
    boolean slept;
    /** the app was left before the camera went out; and the battery came out without that, once already */
    private boolean left, hasty;
    /** the owner's settings, from before the first change */
    private int[] ownRows;
    private LutLook.Cube ownCube;
    private Map<String, String> ownMemory = new LinkedHashMap<String, String>();
    /** a recipe the test made and has not deleted */
    private String made = "";
    private boolean stopped;

    String step() { return steps.get(at); }
    boolean waits() { return step().equals(OFF) || step().equals(BATTERY); }
    boolean asks() { return waits() || step().equals(START) || step().equals(DONE); }
    int number() { return at + 1; }
    int count() { return steps.size(); }

    private void go(String step) { at = steps.indexOf(step); phase = 0; tries = 0; polls = 0; }
    private void next(App a) { go(steps.get(at + 1)); a.save(text()); }

    /** the state file */
    String text() {
        StringBuilder s = new StringBuilder("format: " + FORMAT + "\ntest: " + (names ? "names" : "all") + "\nstep: " + step() + "\nleft: " + left + "\nhasty: " + hasty + "\nboot: " + boot + "\npassed: " + passed + "\nfailed: " + failed + "\nstopped: " + stopped
                + "\nmade: " + made + "\nrows: " + Params.rowsText(ownRows) + "\ncube: " + (ownCube == null ? "" : ownCube.text()) + "\n");
        for (Map.Entry<String, String> e : ownMemory.entrySet()) s.append("memory-").append(e.getKey()).append(": ").append(e.getValue()).append('\n');
        return s.toString();
    }

    /** the state file's format: 1 when it names none, -1 when it is no number */
    static int format(String text) {
        String f = fields(text).get("format");
        try { return f == null ? 1 : Integer.parseInt(f); } catch (NumberFormatException e) { return -1; }
    }

    /** a test read back, or null when the file is damaged or a newer app's */
    static SelfTest parse(String text) {
        if (text == null || format(text) != FORMAT) return null;
        Map<String, String> kv = fields(text);
        SelfTest t = new SelfTest();
        t.names = "names".equals(kv.get("test")); t.steps = steps(t.names);
        t.at = t.steps.indexOf(kv.get("step"));
        t.ownRows = Params.rowsFrom(kv.get("rows"));
        if (t.at < 0 || t.ownRows == null) return null;
        String c = kv.get("cube");
        t.ownCube = LutLook.Cube.from(c);
        if (t.ownCube == null && c != null && c.length() > 0) return null;
        t.left = "true".equals(kv.get("left")); t.hasty = "true".equals(kv.get("hasty"));
        t.stopped = "true".equals(kv.get("stopped"));
        t.boot = or(kv.get("boot")); t.made = or(kv.get("made"));
        try { t.passed = Integer.parseInt(kv.get("passed")); t.failed = Integer.parseInt(kv.get("failed")); } catch (NumberFormatException e) { return null; }
        for (Map.Entry<String, String> e : kv.entrySet()) if (e.getKey().startsWith("memory-")) t.ownMemory.put(e.getKey().substring(7), e.getValue());
        return t;
    }

    private static String or(String s) { return s == null ? "" : s; }

    private static Map<String, String> fields(String text) {
        Map<String, String> kv = new LinkedHashMap<String, String>();
        for (String line : text.split("\n")) {
            int c = line.indexOf(": ");
            if (c > 0) kv.put(line.substring(0, c), line.substring(c + 2));
            else if (line.endsWith(":")) kv.put(line.substring(0, line.length() - 1), "");
        }
        return kv;
    }

    /** an opening that found the state file: after a power cycle the test goes on, anything else puts the settings back */
    void opened(App a) {
        String now = a.bootId();
        slept = false;
        if (step().equals(OFF)) {
            a.report("info " + OFF + ": " + (now.equals(boot) ? "the camera slept (same boot)" : "the camera started again"));
            next(a);
        } else if (step().equals(BATTERY)) {
            if (now.equals(boot)) slept = true;
            else if (left || hasty) next(a);
            else {                                               // the camera saved nothing: its old settings are back, not the look
                a.report("info " + BATTERY + ": the battery came out before the camera was off, so it had saved nothing; once more");
                hasty = true;
                go("look all"); a.save(text());
            }
        } else if (!step().equals(RESTORE) && !step().equals(DONE)) {
            check(a, step(), "the app was left or stopped working here");
            stopped = true;
            go(RESTORE); a.save(text());
        }
    }

    /** the app is being left */
    void leaving(App a) { if (waits()) { left = true; a.save(text()); } }

    /** MENU, or Stop: straight to putting the settings back */
    void stop(App a) {
        if (step().equals(START)) { go(DONE); at = -1; return; }
        if (step().equals(RESTORE) || step().equals(DONE)) return;
        a.report("info stopped at " + step());
        stopped = true;
        go(RESTORE); a.save(text());
    }

    /** the answer to the question on screen: at the start, which test; else its only option */
    void answered(App a, int option) {
        if (step().equals(START)) {
            names = option == NAMES; steps = steps(names);
            ownRows = a.stored().clone(); ownCube = a.storedCube(); ownMemory = new LinkedHashMap<String, String>(a.memory());
            if (!a.save(text())) { a.report("FAIL start: the card took no state file"); at = -1; return; }   // no way back, no test
            next(a);
        } else if (waits()) stop(a);
        else at = -1;
    }

    boolean over() { return at < 0; }

    /** a step that threw; false when putting the settings back is what threw: the state file stays, and the next opening tries again */
    boolean threw(App a, Throwable t) {
        check(a, step(), String.valueOf(t));
        if (step().equals(RESTORE)) return false;
        stop(a);
        return true;
    }

    /** the head of SELFTEST.TXT */
    static String header(String version, String body, String when) {
        return "format: " + FORMAT + "\n# Recipe Lab self test " + version + "  ·  " + body + "  ·  " + when + "\n# next: python3 tools/selftest-check.py <card>\n";
    }

    // ------------------------------------------------------------ on screen (English only)
    static String title() { return "Self test"; }
    static String startBody() {
        return "Photo names: 3 photos of anything colourful, one battery pull, about 3 minutes.\n"
                + "Everything: colour chart filling the frame, tripod, mode M, fixed ISO, 8 photos, two power cycles.\n"
                + "Single shooting, manual focus. Your settings go back at the end. MENU stops it.";
    }
    String body() {
        if (step().equals(START)) return startBody();
        if (step().equals(OFF)) return "Turn the camera off, wait 10 seconds, turn it on and open Recipe Lab. Don't move the camera.";
        if (step().equals(BATTERY)) return (slept ? "It only slept: the battery has to come out. " : hasty ? "Last time the battery came out before the camera was off. " : "")
                + "Turn the camera off with its power switch and wait 10 seconds. Then take the battery out for 10 seconds, put it back, turn it on, wait 20 seconds" + (names ? "" : ", frame the chart as before") + " and open Recipe Lab.";
        return (stopped ? "Stopped. " : "Finished. ") + passed + " passed, " + failed + " failed. Your settings are back. See RECIPLAB/" + FILE
                + (names && !stopped ? ". The recipe " + KEPT + " stays, for Studio to name the photos by: delete it later." : "");
    }
    static final int NAMES = 0, EVERYTHING = 1;
    String[] options() { return step().equals(START) ? new String[] { "Photo names", "Everything", "Cancel" } : waits() ? new String[] { "Stop the test" } : new String[] { "OK" }; }
    String progress() { return "Self test " + number() + " / " + count() + "  ·  " + step() + "   —   MENU stops"; }

    // ------------------------------------------------------------ the work
    /** one piece of the test; the milliseconds until the next call, {@link #WAIT} or {@link #OVER} */
    int tick(App a) {
        if (over()) return OVER;
        if (asks()) {
            if (waits()) { boot = a.bootId(); left = false; a.save(text()); }
            else if (step().equals(DONE)) a.save(null);
            return WAIT;
        }
        if (!a.ready()) {
            if (++polls < POLLS) return POLL_MS;
            if (!step().equals(RESTORE)) { check(a, step(), "no live view, or the card cannot be written"); stopped = true; go(RESTORE); }
        }
        String s = step();
        if (s.startsWith("tab ")) { String[] p = s.split(" "); return ui(a, walk(a, Integer.parseInt(p[1]), Integer.parseInt(p[2]))); }
        if (s.equals(DISCARD)) return ui(a, discard(a));
        if (s.equals(SAVE_NEW)) return ui(a, saveNew(a));
        if (s.equals(KEEP)) return ui(a, keepRecipe(a));
        if (s.equals(FILE_LUT)) return ui(a, fileLut(a));
        if (s.startsWith("look ")) return look(a, s.substring(5), true);
        if (s.equals(AFTER_OFF) || s.equals(AFTER_BATTERY)) return look(a, "all", false);
        if (s.equals(RESET)) return reset(a);
        return restore(a);
    }

    private int ui(App a, String wrong) { check(a, step(), wrong); next(a); return UI_MS; }

    /** {@code wrong} null: passed */
    private void check(App a, String what, String wrong) {
        if (wrong == null) passed++; else failed++;
        a.report((wrong == null ? "PASS " : "FAIL ") + what + (wrong == null ? "" : ": " + wrong));
    }

    /** the Factory recipe on screen with the neutral values of a photo, and {@code cube} beside them */
    private static void begin(App a, String look) { a.home(); a.stage(rows(look), cube(look)); }

    /** DOWN to the tabs, then RIGHT to {@code tab}; null, or what did not happen */
    private static String toTab(App a, int tab) {
        for (int i = 0; i < 3 && a.line() != Params.LINE_TABS; i++) a.key(Keys.K_DOWN);
        if (a.line() != Params.LINE_TABS) return "DOWN did not reach the tabs";
        if (a.page().on() != EditPage.ON_TAB) return "the tabs did not open on a tab";
        for (int i = 0; i < EditPage.TABS && a.page().tab() != tab; i++) a.key(Keys.K_RIGHT);
        return a.page().tab() == tab ? null : "RIGHT did not reach the tab";
    }

    /** a tab, or one of its groups: every setting changed with a key and put back with trash, then MENU back out */
    static String walk(App a, int tab, int group) {
        begin(a, tab == EditPage.LUT ? "lut" : "plain");
        String no = toTab(a, tab);
        if (no != null) return no;
        EditPage p = a.page();
        a.key(Keys.K_DOWN);
        if (p.groups() > 0) {
            for (int i = 0; i < p.groups() && p.group() != group; i++) a.key(Keys.K_RIGHT);
            if (p.group() != group) return "RIGHT did not reach the group";
            a.key(Keys.K_DOWN);
        }
        if (p.on() != EditPage.ON_VALUE) return "DOWN did not reach the settings";
        for (int i = 0; i < 40 && p.item(a.edit()) > 0; i++) a.key(Keys.K_UP);   // the tab remembers its place
        if (p.on() != EditPage.ON_VALUE) return "UP left the settings";
        int quality = a.edit()[Params.R_QUAL];
        for (int i = 0; i < p.rows(a.edit()).length; i++) {
            if (i > 0) a.key(Keys.K_DOWN);
            int row = p.rows(a.edit())[i];
            if (p.item(a.edit()) != i) return "DOWN did not reach row " + row;
            if (row == Params.R_QUAL) break;                      // a change there is remembered as the owner's choice
            int[] was = a.edit().clone(), want = was.clone();
            a.key(Keys.K_RIGHT);
            if (same(was, a.edit())) a.key(Keys.K_LEFT);          // at the top of its range already
            if (same(was, a.edit())) return "row " + row + " did not change";
            Params.reset(want, row, quality);
            a.key(Keys.K_DELETE);
            if (row != Params.R_LOOK && a.edit()[row] != want[row]) return "trash left row " + row + " at " + a.edit()[row] + ", not " + want[row];
            if (row == Params.R_LOOK && a.edit()[Params.R_PE] != 0) return "trash left the effect on";
        }
        for (int i = 0; i < 2 && p.on() != EditPage.ON_TAB; i++) a.key(Keys.K_MENU);
        if (p.on() != EditPage.ON_TAB) return "MENU did not come back to the tab";
        return a.line() == Params.LINE_TABS ? null : "MENU left the tabs";
    }

    private static boolean same(int[] a, int[] b) { return java.util.Arrays.equals(a, b); }

    /** changes Red's hue in the mixer with keys, then goes up to an edit button and presses it */
    private static String editThenPress(App a, int action) {
        begin(a, "plain");
        String no = toTab(a, EditPage.MIXER);
        if (no != null) return no;
        a.key(Keys.K_DOWN);
        for (int i = 0; i < LutMix.BANDS && a.page().group() != 0; i++) a.key(Keys.K_RIGHT);
        a.key(Keys.K_DOWN);
        for (int i = 0; i < 40 && a.page().item(a.edit()) > 0; i++) a.key(Keys.K_UP);
        for (int i = 0; i < 3; i++) a.key(Keys.K_RIGHT);
        if (a.edit()[Params.R_MIX0] != 3) return "the mixer did not change";
        a.key(Keys.K_MENU); a.key(Keys.K_MENU); a.key(Keys.K_UP);
        if (a.line() != Params.LINE_ACTIONS) return "UP did not reach the buttons";
        int[] acts = a.actions();
        for (int i = 0; i < acts.length && acts[a.action()] != action; i++) a.key(Keys.K_RIGHT);
        if (acts.length == 0 || acts[a.action()] != action) return "the button is not there";
        a.key(Keys.K_ENTER);
        return null;
    }

    static String discard(App a) {
        String no = editThenPress(a, CustomRecipes.EDIT_DISCARD);
        if (no != null) return no;
        if (!a.asking()) return "Discard did not ask";
        for (int i = 0; i < 2 && a.answer() != CustomRecipes.DISCARD; i++) a.key(Keys.K_RIGHT);
        a.key(Keys.K_ENTER);
        if (a.asking()) return "the question stayed";
        return a.edited() ? "the edits are still there" : null;
    }

    private String saveNew(App a) {
        String no = editThenPress(a, CustomRecipes.EDIT_COPY);
        if (no != null) return no;
        String name = a.naming();
        if (name == null) return "Save as new did not ask for a name";
        LutLook want = Params.lut(a.edit(), a.editCube());
        made = name; a.save(text());                             // known before it exists, so it never stays behind
        a.key(Keys.K_UP); a.key(Keys.K_LEFT); a.key(Keys.K_ENTER);   // from A up and round to OK
        if (a.naming() != null) return "OK did not take the name";
        if (a.asksQuality()) a.key(Keys.K_ENTER);
        Recipes.Recipe r = a.custom(name);
        if (r == null) return "the recipe is not on the card";
        if (!want.equals(r.lut)) return "the recipe came back with another mixer: " + r.lut;
        if (!want.equals(Params.lut(a.stored(), a.storedCube()))) return "the look was not stored in the camera";
        return deleteMade(a);
    }

    private String fileLut(App a) {
        String name = "Self test";
        for (int i = 2; a.custom(name) != null; i++) name = "Self test " + i;   // an owner's own stays
        made = name; a.save(text());
        String no = a.keep(name, rows("all"), cube("all"));
        if (no != null) return no;
        Recipes.Recipe r = a.custom(name);
        if (r == null) return "the recipe is not on the card";
        if (!look("all").equals(r.lut)) return "the recipe came back with another look";
        return deleteMade(a);
    }

    private static String keepRecipe(App a) {
        String name = KEPT;
        for (int i = 2; a.custom(name) != null; i++) {
            if (look("all").equals(a.custom(name).lut)) return null;   // from an earlier run
            name = KEPT + " " + i;
        }
        String no = a.keep(name, rows("all"), cube("all"));
        if (no != null) return no;
        return a.custom(name) == null ? "the recipe is not on the card" : null;
    }

    /** PROFILES.TXT says {@code name}'s look; null, or what it says */
    private static String sameLogged(App a, String name, boolean now) {
        String want = LutOn.fingerprint(look(name)), got = a.logged(now);
        return want.equals(got) ? null : "PROFILES.TXT says " + (got.length() == 0 ? "nothing" : got) + ", not " + want;
    }

    private String deleteMade(App a) {
        if (made.length() == 0) return null;
        String no = a.custom(made) == null ? null : a.delete(made);
        if (no == null && a.custom(made) != null) no = "still there";
        if (no != null) return "could not delete " + made + ": " + no;
        made = ""; a.save(text());
        return null;
    }

    /** a look stored, confirmed in the camera and photographed; {@code store} false: it should be there already */
    private int look(App a, String name, boolean store) {
        String s = step();
        if (phase == 0) {
            if (store) { begin(a, name); a.apply(); }
            else {
                check(a, s + " stored", sameStored(a, name));
                check(a, s + " in the log at power-on", sameLogged(a, name, false));   // before anything here brings it up to date
                check(a, s + " in the camera's saved table", a.saved(look(name)));
            }
            phase = store ? 1 : 2; polls = 0; tries = 0;
            return POLL_MS;
        }
        if (phase == 1) {
            Integer wait = settled(a);
            if (wait != null) return wait;
            check(a, s + " stored", sameStored(a, name));
            phase = 2;
        }
        if (phase == 2) { a.read(look(name)); phase = 3; polls = 0; return POLL_MS; }
        if (phase == 3) {
            String got = a.readAnswer();
            if (got == null && ++polls < POLLS) return POLL_MS;
            String want = look(name).neutral() ? "LUT READ stock" : "LUT READ mix";
            check(a, s + " in the camera", want.equals(got) ? null : "the helper says " + got);
            String saved = store ? a.saved(look(name)) : null;
            if (store) a.report("info " + s + ": the saved table " + (saved == null ? "has it at once" : "does not have it yet: " + saved));
            check(a, s + " in the log", sameLogged(a, name, true));   // what Studio will name the next photo by
            phase = 4;
            return SETTLE_MS;
        }
        if (phase == 4) {
            try { a.shoot("self test, " + s); } catch (RuntimeException e) { check(a, s + " photo", String.valueOf(e.getMessage())); next(a); return UI_MS; }
            phase = 5; polls = 0;
            return SETTLE_MS;
        }
        String jpg = a.photo();
        if (jpg == null && ++polls < POLLS) return POLL_MS;
        boolean ok = jpg != null && jpg.length() > 0;
        if (ok) a.report("photo " + s.replace("look ", "") + " " + LutLook.base64(look(name).delta()) + " " + jpg);
        check(a, s + " photo", ok ? null : "no new JPEG on the card");
        next(a);
        return RETRY_MS;                                         // the camera rebuilds nothing right after a capture
    }

    /** waits for the helper, and asks again while live view did not take the look; null when it settled or gave up */
    private Integer settled(App a) {
        if (a.asksQuality()) { a.key(Keys.K_ENTER); return POLL_MS; }
        if (a.busy() && ++polls < POLLS) return POLL_MS;
        if (a.lutTaken() || ++tries >= LUT_TRIES) {
            if (!a.lutTaken()) a.report("info " + step() + ": live view did not take the look in " + LUT_TRIES + " tries");
            return null;
        }
        a.lutAgain();
        return RETRY_MS;
    }

    private static String sameStored(App a, String name) {
        return Params.sameLook(rows(name), cube(name), a.stored(), a.storedCube()) ? null : "the camera holds " + CardLog.state(a.stored(), a.storedCube());
    }

    /** Reset from the app menu's question: the camera's own colours, whatever was stored */
    private int reset(App a) {
        if (phase == 0) {
            a.home(); a.askReset();
            if (!a.asking()) { check(a, RESET, "Reset did not ask"); next(a); return UI_MS; }
            for (int i = 0; i < 2 && a.answer() != 0; i++) a.key(Keys.K_LEFT);
            a.key(Keys.K_ENTER);
            phase = 1; polls = 0;
            return POLL_MS;
        }
        if (phase == 1) {
            Integer wait = settled(a);
            if (wait != null) return wait;
            check(a, RESET + " stored", a.storedCube() == null && Params.lut(a.stored(), null).neutral() ? null : "a mixer, grade or LUT is still stored");
            a.read(LutLook.NONE); phase = 2; polls = 0;
            return POLL_MS;
        }
        String got = a.readAnswer();
        if (got == null && ++polls < POLLS) return POLL_MS;
        check(a, RESET + " in the camera", "LUT READ stock".equals(got) ? null : "the helper says " + got);
        next(a);
        return UI_MS;
    }

    /** the owner's settings back, a leftover recipe deleted */
    private int restore(App a) {
        if (phase == 0) {
            a.home(); a.stage(ownRows, ownCube); a.apply();
            phase = 1; polls = 0; tries = 0;
            return POLL_MS;
        }
        if (phase == 1) {
            Integer wait = settled(a);
            if (wait != null) return wait;
            check(a, RESTORE + " stored", Params.sameLook(ownRows, ownCube, a.stored(), a.storedCube()) && ownRows[Params.R_QUAL] == a.stored()[Params.R_QUAL]
                    ? null : "the camera holds " + CardLog.state(a.stored(), a.storedCube()) + "  ·  before the test: " + CardLog.state(ownRows, ownCube));
            a.read(Params.lut(ownRows, ownCube)); phase = 2; polls = 0;
            return POLL_MS;
        }
        String got = a.readAnswer();
        if (got == null && ++polls < POLLS) return POLL_MS;
        check(a, RESTORE + " in the camera", (Params.lut(ownRows, ownCube).neutral() ? "LUT READ stock" : "LUT READ mix").equals(got) ? null : "the helper says " + got);
        check(a, "recipes left behind", deleteMade(a));
        a.remember(ownMemory);
        a.report("ended " + (stopped ? "stopped" : "complete") + "  ·  " + passed + " passed, " + failed + " failed");
        go(DONE);
        return UI_MS;
    }
}
