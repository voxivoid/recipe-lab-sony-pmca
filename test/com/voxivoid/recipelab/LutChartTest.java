package com.voxivoid.recipelab;

import static com.voxivoid.recipelab.LutChart.Leftover.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

/** The colour chart shots: the tables are the PC script's, no photo without its table, no ending without the user's colours. */
class LutChartTest {
    private static final String CARD = "/mnt/sdcard";
    private static final String MANUAL = "scene-mode=manual-exposure;iso-sensitivity=100;drive-mode=single;self-timer=0;color-space=standard;shutter-speed-nume=1;shutter-speed-deno=30";

    private static String loadLog(byte[] table, String result) { return "RLISP 2 lutload\nLUT owner 81234567\nLUT loaded fnv " + LutChart.fnv(table) + "\nRESULT " + result + "\n"; }
    private static String mixLog(String result) { return "RLISP 2 lutmix\nLUT mix\nRESULT " + result + "\n"; }
    private static List<String> photo(int n) { return Collections.singletonList(CARD + "/DCIM/100MSDCF/DSC0120" + n + ".JPG"); }

    private static String text(String path) throws Exception { return new String(Files.readAllBytes(Paths.get(path)), "UTF-8"); }

    // ---- the tables are tools/lut-chart.py's
    private static String hashes() throws Exception {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < LutChart.SHOTS.length; i++) {
            byte[] t = LutChart.table(i);
            assertEquals(1215, t.length);
            s.append(LutChart.SHOTS[i]).append(' ');
            for (byte b : MessageDigest.getInstance("SHA-256").digest(t)) s.append(String.format("%02x", b & 255));
            s.append('\n');
        }
        return s.append("tables ").append(LutChart.tablesId()).append('\n').toString();
    }

    private static String withoutComments(String s) { return s.replaceAll("(?m)^#.*\\R", "").replace("\r\n", "\n"); }

    @Test void everyTableIsTheScriptsByteForByteAndInItsOrder() throws Exception {
        assertEquals(withoutComments(text("test/fixtures/lut-chart-tables.txt")), hashes(),
                "regenerate with: python3 tools/lut-chart.py hashes > test/fixtures/lut-chart-tables.txt");
    }

    @Test void theFixtureIsWhatTheScriptSaysToday() throws Exception {
        Process p = null;
        try { p = new ProcessBuilder("python3", "-B", "tools/lut-chart.py", "hashes").redirectErrorStream(true).start(); } catch (java.io.IOException e) { /* no Python here */ }
        assumeTrue(p != null, "needs python3");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        InputStream in = p.getInputStream();
        for (int b; (b = in.read()) >= 0; ) out.write(b);
        assertEquals(0, p.waitFor(), out.toString("UTF-8"));
        assertEquals(withoutComments(text("test/fixtures/lut-chart-tables.txt")), withoutComments(out.toString("UTF-8")));
    }

    @Test void theFingerprintIsTheHelpers() {
        assertEquals("811c9dc5", LutChart.fnv(new byte[0]));
        assertEquals("e40c292c", LutChart.fnv(new byte[] { 'a' }), "the published FNV-1a of \"a\"");
        assertEquals(LutChart.fnv(new byte[] { 1, -2, 3 }), LutChart.fnv(new byte[] { 1 }, new byte[] { -2, 3 }));
    }

    // ---- no photo without its table
    @Test void aLoadCountsOnlyWhenTheHelperNamesThisTableAndTheCameraTookIt() {
        byte[] t = LutChart.table(1);
        assertTrue(LutChart.loaded(loadLog(t, "OK"), t));
        assertFalse(LutChart.loaded(loadLog(LutChart.table(2), "OK"), t), "the table of another shot");
        assertFalse(LutChart.loaded(loadLog(t, "LUT NOTRIGGER"), t), "written, but the camera did not rebuild from it");
        assertFalse(LutChart.loaded(loadLog(t, "OK").replace("lutload", "lutmix"), t), "another command's log");
        assertFalse(LutChart.loaded("RLISP 2 lutload\nLUT loaded fnv " + LutChart.fnv(t) + "\n", t), "not finished");
        assertFalse(LutChart.loaded("RLISP 2 lutload\nRESULT OK\n", t), "an older helper that names no table");
        assertFalse(LutChart.loaded(null, t));
    }

    @Test void onlyALutmixTheCameraTookCountsAsTheWayBack() {
        assertTrue(LutChart.restored(mixLog("OK")));
        assertFalse(LutChart.restored(mixLog("LUT NOTRIGGER")));
        assertFalse(LutChart.restored(mixLog("LUT REFUSE owner state")));
        assertFalse(LutChart.restored(loadLog(LutChart.table(0), "OK")), "a test table going in is the opposite");
        assertFalse(LutChart.restored(null));
    }

    @Test void aWholeRunShootsEachTableOnceInOrderAndProvesTheWayBackFirst() {
        LutChart c = new LutChart();
        assertEquals("lutmix", c.op()); assertNull(c.arg());
        c.answer(loadLog(LutChart.table(0), "OK"));
        assertEquals(LutChart.CLEAR, c.step, "a load's log does not prove the way back");
        c.answer(mixLog("OK"));
        for (int i = 0; i < 9; i++) {
            assertEquals(LutChart.LOAD, c.step); assertEquals(i, c.shot);
            assertEquals("lutload", c.op()); assertEquals("chart.bin", c.arg());
            c.photo(photo(i), CARD);
            assertEquals(LutChart.LOAD, c.step, "a photo before its table is not counted");
            c.answer(loadLog(LutChart.table((i + 1) % 7), "OK"));
            assertEquals(LutChart.LOAD, c.step, "the wrong table is not shot");
            c.answer(loadLog(LutChart.table(i), "OK"));
            assertEquals(LutChart.SHOOT, c.step);
            c.photo(photo(i), CARD);
        }
        assertEquals(LutChart.END, c.step); assertTrue(c.complete()); assertNull(c.error);
    }

    private static LutChart at(int step) {
        LutChart c = new LutChart();
        if (step != LutChart.CLEAR) c.answer(mixLog("OK"));
        if (step == LutChart.SHOOT) c.answer(loadLog(LutChart.table(0), "OK"));
        assertEquals(step, c.step);
        return c;
    }

    @Test void aTableThatDoesNotGoInEndsTheRunAndNeverLeadsToAShot() {
        for (String log : new String[] { null, loadLog(LutChart.table(0), "LUT NOTRIGGER"), loadLog(LutChart.table(3), "OK"), mixLog("OK") }) {
            LutChart c = at(LutChart.LOAD);
            for (int i = 1; i < LutChart.TRIES; i++) { c.answer(log); assertEquals(LutChart.LOAD, c.step, "tried again"); }
            c.answer(log);
            assertEquals(LutChart.END, c.step); assertFalse(c.complete()); assertNotNull(c.error);
        }
        LutChart c = at(LutChart.LOAD);
        c.answer(loadLog(LutChart.table(0), "LUT REFUSE owner"));
        assertEquals(LutChart.END, c.step, "a refusal does not change by asking again"); assertEquals("LUT REFUSE owner", c.error);
    }

    @Test void triesAreCountedPerTable() {
        LutChart c = at(LutChart.LOAD);
        for (int i = 0; i < 9; i++) {
            for (int k = 1; k < LutChart.TRIES; k++) c.answer(null);
            c.answer(loadLog(LutChart.table(i), "OK"));
            c.photo(photo(i), CARD);
        }
        assertTrue(c.complete());
    }

    @Test void onePressMustGiveOneJpeg() {
        LutChart c = at(LutChart.SHOOT);
        c.photo(Collections.<String>emptyList(), CARD);
        assertEquals(LutChart.END, c.step); assertEquals("no new photo on the card", c.error);
        c = at(LutChart.SHOOT);
        c.photo(Arrays.asList(CARD + "/DCIM/A.JPG", CARD + "/DCIM/B.JPG"), CARD);
        assertEquals(LutChart.END, c.step); assertEquals(0, c.shot);
        c = at(LutChart.SHOOT);
        c.photo(Arrays.asList(CARD + "/DCIM/A.ARW", CARD + "/DCIM/A.JPG"), CARD);
        assertEquals(1, c.shot, "a raw beside it is no second photo");
    }

    @Test void theFirstReasonStays() {
        LutChart c = at(LutChart.SHOOT);
        c.stop("MENU"); c.stop("later"); c.answer(loadLog(LutChart.table(0), "OK")); c.photo(photo(0), CARD);
        assertEquals("MENU", c.error); assertEquals(LutChart.END, c.step); assertEquals(0, c.shot);
    }

    // ---- no ending without the user's colours
    @Test void aLeftoverStaysUntilALutmixIsConfirmed() {
        LutChart.Leftover l = new LutChart.Leftover();
        assertEquals(NOTHING, l.answer(mixLog("OK")));
        l.begin();
        assertEquals(AGAIN, l.answer(null));
        assertEquals(AGAIN, l.answer(loadLog(LutChart.table(8), "OK")));
        assertEquals(AGAIN, l.answer(mixLog("LUT NOTRIGGER")));
        assertTrue(l.there);
        assertEquals(GONE, l.answer(mixLog("OK")));
        assertFalse(l.there);
    }

    @Test void givingUpDoesNotForgetTheTable() {
        LutChart.Leftover l = new LutChart.Leftover();
        l.begin();
        for (int i = 1; i < LutChart.TRIES; i++) assertEquals(AGAIN, l.answer(null));
        assertEquals(GIVE_UP, l.answer(null));
        assertTrue(l.there);
        assertEquals(GONE, l.answer(mixLog("OK")), "a later one still counts");
        l.begin();
        assertEquals(0, l.tries);
        assertEquals(GIVE_UP, l.answer(mixLog("LUT REFUSE owner")));
        assertTrue(l.there);
    }

    @Test void theMarkIsForTheCameraThatWroteIt() {
        assertTrue(LutChart.ours(LutChart.mark("ILCE-6000"), "ILCE-6000"));
        assertFalse(LutChart.ours(LutChart.mark("ILCE-6000"), "ILCE-6300"));
        assertFalse(LutChart.ours(null, "ILCE-6000"));
        assertTrue(LutChart.ours("", "ILCE-6000"), "cut short by a battery pull");
        assertTrue(LutChart.ours("format: 9\nmodel: ILCE-6000\n", "ILCE-6000"), "a newer app's: putting the look back does no harm");
    }

    /** the body of a MainActivity method: no camera here, so that the way back is wired up is read from the source */
    private static String method(String signature) throws Exception {
        String s = text("src/com/voxivoid/recipelab/MainActivity.java");
        int i = s.indexOf(signature);
        assertTrue(i >= 0, signature);
        int end = s.indexOf("\n    }", i), line = s.indexOf('\n', i);
        return s.substring(i, s.substring(i, line).endsWith("}") ? line : end);
    }

    private static void inOrder(String body, String... parts) {
        int at = -1;
        for (String p : parts) {
            int n = body.indexOf(p, at + 1);
            assertTrue(n > at, "missing or out of order: " + p + "\nin " + body);
            at = n;
        }
    }

    @Test void everyWayOutPutsTheColoursBack() throws Exception {
        inOrder(method("private void runChart()"), "LutChart.mark(", ".sync()", "chart = new LutChart()", "chartLeft.begin()", "chartStep()");
        inOrder(method("private void chartStep()"), "chartMarkFile().exists()", "NativeShell.exec(");
        inOrder(method("private void endChart("), "chart = null", "LutChart.TABLE_FILE).delete()", "editCube = chartCube", "chartLeft.begin()", "lutForce = true", "lutSync(true)");
        inOrder(method("private void stopRun("), "chart != null", "endChart(");
        inOrder(method("private void lutRestore("), "chartLeft.there", "chartRestore()");
        inOrder(method("protected void onResume()"), "findChartMark()", "if (chartLeft.there) lutSync(true)");
        inOrder(method("protected void onPause()"), "stopRun(", "lutRestore(");
        inOrder(method("private boolean chartAnswered("), "Leftover.GONE", "chartMarkFile().delete()", "Leftover.AGAIN");
        String all = text("src/com/voxivoid/recipelab/MainActivity.java");
        assertEquals(1, all.split("chart = null;", -1).length - 1, "endChart is the only way out of a run");
    }

    // ---- what the camera is set to
    @Test void thePhotosGetNothingThatTouchesColour() {
        int[] e = Fixtures.factoryRows();
        Params.stage(Fixtures.recipe("Kodak Portra 400"), e);
        e[Params.R_AB] = 3; e[Params.R_GM] = -2; e[Params.R_EV] = 2; e[Params.R_QUAL] = Params.Q_RAWJPG;
        LutChart.neutral(e);
        Map<String, String> p = new TreeMap<String, String>(Params.preview(e));
        assertEquals("standard", p.get("color-mode")); assertEquals("6500", p.get("color-temperture-white-balance"));
        assertEquals("off", p.get("dro-mode")); assertEquals("jpeg", p.get("storage-fmt"));
        for (int r : new int[] { Params.R_SAT, Params.R_CON, Params.R_SHARP, Params.R_AB, Params.R_GM, Params.R_EV, Params.R_PE, Params.R_SUB }) assertEquals(0, e[r], "row " + r);
        assertNull(LutChart.notKept(p, p));
        Map<String, String> got = new TreeMap<String, String>(p);
        got.put("whitebalance", "auto");
        assertEquals("whitebalance auto", LutChart.notKept(p, got));
        got.remove("whitebalance");
        assertNull(LutChart.notKept(p, got), "a body that does not report it is not refused");
    }

    @Test void whatWouldChangeTheExposureIsNamed() {
        assertNull(LutChart.unfit(MANUAL));
        assertNull(LutChart.unfit(""), "not reported is not refused");
        assertEquals("ISO AUTO", LutChart.unfit(MANUAL.replace("sensitivity=100", "sensitivity=0")));
        assertTrue(LutChart.unfit(MANUAL.replace("manual-exposure", "program-auto")).startsWith("mode "));
        assertEquals("drive bracket, self-timer 2 s, Adobe RGB",
                LutChart.unfit(MANUAL.replace("single", "bracket").replace("timer=0", "timer=2").replace("space=standard", "space=expanded")));
    }

    // ---- the list the script reads
    @Test void theListNamesEveryPhotoWithItsTable() {
        LutChart c = at(LutChart.LOAD);
        for (int i = 0; i < 9; i++) {
            assertTrue(c.manifest("t", "1.0.0", "ILCE-6000", null, 1500, MANUAL).endsWith("ended: running\n"));
            c.answer(loadLog(LutChart.table(i), "OK")); c.photo(photo(i), CARD);
        }
        StringBuilder want = new StringBuilder("format: 1\ntime: t\napp: 1.0.0\nmodel: ILCE-6000\nfirmware: ?\nsettle-ms: 1500\nkelvin: 6500\nmode: manual-exposure\niso: 100\nshutter: 1/30\ntables: bd42014d\n");
        for (int i = 0; i < 9; i++) want.append("shot-").append(i + 1).append(": ").append(LutChart.SHOTS[i]).append(" DCIM/100MSDCF/DSC0120").append(i).append(".JPG\n");
        String got = c.manifest("t", "1.0.0", "ILCE-6000", null, 1500, MANUAL);
        assertEquals(want + "ended: complete\n", got);
        assertEquals(1, LutChart.format(got));
        assertEquals(1, LutChart.format("time: t\n"), "no version is the first one");
        assertEquals(2, LutChart.format("format: 2\n")); assertEquals(-1, LutChart.format("format: x\n"));
    }

    @Test void anUnfinishedListSaysWhy() {
        LutChart c = at(LutChart.SHOOT);
        c.photo(photo(0), CARD); c.stop("MENU");
        String m = c.manifest("t", "1", "m", "f", 0, null);
        assertTrue(m.contains("shot-1: zero ") && !m.contains("shot-2") && m.endsWith("ended: MENU\n"), m);
    }

    @Test void theScriptAndTheAppNameTheSameFiles() throws Exception {
        assertTrue(text("tools/lut-chart.py").contains("RECIPLAB/" + LutChart.FILE));
        assertTrue(new File("test/fixtures/lut-chart-tables.txt").exists());
    }
}
