package com.voxivoid.recipelab;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The self test against a stand-in camera made of the app's real tabs, rows and buttons: it passes on a right one and names what is wrong on each broken one. */
class SelfTestTest {
    /** what MainActivity does, without Android; the public fields break one thing each */
    static class Fake implements SelfTest.App {
        final EditPage page = new EditPage();
        int line, action, prompt = -1, answer;                   // prompt: 0 reset, 1 discard
        int[] edit = new int[Params.N], cur = new int[Params.N];
        LutLook.Cube editCube, curCube;
        LutLook lut = LutLook.NONE;
        String naming, state, answered, boot = "boot-1";
        Map<String, Recipes.Recipe> customs = new HashMap<String, Recipes.Recipe>();
        Map<String, String> memory = new LinkedHashMap<String, String>();
        List<String> report = new ArrayList<String>();
        int photos, again, deadKey = -1;
        boolean ready = true, saves = true, discards = true, keepsLut = true, storesTone = true, takesLut = true, camera = true, deletes = true, losesCube;

        Fake() { Params.stage(Recipes.ALL[5], cur); cur[Params.R_QUAL] = Params.Q_RAWJPG; memory.put("customRecipe", "Mine: warm"); memory.put("recipe", "5"); }

        Recipes.Recipe factory() { return Recipes.ALL[Recipes.FACTORY]; }
        public void home() { prompt = -1; naming = null; line = Params.LINE_RECIPE; action = 0; page.home(); editCube = Params.stage(factory(), edit); }
        public EditPage page() { return page; }
        public int line() { return line; }
        public int[] edit() { return edit; }
        public LutLook.Cube editCube() { return editCube; }
        public int[] stored() { return cur; }
        public LutLook.Cube storedCube() { return curCube; }
        public boolean edited() { int[] f = new int[Params.N]; LutLook.Cube c = Params.stage(factory(), f); return !Params.sameLook(f, c, edit, editCube); }
        public int[] actions() { return edited() ? CustomRecipes.editActions(false, false) : new int[0]; }
        public int action() { return action; }
        public boolean asking() { return prompt >= 0; }
        public int answer() { return answer; }
        public boolean asksQuality() { return false; }
        public String naming() { return naming; }
        public Recipes.Recipe custom(String name) { return customs.get(name); }
        public String keep(String name, int[] rows, LutLook.Cube cube) { customs.put(name, CustomRecipes.recipe(name, rows, losesCube ? null : cube)); return null; }
        public String delete(String name) { if (deletes) customs.remove(name); return deletes ? null : "read-only"; }
        public void stage(int[] rows, LutLook.Cube cube) { System.arraycopy(rows, 0, edit, 0, Params.N); editCube = cube; }
        public void apply() {
            int tone = cur[Params.R_TONE0];
            System.arraycopy(edit, 0, cur, 0, Params.N); curCube = editCube;
            if (!storesTone) cur[Params.R_GRADE0] = tone;
            if (takesLut) lut = Params.lut(edit, editCube);
        }
        public void askReset() { prompt = 0; answer = 1; }
        public boolean ready() { return ready; }
        public boolean busy() { return false; }
        public boolean lutTaken() { return lut.equals(Params.lut(edit, editCube)); }
        public void lutAgain() { again++; }
        public void read(LutLook look) { answered = lut.neutral() ? "LUT READ stock" : lut.equals(look) ? "LUT READ mix" : "LUT READ other"; }
        public String readAnswer() { return answered; }
        String log = "", bootLog, table;                         // what PROFILES.TXT says; what power-on writes into it; why the saved table is not read
        boolean logs = true;
        List<String> shotLogs = new ArrayList<String>();
        public String logged(boolean now) { if (now && logs) log = LutOn.fingerprint(lut); return log; }
        public String saved(LutLook look) { return table != null ? table : lut.equals(look) ? null : "another"; }
        public void shoot(String what) { photos++; shotLogs.add(log); }
        public String photo() { return camera ? "DCIM/100MSDCF/DSC0000" + photos + ".JPG" : null; }
        public String bootId() { return boot; }
        public void report(String l) { report.add(l); }
        public boolean save(String s) { if (saves) state = s; return saves; }
        public Map<String, String> memory() { return new LinkedHashMap<String, String>(memory); }
        public void remember(Map<String, String> m) { memory = new LinkedHashMap<String, String>(m); }
        void storeFactory() { home(); apply(); memory.put("customRecipe", "gone"); }

        public void key(int sc) {
            if (sc == deadKey) return;
            if (prompt >= 0) {
                if (sc == Keys.K_LEFT || sc == Keys.K_RIGHT) answer = 1 - answer;
                if (sc == Keys.K_ENTER) { int p = prompt; prompt = -1; if (answer == 0) { if (p == 0) storeFactory(); else if (discards) editCube = Params.stage(factory(), edit); } }
                return;
            }
            if (naming != null) {
                if (sc == Keys.K_ENTER) { keep(naming, edit, editCube); naming = null; apply(); }
                return;
            }
            if (line == Params.LINE_TABS && page.key(sc, edit, editCube, Params.Q_FINE) != EditPage.PASS) return;
            if (sc == Keys.K_UP || sc == Keys.K_DOWN) {
                line = Params.nextLine(line, sc == Keys.K_DOWN ? 1 : -1, edited()); action = 0;
                if (line == Params.LINE_TABS) page.home();
            } else if (line == Params.LINE_ACTIONS && sc == Keys.K_RIGHT) action = (action + 1) % actions().length;
            else if (line == Params.LINE_ACTIONS && sc == Keys.K_ENTER) {
                if (actions()[action] == CustomRecipes.EDIT_DISCARD) { prompt = 1; answer = CustomRecipes.DISCARD_DEFAULT; }
                if (actions()[action] == CustomRecipes.EDIT_COPY) naming = "Untitled";
            } else if (sc == Keys.K_MENU) throw new IllegalStateException("MENU left the app");
        }
    }

    private static final int END = 20000;

    /** ticks until a question, or the end */
    private static int run(SelfTest t, Fake a) {
        for (int i = 0; i < END; i++) { int ms = t.tick(a); if (ms < 0) return ms; }
        throw new AssertionError("never ends, at " + t.step());
    }
    private static SelfTest start(Fake a) {
        SelfTest t = new SelfTest();
        assertEquals(SelfTest.WAIT, run(t, a));
        t.answered(a, SelfTest.EVERYTHING);
        return t;
    }
    /** the app opened again: everything in memory is gone but what the state file says */
    private static SelfTest reopen(Fake a) { SelfTest t = SelfTest.parse(a.state); assertNotNull(t); t.opened(a); return t; }

    /** the whole test, power cycles included */
    private static SelfTest whole(Fake a) {
        SelfTest t = start(a);
        run(t, a); assertEquals(SelfTest.OFF, t.step());
        t = reopen(a);
        run(t, a); assertEquals(SelfTest.BATTERY, t.step()); t.leaving(a);
        a.boot = "boot-2";
        if (!a.keepsLut) a.lut = LutLook.NONE;
        t = reopen(a);
        run(t, a); assertEquals(SelfTest.DONE, t.step());
        return t;
    }
    /** the short test, its battery pull included */
    private static SelfTest names(Fake a) {
        SelfTest t = new SelfTest();
        assertEquals(SelfTest.WAIT, run(t, a)); t.answered(a, SelfTest.NAMES);
        run(t, a); assertEquals(SelfTest.BATTERY, t.step()); t.leaving(a);
        a.boot += "x";
        if (a.bootLog != null) a.log = a.bootLog;
        t = reopen(a);
        run(t, a); assertEquals(SelfTest.DONE, t.step());
        return t;
    }
    private static List<String> fails(Fake a) { List<String> f = new ArrayList<String>(); for (String l : a.report) if (l.startsWith("FAIL")) f.add(l); return f; }

    @Test void aRightAppPassesAndGetsItsSettingsBack() {
        Fake a = new Fake();
        int[] rows = a.cur.clone(); Map<String, String> memory = a.memory();
        LutLook.Cube own = SelfTest.cube("lut"); a.curCube = own; rows[Params.R_STRENGTH] = a.cur[Params.R_STRENGTH] = 40; a.lut = Params.lut(a.cur, own);
        SelfTest t = whole(a);
        assertEquals(new ArrayList<String>(), fails(a));
        assertEquals(0, t.failed);
        assertArrayEquals(rows, a.cur); assertEquals(own, a.curCube);
        assertEquals(memory, a.memory); assertTrue(a.customs.isEmpty()); assertNull(a.state, "the state file is gone");
        assertEquals(8, a.photos);
        assertTrue(t.body().contains("Finished") && t.body().contains("0 failed"), t.body());
    }

    @Test void everyTabAndGroupIsWalkedAndEveryPhotoIsListedWithItsTable() {
        Fake a = new Fake(); whole(a);
        for (int tab = 0; tab < EditPage.TABS; tab++) assertTrue(a.report.contains("PASS tab " + tab + " 0"), "tab " + tab);
        assertTrue(a.report.contains("PASS tab " + EditPage.MIXER + " 7") && a.report.contains("PASS tab " + EditPage.GRADING + " 4"));
        List<String> names = new ArrayList<String>();
        for (String l : a.report) if (l.startsWith("photo ")) {
            String[] p = l.split(" ");
            assertEquals(4, p.length); assertEquals(LutModel.BYTES, LutLook.unBase64(p[2]).length); names.add(p[1]);
        }
        assertEquals(java.util.Arrays.asList("plain", "mixer", "grading", "lut", "all", "after-off", "after-battery", "plain-again"), names);
    }

    @Test void theLooksAreFiveDifferentTables() {
        java.util.Set<String> seen = new java.util.HashSet<String>();
        for (String l : new String[] { "plain", "mixer", "grading", "lut", "all" }) seen.add(LutLook.base64(SelfTest.look(l).delta()));
        assertEquals(5, seen.size());
        assertTrue(SelfTest.look("plain").neutral());
    }

    @Test void whatIsBrokenIsNamed() {
        String[][] cases = { { "discard", "FAIL discard" }, { "tone", "FAIL look grading stored" }, { "lut", "FAIL look mixer in the camera" }, { "cube", "FAIL file-lut" },
                { "battery", "FAIL after-battery in the camera" }, { "photo", "FAIL look plain photo" }, { "delete", "FAIL save-new: could not delete" }, { "trash", "FAIL tab 0 0: trash" } };
        for (String[] c : cases) {
            Fake a = new Fake();
            if (c[0].equals("discard")) a.discards = false;
            if (c[0].equals("tone")) a.storesTone = false;
            if (c[0].equals("lut")) a.takesLut = false;
            if (c[0].equals("cube")) a.losesCube = true;
            if (c[0].equals("battery")) a.keepsLut = false;
            if (c[0].equals("photo")) a.camera = false;
            if (c[0].equals("delete")) a.deletes = false;
            if (c[0].equals("trash")) a.deadKey = Keys.K_DELETE;
            SelfTest t = whole(a);
            assertTrue(t.failed > 0 && fails(a).toString().contains(c[1]), c[0] + ": " + fails(a));
        }
    }

    @Test void aDeadKeyFailsAndNeverHangs() {
        for (int k : new int[] { Keys.K_UP, Keys.K_DOWN, Keys.K_LEFT, Keys.K_RIGHT, Keys.K_ENTER, Keys.K_MENU, Keys.K_DELETE }) {
            Fake a = new Fake(); a.deadKey = k;
            if (k == Keys.K_LEFT) continue;                       // RIGHT alone reaches everything
            assertTrue(whole(a).failed > 0, "key " + k);
        }
    }

    @Test void aLookLiveViewDoesNotTakeIsAskedForAgainAndSaid() {
        Fake a = new Fake(); a.takesLut = false; whole(a);
        assertTrue(a.again >= SelfTest.LUT_TRIES - 1);
        assertTrue(a.report.toString().contains("live view did not take the look"));
    }

    @Test void stoppingOrACrashPutsTheSettingsBack() {
        for (int ticks = 1; ticks < 120; ticks += 7) for (boolean crash : new boolean[] { false, true }) {
            Fake a = new Fake(); int[] rows = a.cur.clone(); Map<String, String> memory = a.memory();
            SelfTest t = start(a);
            for (int i = 0; i < ticks && t.tick(a) >= 0; i++) { }
            if (t.waits()) t.answered(a, SelfTest.EVERYTHING); else if (crash) t = reopen(a); else t.stop(a);
            run(t, a);
            assertEquals(SelfTest.DONE, t.step());
            assertArrayEquals(rows, a.cur, "after " + ticks); assertEquals(memory, a.memory); assertTrue(a.customs.isEmpty());
            assertTrue(t.body().startsWith("Stopped"), t.body());
            t.answered(a, SelfTest.EVERYTHING); assertEquals(SelfTest.OVER, t.tick(a));
        }
    }

    @Test void theShortTestTakesThreePhotosAndChecksTheLogBeforeEach() {
        Fake a = new Fake(); int[] rows = a.cur.clone();
        SelfTest t = names(a);
        assertEquals(java.util.Collections.<String>emptyList(), fails(a));
        assertEquals(1, a.report.stream().filter(l -> l.equals("info look all: the saved table has it at once")).count());
        String all = LutOn.fingerprint(SelfTest.look("all"));
        assertEquals(java.util.Arrays.asList(all, all, "off"), a.shotLogs);
        assertArrayEquals(rows, a.cur);
        assertEquals(SelfTest.look("all"), a.customs.get(SelfTest.KEPT).lut, "left for Studio");
        assertTrue(t.body().contains(SelfTest.KEPT));
        names(a);
        assertEquals(1, a.customs.size(), "a second run keeps one recipe");
        a.customs.put(SelfTest.KEPT, CustomRecipes.recipe(SelfTest.KEPT, rows, null));
        names(a);
        assertEquals(2, a.customs.size(), "an owner's own recipe of that name stays");
        assertNull(a.customs.get(SelfTest.KEPT).lut);
    }

    @Test void aBatteryPulledWhileTheCameraIsOnIsDoneOnceMore() {
        Fake a = new Fake(); SelfTest t = new SelfTest();
        run(t, a); t.answered(a, SelfTest.NAMES); run(t, a);
        a.boot = "boot-2"; a.lut = LutLook.NONE;
        t = reopen(a); run(t, a);
        assertEquals(SelfTest.BATTERY, t.step()); assertEquals(2, a.photos);
        assertTrue(t.body().startsWith("Last time the battery"));
        a.boot = "boot-3";
        t = reopen(a); run(t, a);
        assertEquals(SelfTest.DONE, t.step(), "never a third time");
        assertEquals(java.util.Collections.<String>emptyList(), fails(a));
    }

    @Test void aSleepBeforeTheEarlyBatteryPullDoesNotHideIt() {
        Fake a = new Fake(); SelfTest t = new SelfTest();
        run(t, a); t.answered(a, SelfTest.NAMES); run(t, a); t.leaving(a);
        t = reopen(a); assertTrue(t.slept); run(t, a);           // only slept; opened again, and now the battery comes out
        a.boot = "boot-2"; a.lut = LutLook.NONE;
        t = reopen(a); run(t, a);
        assertTrue(t.body().startsWith("Last time the battery"), t.body());
    }

    @Test void theShortTestNamesWhatIsWrongWithTheLog() {
        Fake a = new Fake(); a.bootLog = ""; names(a);
        assertEquals(java.util.Arrays.asList("FAIL after-battery in the log at power-on: PROFILES.TXT says nothing, not " + LutOn.fingerprint(SelfTest.look("all"))), fails(a));
        a = new Fake(); a.table = "could not be read: x"; names(a);
        assertEquals(java.util.Arrays.asList("FAIL after-battery in the camera's saved table: could not be read: x"), fails(a));
        a = new Fake(); a.logs = false; names(a);
        assertEquals(4, fails(a).size(), fails(a).toString());
    }

    @Test void aSleepIsNotTheBatteryOut() {
        Fake a = new Fake(); SelfTest t = start(a); run(t, a); t = reopen(a); run(t, a);
        int photos = a.photos;
        t = reopen(a);
        assertEquals(SelfTest.WAIT, run(t, a)); assertEquals(SelfTest.BATTERY, t.step()); assertEquals(photos, a.photos);
        assertTrue(t.body().contains("only slept"));
    }

    @Test void withoutAStateFileNothingIsTouched() {
        Fake a = new Fake(); a.saves = false; int[] rows = a.cur.clone();
        SelfTest t = start(a);
        assertEquals(SelfTest.OVER, t.tick(a)); assertArrayEquals(rows, a.cur);
    }

    @Test void noLiveViewEndsWithTheSettingsBack() {
        Fake a = new Fake(); int[] rows = a.cur.clone(); SelfTest t = start(a);
        for (int i = 0; i < 30; i++) t.tick(a);
        a.ready = false; run(t, a);
        assertEquals(SelfTest.DONE, t.step()); assertArrayEquals(rows, a.cur); assertTrue(t.failed > 0);
    }

    @Test void anExceptionStopsButOneWhilePuttingBackLeavesTheStateFile() {
        Fake a = new Fake(); SelfTest t = start(a); t.tick(a);
        assertTrue(t.threw(a, new RuntimeException("x"))); assertEquals(SelfTest.RESTORE, t.step());
        assertFalse(t.threw(a, new RuntimeException("y"))); assertNotNull(a.state);
    }

    @Test void theStateFileRoundTripsAndANewerOneIsNotRead() {
        Fake a = new Fake(); a.curCube = SelfTest.cube("lut"); SelfTest t = start(a); run(t, a);
        assertEquals(a.state, SelfTest.parse(a.state).text());
        assertTrue(a.state.length() < CustomRecipes.MAX_BYTES, "MainActivity reads no more than that");
        assertNull(SelfTest.parse(a.state.replace("format: 1", "format: 2"))); assertEquals(2, SelfTest.format("format: 2\n"));
        assertNull(SelfTest.parse(a.state.replace("step: ", "step: x"))); assertNull(SelfTest.parse("")); assertNull(SelfTest.parse(null));
    }

    @Test void theFilesItWritesHaveNamesTheCardTakes() {
        for (String name : new String[] { SelfTest.FILE, SelfTest.STATE, SelfTest.STATE_NEW })
            assertTrue(name.matches("(?i)[a-z0-9_-]{1,8}\\.[a-z0-9]{1,3}"), name);
    }
}
