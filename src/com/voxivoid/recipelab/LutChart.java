package com.voxivoid.recipelab;

import java.util.List;
import java.util.Map;

/**
 * Colour chart shots (developer menu): one photo of tools/lut-chart.py's chart under each of its nine 3D LUT tables, from
 * which the script measures what the LUT works on (docs/A6000_3D_LUT.md, "The colour model"). This class decides: the
 * tables, what the helper's answers mean, what comes next, the list for the script ({@link #FILE}). MainActivity runs the
 * helper and the shutter.
 *
 * Two promises. A photo is only taken once the helper has said which table went in, and that it is the one wanted. And a
 * test table never stays: the camera keeps the loaded table over a power-off, so {@link #MARK} is on the card from before the
 * first load until the helper has confirmed the user's own look again ({@link Leftover}), and an opening that finds it puts
 * the look back.
 *
 * No android.* import may appear in this class (tools/test.sh).
 */
final class LutChart {
    /** the shots in order, each named after its table: the script's SHOTS, and what the photos are listed under */
    static final String[] SHOTS = { "zero", "y-flat", "y-ramp", "cb-ramp", "cr-ramp", "cb-flat", "cr-flat", "zero-again", "turned" };
    /** the size of every test delta, the script's STEP */
    static final int STEP = 24;
    /** the white balance the photos get, a screen's white */
    static final int KELVIN = 6500;

    /** how often a table is tried, or the look put back, before giving up, and the pause between tries (live view may be coming back) */
    static final int TRIES = 8, RETRY_MS = 1000;

    // ------------------------------------------------------------ the tables
    /** shot {@code n}'s table: 1215 int8 bytes, planes dY dCb dCr, the bytes tools/lut-chart.py writes (LutChartTest) */
    static byte[] table(int n) {
        byte[] t = new byte[LutModel.BYTES];
        for (int i = 0; i < LutModel.PLANE; i++) {
            // the table's bare positions, chroma -128..128: what they stand for (LutModel) is what the photos are to tell
            int[] d = delta(SHOTS[n], i / 81 * 64, i / 9 % 9 * 32 - 128, i % 9 * 32 - 128);
            for (int p = 0; p < 3; p++) t[p * LutModel.PLANE + i] = (byte) d[p];
        }
        return t;
    }

    private static int[] delta(String shot, int y, int cb, int cr) {
        if (shot.equals("y-flat")) return new int[] { STEP, 0, 0 };
        if (shot.equals("y-ramp")) return new int[] { (y - 128) * STEP / 128, 0, 0 };
        if (shot.equals("cb-ramp")) return new int[] { cb * STEP / 128, 0, 0 };
        if (shot.equals("cr-ramp")) return new int[] { cr * STEP / 128, 0, 0 };
        if (shot.equals("cb-flat")) return new int[] { 0, STEP, 0 };
        if (shot.equals("cr-flat")) return new int[] { 0, 0, STEP };
        if (shot.equals("turned")) {                              // every hue turned by 25 degrees, as far as a delta reaches
            double a = Math.toRadians(25), c = Math.cos(a), s = Math.sin(a);
            return new int[] { 0, clamp(cb * c - cr * s - cb), clamp(cb * s + cr * c - cr) };
        }
        return new int[3];                                       // zero, zero-again
    }

    /** rint, not round: a half goes to the even number, as Python's round() does */
    private static int clamp(double v) { return (int) Math.max(LutModel.LO, Math.min(LutModel.HI, Math.rint(v))); }

    /** FNV-1a, as the helper prints a table's */
    static String fnv(byte[]... parts) {
        int h = 0x811c9dc5;
        for (byte[] b : parts) for (byte v : b) { h ^= v & 255; h *= 16777619; }
        String s = Integer.toHexString(h);
        return "00000000".substring(s.length()) + s;
    }

    /** the nine tables' own fingerprint, in the list so the script can tell it knows the tables the photos were taken with */
    static String tablesId() {
        byte[][] all = new byte[SHOTS.length][];
        for (int i = 0; i < all.length; i++) all[i] = table(i);
        return fnv(all);
    }

    // ------------------------------------------------------------ what the camera is set to
    /** the rows the photos are taken with: nothing that touches colour, a white balance that stays, JPEG Fine. The caller drops the cube */
    static void neutral(int[] edit) {
        Params.stage(Recipes.ALL[Recipes.FACTORY], edit);
        edit[Params.R_STYLE] = 1; edit[Params.R_SAT] = 0; edit[Params.R_CON] = 0; edit[Params.R_SHARP] = 0;
        edit[Params.R_PE] = 0; edit[Params.R_SUB] = 0; edit[Params.R_DRO] = Recipes.DRO_OFF; edit[Params.R_EV] = 0;
        edit[Params.R_WBMODE] = Params.WB_KELVIN; edit[Params.R_KELVIN] = KELVIN / 100; edit[Params.R_AB] = 0; edit[Params.R_GM] = 0;
        edit[Params.R_QUAL] = Params.Q_FINE;
        Params.putLook(null, edit);
        Params.putLut(LutLook.NONE, edit);
    }

    /**
     * What the camera's parameters ({@code flatten()}) say is not fit for nine photos with one exposure, for the screen to name;
     * null when nothing is. The app does not set these. One the camera does not report passes: the question before the run
     * asks for them all.
     */
    static String unfit(String flat) {
        StringBuilder s = new StringBuilder();
        String mode = CardLog.param(flat, CardLog.MODE_KEY), drive = CardLog.param(flat, "drive-mode"), timer = CardLog.param(flat, "self-timer");
        if (mode != null && !mode.equals("manual-exposure")) add(s, "mode " + CardLog.modeLabel(mode));
        if ("0".equals(CardLog.param(flat, "iso-sensitivity"))) add(s, "ISO AUTO");
        if (drive != null && !drive.equals("single")) add(s, "drive " + drive);
        if (timer != null && !timer.equals("0")) add(s, "self-timer " + timer + " s");
        if ("expanded".equals(CardLog.param(flat, "color-space"))) add(s, "Adobe RGB");
        return s.length() == 0 ? null : s.toString();
    }

    private static void add(StringBuilder s, String what) { s.append(s.length() == 0 ? "" : ", ").append(what); }

    /** the preview values without which the photos measure something else */
    private static final String[] MUST_KEEP = { "color-mode", "whitebalance", "color-temperture-white-balance", "picture-effect", "dro-mode", "storage-fmt" };

    /** which of those the camera answered with another value ({@code got}: read back after {@link Params#preview} was set); null for none */
    static String notKept(Map<String, String> wanted, Map<String, String> got) {
        StringBuilder s = new StringBuilder();
        for (String k : MUST_KEEP) {
            String w = wanted.get(k), g = got.get(k);
            if (w != null && g != null && !w.equals(g)) add(s, k + " " + g);
        }
        return s.length() == 0 ? null : s.toString();
    }

    // ------------------------------------------------------------ the helper's answers
    /** the file every table is loaded from: one name, so a command the shell runs twice can only load the table wanted now */
    static final String TABLE_FILE = "chart.bin";

    /** whether the log is a lutload's that put exactly {@code table} in and saw the camera rebuild from it */
    static boolean loaded(String log, byte[] table) {
        return ran(log, "lutload") && log.contains("\nLUT loaded fnv " + fnv(table) + "\n");
    }

    /** whether the log is a lutmix's that the camera took: the 3D LUT is the camera's own table and the app's look, no test table */
    static boolean restored(String log) { return ran(log, "lutmix"); }

    private static boolean ran(String log, String op) {
        return log != null && log.startsWith("RLISP 2 " + op + "\n") && IspProfiles.result(log) == IspProfiles.R_OK;
    }

    /** a body or table the helper will not write: asking again changes nothing */
    private static boolean refused(String log) {
        String line = IspProfiles.resultLine(log);
        return line != null && line.startsWith("LUT REFUSE");
    }

    private static String why(String log) {
        String line = IspProfiles.resultLine(log);
        return line == null ? "no answer from the helper" : line.equals("LUT NOTRIGGER") ? "live view did not take the table" : line;
    }

    // ------------------------------------------------------------ the run
    /** clear: the camera's own table alone, which proves the way back works before anything needs it; then load and shoot, nine times */
    static final int CLEAR = 0, LOAD = 1, SHOOT = 2, END = 3;

    int step = CLEAR;
    /** the shot being made, from 0: also how many photos there are */
    int shot = 0;
    /** answers in a row that were not the one wanted */
    int tries = 0;
    /** why the run ended early, in English; null while it runs and when it finished */
    String error;
    private final String[] photos = new String[SHOTS.length];

    /** the helper command CLEAR and LOAD run, and its argument (null: none) */
    String op() { return step == CLEAR ? "lutmix" : "lutload"; }
    String arg() { return step == CLEAR ? null : TABLE_FILE; }

    /** the helper's log for the command, or null when it never answered: on to the next step, the same again, or the end */
    void answer(String log) {
        if (step != CLEAR && step != LOAD) return;
        if (step == CLEAR ? restored(log) : loaded(log, table(shot))) { tries = 0; step = step == CLEAR ? LOAD : SHOOT; }
        else if (refused(log) || ++tries >= TRIES) stop(why(log));
    }

    /** the pictures the shutter added to the card, by path ({@link QrScan#added}): exactly one JPEG, or the run ends */
    void photo(List<String> added, String cardRoot) {
        if (step != SHOOT) return;
        String jpg = null;
        for (String p : added) {
            if (!p.toUpperCase(java.util.Locale.US).endsWith(".JPG")) continue;
            if (jpg != null) { stop("more than one photo from one press"); return; }
            jpg = p;
        }
        if (jpg == null) { stop("no new photo on the card"); return; }
        photos[shot++] = cardRoot != null && jpg.startsWith(cardRoot + "/") ? jpg.substring(cardRoot.length() + 1) : jpg;
        step = shot == SHOTS.length ? END : LOAD;
    }

    /** ends the run; the first reason stays */
    void stop(String why) {
        if (step == END) return;
        step = END;
        error = why;
    }

    boolean complete() { return shot == SHOTS.length; }

    // ------------------------------------------------------------ the way back
    /** kept in the mixer's folder while a test table may be in the camera, with whose camera it is */
    static final String MARK = "chart.txt";
    static final int MARK_FORMAT = 1;

    static String mark(String model) { return "format: " + MARK_FORMAT + "\nmodel: " + model + "\n"; }

    /**
     * Whether a mark found on the card is about this camera. Any format, readable or not: putting the look back does no harm.
     * Another model's is left for that camera.
     */
    static boolean ours(String mark, String model) {
        if (mark == null) return false;
        String m = field(mark, "model");
        return m == null || m.length() == 0 || m.equals(String.valueOf(model));
    }

    /** a test table that may still be in the camera, and what the helper's answers to putting the user's look back mean */
    static final class Leftover {
        static final int NOTHING = 0, GONE = 1, AGAIN = 2, GIVE_UP = 3;
        boolean there;
        int tries;

        void begin() { there = true; tries = 0; }

        /** the log of a helper command that ran meanwhile, whichever it was: only a lutmix the camera took ends it */
        int answer(String log) {
            if (!there) return NOTHING;
            if (restored(log)) { there = false; return GONE; }
            return refused(log) || ++tries >= TRIES ? GIVE_UP : AGAIN;
        }
    }

    // ------------------------------------------------------------ the list for tools/lut-chart.py
    /** RECIPLAB/CHART.TXT, replaced by every run */
    static final String FILE = "CHART.TXT";
    static final int FORMAT = 1;

    /** what the photos were taken with, as far as the camera says; "?" where it does not */
    String manifest(String time, String app, String model, String firmware, int settleMs, String flat) {
        StringBuilder s = new StringBuilder("format: ").append(FORMAT)
                .append("\ntime: ").append(time).append("\napp: ").append(said(app)).append("\nmodel: ").append(said(model)).append("\nfirmware: ").append(said(firmware))
                .append("\nsettle-ms: ").append(settleMs).append("\nkelvin: ").append(KELVIN)
                .append("\nmode: ").append(said(CardLog.param(flat, CardLog.MODE_KEY))).append("\niso: ").append(said(CardLog.param(flat, "iso-sensitivity")))
                .append("\nshutter: ").append(said(CardLog.param(flat, "shutter-speed-nume"))).append('/').append(said(CardLog.param(flat, "shutter-speed-deno")))
                .append("\ntables: ").append(tablesId()).append('\n');
        for (int i = 0; i < shot; i++) s.append("shot-").append(i + 1).append(": ").append(SHOTS[i]).append(' ').append(photos[i]).append('\n');
        return s.append("ended: ").append(complete() ? "complete" : error == null ? "running" : error).append('\n').toString();
    }

    private static String said(String v) { return v == null || v.length() == 0 ? "?" : v; }

    /** a list's format: 1 when it names none, -1 when it is no number */
    static int format(String text) {
        String f = field(text, "format");
        try { return f == null ? 1 : Integer.parseInt(f); } catch (NumberFormatException e) { return -1; }
    }

    private static String field(String text, String key) {
        for (String line : text.split("\n")) {
            int c = line.indexOf(':');
            if (c > 0 && line.substring(0, c).trim().equals(key)) return line.substring(c + 1).trim();
        }
        return null;
    }

    // ------------------------------------------------------------ on screen
    static String title() { return Lang.t("dev_chart"); }
    static String body() { return Lang.t("chart_intro", SHOTS.length); }
    static String[] options() { return new String[] { Lang.t("lut_test_start"), Lang.t("button_cancel") }; }

    /** the line that stays up while the run goes on */
    String progress() { return Lang.t("dev_progress", Math.min(shot + 1, SHOTS.length), SHOTS.length, SHOTS[Math.min(shot, SHOTS.length - 1)]); }

    /** the last word, once the camera's colours are back */
    String ending() {
        return complete() ? Lang.t("chart_done", CardLog.DIR + "/" + FILE) : failed(String.valueOf(error), shot);
    }

    static String failed(String why, int taken) { return Lang.t("chart_failed", why, taken, SHOTS.length); }
}
