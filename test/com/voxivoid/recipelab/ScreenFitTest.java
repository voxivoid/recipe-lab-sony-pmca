package com.voxivoid.recipelab;

import static com.voxivoid.recipelab.ScreenBudget.*;
import static com.voxivoid.recipelab.ScreenText.Face.BOLD;
import static com.voxivoid.recipelab.ScreenText.Face.REGULAR;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Every string fits where the camera draws it, in every language: measured with the font the camera draws that
 * language in ({@link ScreenText}), against the room the layout gives it ({@link ScreenBudget}). The strings come from
 * the app's own builders (DevTools, Params, Favorites, CustomRecipes, Keys) wherever there is one, so a menu row or a
 * prompt is checked as the camera shows it. A missing translation falls back to English, as on the camera.
 *
 * A failure names the language, the place, the key, what it measures and what fits, and the text. Set
 * RECIPELAB_FIT_REPORT=<file> to get every failure as a tab-separated list. Needs the camera's font
 * (tools/fetch-test-fonts.sh, which tools/test.sh runs); without it every test here is skipped, and says why.
 *
 * Not checked: the recipe card image (Share → Save image; its own fonts, every line ellipsized to its cell by design,
 * RecipeCardLayout), the file header written into LINKS.TXT, and English-only text (key logger, file names, errors).
 */
class ScreenFitTest {
    /** the keys the card image draws (CardPainter / RecipeCardLayout): cut with … to their cell by design */
    private static final Set<String> CARD = new TreeSet<String>(Arrays.asList(
        "card_heading", "card_scan", "card_keep", "card_auto", "card_off", "card_level", "card_style", "card_effect", "card_saturation",
        "card_contrast", "card_sharpness", "card_dro", "card_white_balance", "card_exposure", "card_gamma", "card_color_mode",
        "card_black_level", "card_black_gamma", "card_knee", "card_color_saturation", "card_color_phase", "card_s_curve", "card_look",
        "card_picture_profile"));
    /** written into a file, not drawn */
    private static final Set<String> NOT_DRAWN = new TreeSet<String>(Arrays.asList("links_file_header"));

    /** the keys shown as a toast (MainActivity.showToast) on their own, or as the start of one */
    private static final String[] TOASTS = {
        "locked_one", "locked_many", "write_failed_none", "write_failed_one", "write_failed_many", "lock_report_none", "lock_report_some",
        "favorite_added", "favorite_removed", "share_saved", "share_save_failed", "share_need_photo", "qr_share_failed", "qr_not_recipe",
        "qr_newer", "qr_unreadable", "qr_no_code", "qr_already", "qr_added", "custom_skipped_one", "custom_skipped_many", "custom_created",
        "custom_saved", "custom_renamed", "custom_deleted", "custom_restored", "custom_save_failed", "custom_delete_failed", "custom_need_card",
        "card_no_files", "custom_capture_failed", "keys_notice", "status_read_failed", "status_already_picked", "status_picked_one",
        "status_picked_many", "status_not_picked", "status_pp_off", "status_pp_kept", "status_not_reset", "status_quality_pick",
        "status_quality_live", "status_recipe_previewed", "status_snapshot_taken", "status_diff_changed", "status_snapshot_error",
        "status_snapshot_newer", "status_file_failed", "status_logger_stopped", "isp_update_fw", "isp_not_yet", "isp_untested", "isp_not_ready",
        "report_probing", "isp_mismatch", "isp_no_root", "isp_error", 
        "report_saved", "report_failed", "report_need_card", "dev_no_preview", "dev_progress", "dev_done", "dev_stopped_none",
        "dev_stopped", "dev_shoot_failed", "favorite_empty_hint", "custom_empty_hint",
        "qr_share_lut", "lut_test_working", "lut_test_stopped", "lut_test_newer", "lut_look_newer", "lut_test_no_preview",
        "chart_unfit", "chart_failed", "chart_done", "chart_restoring", "chart_restored", "chart_not_restored", "chart_newer",
    };
    /** appended to a toast: measured inside the message they end */
    private static final String[] TOAST_PARTS = { "unlock_hint", "lock_report_unreadable", "custom_bad_value", "custom_twice",
        "custom_not_yaml", "custom_newer", "custom_no_family", "custom_other_family", "custom_too_large", "custom_unreadable", "custom_duplicate" };

    /** what a placeholder is filled with where the default (a recipe name, 12) would mislead */
    private static final Map<String, Object[]> ARGS = new HashMap<String, Object[]>();
    static {
        ARGS.put("locked_one", new Object[] { "SAT" });
        ARGS.put("locked_many", new Object[] { "SAT, CON, SHARP" });
        ARGS.put("write_failed_none", new Object[] { "SAT", "0x01070140", "EIO" });
        ARGS.put("write_failed_one", new Object[] { "SAT", "0x01070140", "EIO", 1 });
        ARGS.put("write_failed_many", new Object[] { "SAT", "0x01070140", "EIO", 3 });
        ARGS.put("lock_report_some", new Object[] { 31, 2, "SAT, CON" });
        ARGS.put("share_saved", new Object[] { "DSC01234.JPG" });
        ARGS.put("share_save_failed", new Object[] { "no space" });
        ARGS.put("qr_share_failed", new Object[] { "Portra Warm", "too long" });
        ARGS.put("custom_skipped_one", new Object[] { "WARM.YML: line 3 is not a YAML key: value" });
        ARGS.put("custom_skipped_many", new Object[] { 3, "WARM.YML: line 3 is not a YAML key: value" });
        ARGS.put("custom_created", new Object[] { "Portra Warm", "RECIPES/PORTRAWA.YML" });
        ARGS.put("custom_save_failed", new Object[] { "EACCES" });
        ARGS.put("custom_delete_failed", new Object[] { "Portra Warm", "EACCES" });
        ARGS.put("custom_capture_failed", new Object[] { "Picture Profile" });
        ARGS.put("status_read_failed", new Object[] { "EIO" });
        ARGS.put("status_quality_pick", new Object[] { "RAW+JPEG" });
        ARGS.put("status_quality_live", new Object[] { "RAW+JPEG" });
        ARGS.put("status_diff_changed", new Object[] { 2, "0107013a:00>01" });
        ARGS.put("status_snapshot_error", new Object[] { "EIO" });
        ARGS.put("status_file_failed", new Object[] { "samples.txt", "EIO" });
        ARGS.put("status_logger_stopped", new Object[] { "RECIPLAB/LOGS/KEYS.TXT" });
        ARGS.put("isp_update_fw", new Object[] { "3.21" });
        ARGS.put("isp_error", new Object[] { "exit 1" });
        ARGS.put("report_saved", new Object[] { "RECIPLAB/LOGS/REPORT.TXT" });
        ARGS.put("report_failed", new Object[] { "EIO" });
        ARGS.put("dev_progress", new Object[] { 12, 76, "Kodak Portra 400" });
        ARGS.put("chart_intro", new Object[] { 9 });
        ARGS.put("chart_unfit", new Object[] { "mode P, ISO AUTO, drive continuous, Adobe RGB" });
        ARGS.put("chart_failed", new Object[] { "live view did not take the table", 3, 9 });
        ARGS.put("chart_done", new Object[] { "RECIPLAB/CHART.TXT" });
        ARGS.put("chart_newer", new Object[] { "CHART.TXT" });
        ARGS.put("dev_done", new Object[] { 76, 76, "samples.txt" });
        ARGS.put("dev_stopped", new Object[] { 12, 76, "samples.txt" });
        ARGS.put("dev_shoot_failed", new Object[] { 12, "busy", 11, "samples.txt" });
        ARGS.put("custom_bad_value", new Object[] { "saturation", "9" });
        ARGS.put("custom_twice", new Object[] { "saturation" });
        ARGS.put("custom_other_family", new Object[] { "isp" });
        ARGS.put("custom_unreadable", new Object[] { "EIO" });
        ARGS.put("custom_duplicate", new Object[] { "Portra Warm", "PORTRAWA.YML" });
        ARGS.put("transfer_hotspot_error", new Object[] { "-1" });
        ARGS.put("transfer_hotspot_failed", new Object[] { "2" });
        ARGS.put("transfer_no_card", new Object[] { "unmounted" });
        ARGS.put("transfer_port_failed", new Object[] { "8080", "EADDRINUSE" });
        ARGS.put("transfer_totals", new Object[] { 128, "312.4 MB", "2.31 MB/s" });
        ARGS.put("transfer_totals_active", new Object[] { 128, "312.4 MB", "2.31 MB/s", 2 });
        ARGS.put("qr_no_photo", new Object[] { "no new picture in DCIM" });
        ARGS.put("meta_no_preview", new Object[] { "Fail to connect to camera service" });
        ARGS.put("name_too_long", new Object[] { CustomRecipes.NAME_MAX });
    }
    private static final Pattern PLACEHOLDER = Pattern.compile("%(\\d+)\\$([sd])");
    /** a custom recipe's name (the user's, never translated): 23 of the 24 characters allowed */
    private static final String CUSTOM_NAME = "PORTRA 400 WARM EVENING";
    private static final String CUSTOM_FILE = "PORTRA4W.YML";

    /** one string that does not fit */
    static final class Miss {
        final int lang; final String area, key, text, unit; final float measured, budget;
        Miss(int lang, String area, String key, String text, float measured, float budget, String unit) {
            this.lang = lang; this.area = area; this.key = key; this.text = text; this.measured = measured; this.budget = budget; this.unit = unit;
        }
        @Override public String toString() {
            return String.format(Locale.US, "%-7s %-14s %-28s %6.1f > %6.1f %s  \"%s\"", Lang.CODES[lang], area, key, measured, budget, unit, text);
        }
    }
    private static final List<Miss> ALL_MISSES = Collections.synchronizedList(new ArrayList<Miss>());
    private final List<Miss> misses = new ArrayList<Miss>();
    private int lang;

    @BeforeEach void fonts() { assumeTrue(ScreenText.available(), ScreenText.missingMessage()); }
    @AfterEach void english() { Lang.use(Lang.EN); }

    @AfterAll static void report() throws Exception {
        String path = System.getenv("RECIPELAB_FIT_REPORT");
        if (path == null || path.isEmpty()) return;
        Writer w = new OutputStreamWriter(new FileOutputStream(new File(path)), StandardCharsets.UTF_8);
        try {
            w.write("lang\tarea\tkey\tmeasured\tbudget\tunit\ttext\n");
            synchronized (ALL_MISSES) {
                for (Miss m : ALL_MISSES)
                    w.write(String.format(Locale.US, "%s\t%s\t%s\t%.1f\t%.1f\t%s\t%s\n", Lang.CODES[m.lang], m.area, m.key, m.measured, m.budget, m.unit, m.text));
            }
        } finally { w.close(); }
    }

    // ------------------------------------------------------------ helpers
    private void fit(String area, String key, String text, float measured, float budget) { fit(area, key, text, measured, budget, "px"); }

    private void fit(String area, String key, String text, float measured, float budget, String unit) {
        if (measured > budget + 0.01f) misses.add(new Miss(lang, area, key, text, measured, budget, unit));
    }

    private void lines(String area, String key, String text, int lines, int budget) { fit(area, key, text, lines, budget, "lines"); }

    private void verdict(String what) {
        ALL_MISSES.addAll(misses);
        StringBuilder b = new StringBuilder(what + ": " + misses.size() + " do not fit (language, place, key, measured > room, text)\n");
        for (Miss m : misses) b.append("  ").append(m).append('\n');
        assertTrue(misses.isEmpty(), b.toString());
    }

    private float w(ScreenText.Face face, float px, String s) { return ScreenText.width(lang, face, px, s); }
    private int nLines(ScreenText.Face face, float px, float max, String s) { return ScreenText.wrap(lang, face, px, max, s).size(); }

    /** the key's text with sample arguments in its placeholders */
    static String filled(String key) {
        Object[] args = ARGS.get(key);
        if (args == null) {
            String en = english(key);
            int n = 0;
            Matcher m = PLACEHOLDER.matcher(en);
            List<Character> types = new ArrayList<Character>();
            while (m.find()) {
                int i = Integer.parseInt(m.group(1));
                while (types.size() < i) types.add('s');
                types.set(i - 1, m.group(2).charAt(0));
                n = Math.max(n, i);
            }
            args = new Object[n];
            for (int i = 0; i < n; i++) args[i] = types.get(i) == 'd' ? (Object) 12 : "Kodak Portra 400";
        }
        return Lang.t(key, args);
    }

    private static String english(String key) {
        int was = Lang.use(Lang.EN);
        try { return Lang.t(key); } finally { Lang.use(was); }
    }

    /** every language, English first */
    private void eachLanguage(Runnable r) {
        for (int l = 0; l < Lang.COUNT; l++) { lang = l; Lang.use(l); r.run(); }
        Lang.use(Lang.EN);
    }

    // ------------------------------------------------------------ the measuring itself
    @Test void theCamerasFontIsMeasuredAsTheCameraDrawsIt() {
        lang = Lang.EN;
        assertEquals(ScreenText.width(Lang.EN, REGULAR, 13, "ii"), 2 * ScreenText.width(Lang.EN, REGULAR, 13, "i"), "a run is the sum of its glyphs");
        assertTrue(ScreenText.width(Lang.EN, BOLD, 13, "English") > ScreenText.width(Lang.EN, REGULAR, 13, "English"), "bold is wider");
        assertTrue(ScreenText.width(Lang.EN, REGULAR, 20, "English") > ScreenText.width(Lang.EN, REGULAR, 10, "English") * 1.8f);
        assertEquals(ScreenText.width(Lang.TH, REGULAR, 13, "ก"), ScreenText.width(Lang.TH, REGULAR, 13, "กิ่"), "Thai marks take no room");
        assertEquals(ScreenText.width(Lang.JA, REGULAR, 13, "日本"), ScreenText.width(Lang.JA, BOLD, 13, "日本"), "the bundled fonts have no bold face");
        assertTrue(ScreenText.width(Lang.VI, REGULAR, 13, "ệ") > 0, "Droid Sans draws Vietnamese");
        assertEquals(Arrays.asList("ab cd", "ef"), ScreenText.wrap(Lang.EN, REGULAR, 10, ScreenText.width(Lang.EN, REGULAR, 10, "ab cd"), "ab cd ef"));
        assertEquals(2, ScreenText.wrap(Lang.JA, REGULAR, 10, ScreenText.width(Lang.JA, REGULAR, 10, "日本語"), "日本語日本").size(), "Japanese breaks between characters");
    }

    @Test void everyKeyHasARoom() {
        Set<String> placed = new TreeSet<String>();
        placed.addAll(Arrays.asList(TOASTS)); placed.addAll(Arrays.asList(TOAST_PARTS));
        placed.addAll(CARD); placed.addAll(NOT_DRAWN);
        placed.addAll(Arrays.asList(PLACED));
        List<String> unplaced = new ArrayList<String>();
        for (String[] kv : Lang.table(Lang.EN)) if (!placed.contains(kv[0])) unplaced.add(kv[0]);
        assertEquals(new ArrayList<String>(), unplaced, "keys no ScreenFitTest check measures: give each a room here");
    }

    /** the keys the checks below measure through the app's builders (everything but toasts and the card) */
    private static final String[] PLACED = {
        "lang_name", "lang_auto", "value_auto", "value_off", "value_on", "value_kelvin", "value_style", "value_effect", "value_level",
        "value_seconds", "value_unknown", "state_preview", "state_active", "state_edited", "tag_jpeg_only", "mini_preview", "mini_active",
        "mini_quality", "meta_raw_effect_ignored", "meta_no_preview", "quality_prompt_title", "quality_prompt_effect", "quality_prompt_style",
        "quality_prompt_raw", "quality_slot_note", "reset_title", "reset_body", "button_accept", "button_reset", "button_cancel",
        "group_all", "group_favorites", "favorite_empty_title", "picker_brand", "group_custom", "custom_empty_title", "custom_no_card",
        "custom_options_body", "custom_delete_title", "custom_delete_body", "button_save", "button_apply", "button_save_new", "button_discard",
        "custom_discard_title", "custom_discard_body", "button_rename", "button_delete", "action_shape", "share_shape", "share_save",
        "share_show_qr", "share_saving", "button_share", "button_add", "menu_read_qr", "menu_read_qr_detail", "qr_share_hint", "qr_scan_title",
        "qr_scan_live", "qr_scan_shutter", "qr_scan_reading", "qr_no_photo", "qr_add_title", "name_title_new", "name_title_rename", "key_space", "key_ok",
        "name_empty", "name_too_long", "name_bad_chars", "name_taken", "action_pick", "action_browse", "action_favorite_hold", "action_menu_hold",
        "action_hide", "action_exit", "action_exit_hold", "action_edit", "action_done", "action_recipes", "action_close", "action_back",
        "action_move", "action_select", "action_change", "action_cancel", "action_options_hold", "action_type", "action_delete_char",
        "pp_title", "pp_body", "button_turn_off", "button_keep_on", "menu_browse", "menu_browse_detail", "menu_new", "menu_new_detail",
        "menu_transfer", "menu_transfer_detail", "menu_sync", "menu_sync_detail", "menu_panel", "menu_panel_detail", "menu_language",
        "menu_language_detail", "isp_range_narrow", "isp_range_middle", "isp_range_wide", "menu_reset",
        "menu_reset_detail", "menu_about", "menu_about_detail", "menu_report", "menu_report_detail", "menu_dev", "menu_dev_detail",
        "panel_full", "panel_no_keys", "panel_label", "panel_hidden", "about_title", "about_version", "about_camera", "about_firmware",
        "about_platform", "about_source", "about_love", "dev_title", "dev_settings_snapshot", "dev_settings_diff", "dev_read_only_check",
        "dev_shoot_samples", "dev_settle_delay", "dev_key_logger", "dev_snapshot_store", "dev_snapshot_compare", "dev_locks_detail",
        "dev_samples_detail", "dev_settle_detail", "dev_keys_detail", "transfer_title", "transfer_chip_starting", "transfer_chip_ready",
        "transfer_chip_error", "transfer_network", "transfer_password", "transfer_instruction", "sync_title", "sync_instruction",
        "transfer_hint_retry", "transfer_hotspot_unavailable", "transfer_hotspot_refused", "transfer_hotspot_no_config", "transfer_hotspot_error",
        "transfer_hotspot_failed", "transfer_hotspot_timeout", "transfer_no_card", "transfer_port_failed", "transfer_waiting",
        "transfer_phone_joined", "transfer_phone_left", "transfer_totals", "transfer_totals_active", "action_stop",
        "dev_lut_test", "dev_lut_test_detail", "lut_test_title", "lut_test_intro", "lut_test_ask_changed", "lut_test_ask_back", "lut_test_slept",
        "lut_test_ask_profile", "lut_test_ask_profile_back", "lut_test_photo",
        "lut_test_again", "lut_test_power", "lut_test_ask_power", "lut_test_power_restore", "lut_test_failed", "lut_test_done",
        "dev_chart", "dev_chart_detail", "chart_intro",
        "lut_test_start", "lut_test_stop", "button_yes", "button_no", "button_ok",
        "action_color", "action_range", "action_setting", "action_default", "lut_unseen",
        "lut_red", "lut_orange", "lut_yellow", "lut_green", "lut_aqua", "lut_blue", "lut_purple", "lut_magenta", "lut_tone",
        "lut_hue", "lut_saturation", "lut_luminance", "lut_blacks", "lut_shadows", "lut_midtones", "lut_highlights", "lut_whites",
        "lut_global", "lut_blending", "lut_balance",
    };

    // ------------------------------------------------------------ the legend, on every screen that has one
    @Test void everyLegendFitsItsLines() {
        final int[][] modes = {   // mode, the legend's width (the view's width less its padding)
            { Keys.H_RECIPE, (int) PANEL_WIDTH }, { Keys.H_CHIPS, (int) PANEL_WIDTH }, { Keys.H_EDIT, (int) PANEL_WIDTH }, { Keys.H_ACTIONS, (int) PANEL_WIDTH },
            { Keys.H_BRANDS, (int) (W - 2 * PICK_PAD) }, { Keys.H_RECIPES, (int) (W - 2 * PICK_PAD) }, { Keys.H_RECIPES_CUSTOM, (int) (W - 2 * PICK_PAD) },
            { Keys.H_MENU_TOP, (int) (W - 2 * MENU_PAD) }, { Keys.H_MENU_SUB, (int) (W - 2 * MENU_PAD) }, { Keys.H_MENU_TOP_VALUE, (int) (W - 2 * MENU_PAD) },
            { Keys.H_MENU_SUB_VALUE, (int) (W - 2 * MENU_PAD) }, { Keys.H_PAGE, (int) (W - 2 * MENU_PAD) }, { Keys.H_LOGGER, (int) (W - 2 * MENU_PAD) },
            { Keys.H_MIXER, (int) PANEL_WIDTH }, { Keys.H_GRADING, (int) PANEL_WIDTH },
            { Keys.H_MIXER_VALUE, (int) PANEL_WIDTH }, { Keys.H_GRADING_VALUE, (int) PANEL_WIDTH },
            { Keys.H_TRANSFER, (int) (W - 2 * MENU_PAD) }, { Keys.H_NAME, (int) (W - 2 * 16) }, { Keys.H_SHARE, (int) (W - 2 * QR_PAD) },
        };
        eachLanguage(new Runnable() { public void run() {
            for (int[] m : modes) for (Keys.Caps caps : new Keys.Caps[] { Keys.Caps.UNKNOWN, new Keys.Caps(true) }) {
                Keys.Hints h = Keys.hints(m[0], caps);
                float[] items = legendItems(lang, h);
                for (int i = 0; i < items.length; i++) fit("legend item", h.labels[i], h.labels[i], items[i], m[1]);
                lines("legend", "mode " + m[0] + (caps.hasFn() ? " +Fn" : ""), String.join(" | ", h.labels), legendLines(lang, h, m[1]), LEGEND_MAX_LINES);
            }
        } });
        verdict("legend");
    }

    // ------------------------------------------------------------ toasts
    @Test void everyToastStaysAFewLines() {
        final Map<String, String> toasts = new java.util.LinkedHashMap<String, String>();
        eachLanguage(new Runnable() { public void run() {
            toasts.clear();
            for (String k : TOASTS) toasts.put(k, filled(k));
            toasts.put("locked_one+unlock_hint", Params.lockedMessage(Arrays.asList(Params.allSlots().get(0))));
            toasts.put("locked_many+unlock_hint", Params.lockedMessage(Params.allSlots().subList(0, 3)));
            toasts.put("lock_report_some+unreadable", filled("lock_report_some") + filled("lock_report_unreadable"));
            for (String part : TOAST_PARTS) if (part.startsWith("custom_"))
                toasts.put("custom_skipped_many+" + part, Lang.t("custom_skipped_many", 3, "WARM.YML: " + filled(part)));
            for (Map.Entry<String, String> e : toasts.entrySet()) {
                int was = Lang.use(Lang.EN);
                String en = toastText(e.getKey());
                Lang.use(was);
                int enLines = ScreenText.wrap(Lang.EN, REGULAR, TOAST_TEXT, TOAST_WIDTH, en).size();
                int n = nLines(REGULAR, TOAST_TEXT, TOAST_WIDTH, e.getValue());
                lines("toast", e.getKey(), e.getValue(), n, Math.min(TOAST_MAX_LINES, Math.max(enLines + TOAST_EXTRA_LINES, 2)));
            }
        } });
        verdict("toasts");
    }

    /** the same toast in the current language, rebuilt from its name in {@link #everyToastStaysAFewLines} */
    private static String toastText(String name) {
        if (name.equals("locked_one+unlock_hint")) return Params.lockedMessage(Arrays.asList(Params.allSlots().get(0)));
        if (name.equals("locked_many+unlock_hint")) return Params.lockedMessage(Params.allSlots().subList(0, 3));
        if (name.equals("lock_report_some+unreadable")) return filled("lock_report_some") + filled("lock_report_unreadable");
        if (name.startsWith("custom_skipped_many+")) return Lang.t("custom_skipped_many", 3, "WARM.YML: " + filled(name.substring(20)));
        return filled(name);
    }

    // ------------------------------------------------------------ the main panel
    @Test void thePanelFits() {
        eachLanguage(new Runnable() { public void run() {
            // brand and position over the name (@id/count, singleLine): every group the wheel may loop
            Library lib = new Library();
            List<Integer> groups = new ArrayList<Integer>(Arrays.asList(Favorites.ALL, Favorites.GROUP));
            for (int g = 0; g < Recipes.GROUPS.length; g++) groups.add(g);
            for (int g : groups) {
                String s = Favorites.wheelCount(g, Recipes.GROUP_START[Math.max(0, g)], new ArrayList<Integer>(Arrays.asList(Recipes.GROUP_START[Math.max(0, g)])), lib);
                fit("panel count", "group " + g, s, w(REGULAR, COUNT_TEXT, s), PANEL_WIDTH);
            }
            // the badges after the name: the name gives way, but keeps half the row
            fit("panel badges", "state_*+tag_jpeg_only", Lang.t("state_preview") + " " + Lang.t("state_edited") + " " + Lang.t("tag_jpeg_only"),
                badgeCluster(lang), PANEL_WIDTH - NAME_MIN);
            // the warning line under the name
            int[] edit = new int[Params.N];
            edit[Params.R_PE] = 1; edit[Params.R_QUAL] = Params.Q_RAW;
            String meta = Params.metaLine(edit, "Fail to connect to camera service");
            lines("panel meta", "meta_*", meta, nLines(REGULAR, META_TEXT, PANEL_WIDTH, meta), META_LINES);
            // the edit buttons: all four in one row
            int[] acts = CustomRecipes.editActions(true, false);
            float row = 0; StringBuilder labels = new StringBuilder();
            for (int i = 0; i < acts.length; i++) {
                String l = CustomRecipes.editLabel(acts[i]);
                row += w(BOLD, ACTION_TEXT, l) + ACTION_PAD + (i > 0 ? ACTION_GAP : 0);
                labels.append(i > 0 ? " | " : "").append(l);
            }
            fit("edit buttons", "button_save*", labels.toString(), row, PANEL_WIDTH);
            // the pill: every recipe, previewed, with a quality change
            for (Recipes.Recipe r : Recipes.ALL) {
                int[] cur = new int[Params.N], ed = new int[Params.N];
                cur[Params.R_QUAL] = Params.Q_RAW; ed[Params.R_QUAL] = Params.Q_RAWJPG; ed[Params.R_PE] = r.pe;
                String s = Params.miniLine(r, "76 / 76", cur, ed, true);
                lines("pill", "mini_* " + r.name, s, nLines(BOLD, PILL_TEXT, PILL_WIDTH, s), PILL_LINES);
            }
        } });
        verdict("main panel");
    }

    @Test void everyChipStaysAThirdOfTheStrip() {
        eachLanguage(new Runnable() { public void run() {
            for (int row : Params.ORDER) {
                String label = Params.rowName(row);
                float lw = w(REGULAR, CHIP_LABEL, label);
                Set<String> values = new LinkedHashSet<String>();
                for (int pe = 0; pe < Recipes.PE_KEYS.length; pe++)
                    for (int wb : new int[] { Params.WB_AUTO, Params.WB_KELVIN })
                        for (int v = Params.ROW_MIN[row]; v <= Params.ROW_MAX[row]; v++) {
                            int[] edit = new int[Params.N];
                            edit[Params.R_PE] = pe; edit[Params.R_WBMODE] = wb;
                            try { values.add(Params.fmt(row, v, edit)); } catch (RuntimeException e) { /* a value no chip shows */ }
                        }
                if (row == Params.R_STRENGTH) {                 // the longest name a cube may have, as MainActivity cuts it
                    LutLook.Cube cube = new LutLook.Cube(new byte[LutModel.BYTES], "WWWWWWWWWWWWWWWWWWWWWWWW");
                    assertEquals(CustomRecipes.NAME_MAX, cube.name.length());
                    for (int v : new int[] { 0, 5, 100 }) {
                        String s = Params.lutChip(cube, v, ScreenText.measure(lang, BOLD, CHIP_VALUE), LUT_CHIP);
                        assertTrue(s.endsWith("… " + v + "%"), s);
                        values.add(s);
                    }
                }
                for (String v : values) {
                    float chip = Math.max(lw, w(BOLD, CHIP_VALUE, v)) + CHIP_PAD;
                    fit("chip", Params.ROW_NAME[row] + " = " + v, label + " / " + v, chip, CHIP_MAX);
                }
            }
        } });
        verdict("chips");
    }

    // ------------------------------------------------------------ the mixer and grading pages
    @Test void thePagesOfThe3dLutFit() {
        assertTrue(pageHeight(5) <= PAGE_MAX, "the tallest page leaves two thirds of the live view: " + pageHeight(5));
        eachLanguage(new Runnable() { public void run() {
            for (int kind = 0; kind < LutPage.KINDS; kind++) {
                LutPage p = new LutPage(kind);
                String note = Lang.t("lut_unseen");
                fit("page header", "lut_unseen", p.title() + "  " + note, w(REGULAR, PAGE_SMALL, p.title()) + 12 + w(REGULAR, PAGE_SMALL, note), PANEL_WIDTH);
                for (int t = 0; t < p.tabs(); t++) {
                    fit("page tab", "kind " + kind + " tab " + t, p.tabName(t), w(REGULAR, PAGE_SMALL, p.tabName(t)), pageTabRoom(p.tabs()));
                    for (int i = 0; i < p.items(); i++) {
                        fit("page value name", "kind " + kind + " tab " + t, p.itemName(i), w(REGULAR, PAGE_LABEL, p.itemName(i)), PAGE_NAME_ROOM);
                        for (int v : new int[] { Params.ROW_MIN[p.row(t, i)], Params.ROW_MAX[p.row(t, i)] }) {
                            int[] edit = new int[Params.N];
                            edit[p.row(t, i)] = v;
                            fit("page value", Params.ROW_NAME[p.row(t, i)], p.value(i, edit), w(REGULAR, PAGE_LABEL, p.value(i, edit)), PAGE_VALUE_ROOM);
                        }
                    }
                    p.key(Keys.K_RIGHT, new int[Params.N]);
                }
                for (int n = 0; n < 2; n++, p.key(Keys.K_ENTER, new int[Params.N]))
                    lines("page legend", "kind " + kind + (p.onValue() ? " on a value" : ""), "", legendLines(lang, Keys.hints(p.legend(), new Keys.Caps(true)), PANEL_WIDTH), 1);
            }
        } });
        verdict("3D LUT pages");
    }

    // ------------------------------------------------------------ the menus
    @Test void everyMenuRowClearsItsValue() {
        eachLanguage(new Runnable() { public void run() {
            for (int level : new int[] { DevTools.LEVEL_APP, DevTools.LEVEL_DEV }) {
                boolean app = level == DevTools.LEVEL_APP;
                int[] shown = new int[DevTools.rows(level)];
                for (int i = 0; i < shown.length; i++) shown[i] = i;
                int legend = Math.max(legendLines(lang, Keys.hints(app ? Keys.H_MENU_TOP : Keys.H_MENU_SUB, Keys.Caps.UNKNOWN), W - 2 * MENU_PAD),
                        legendLines(lang, Keys.hints(app ? Keys.H_MENU_TOP_VALUE : Keys.H_MENU_SUB_VALUE, Keys.Caps.UNKNOWN), W - 2 * MENU_PAD));
                float right = menuRight(shown.length, legend);
                String head = app ? DevTools.APP_TITLE : DevTools.title();
                fit("menu header", app ? "-" : "dev_title", head, w(REGULAR, MENU_HEAD, head), W - 2 * MENU_PAD);
                for (int row : shown) {
                    // every value the row can show, each in its own script (the Language row names each language in its own)
                    float widest = 0, english = w(REGULAR, MENU_VALUE, "English");
                    String widestText = null;
                    List<String[]> labels = new ArrayList<String[]>();
                    if (app) {
                        labels.add(new String[] { DevTools.appLabel(row), DevTools.appDetail(row) });
                        List<Object[]> values = new ArrayList<Object[]>();
                        if (row == DevTools.APP_PANEL) for (int ov : DevTools.PANELS) values.add(new Object[] { DevTools.panelLabel(ov), lang });
                        if (row == DevTools.APP_LANG) for (int c : Lang.CHOICES) values.add(new Object[] { Lang.choiceLabel(c), Lang.choiceScript(c) });
                        for (Object[] v : values) {
                            if (v[0] == null) continue;
                            float vw = ScreenText.width((Integer) v[1], REGULAR, MENU_VALUE, (String) v[0]);
                            english = Math.max(english, ScreenText.width((Integer) v[1], REGULAR, MENU_VALUE, "English"));
                            if (vw > widest) { widest = vw; widestText = (String) v[0]; }
                        }
                    } else {
                        for (boolean snap : new boolean[] { false, true }) labels.add(new String[] { DevTools.rowLabel(row, snap, 1), DevTools.rowDetail(row, snap) });
                        for (int s = 0; s < DevTools.SETTLE_MS.length; s++) {
                            String v = DevTools.rowValue(row, s);
                            if (v != null && w(REGULAR, MENU_VALUE, v) > widest) { widest = w(REGULAR, MENU_VALUE, v); widestText = v; }
                        }
                    }
                    float limit = widestText == null ? right : menuValueLeft(right, widest, english) - MENU_VALUE_GAP;
                    String with = widestText == null ? "" : " (value " + widestText + ")";
                    for (String[] l : labels) {
                        fit("menu title", (app ? "app " : "dev ") + row + with, l[0], MENU_TEXT_X + w(REGULAR, MENU_TITLE, l[0]), limit);
                        fit("menu detail", (app ? "app " : "dev ") + row + with, l[1], MENU_TEXT_X + w(REGULAR, MENU_DETAIL, l[1]), limit);
                    }
                }
            }
        } });
        verdict("menus");
    }

    @Test void everyLanguageNameFitsItsColumnOfTheLanguagePage() {
        eachLanguage(new Runnable() { public void run() {
            float column = (W - 2 * MENU_PAD) / Lang.PAGE_COLUMNS;
            for (int c : Lang.CHOICES) {
                String name = Lang.choiceLabel(c);
                fit("language page", Lang.choiceCode(c), name, 14 + ScreenText.width(Lang.choiceScript(c), REGULAR, MENU_TITLE, name), column - 6);
            }
        } });
        verdict("language page");
    }

    @Test void theAboutPageAndTheSponsorLineFit() {
        eachLanguage(new Runnable() { public void run() {
            fit("about header", "about_title", DevTools.aboutTitle(), w(REGULAR, MENU_HEAD, DevTools.aboutTitle()), W - 2 * MENU_PAD);
            for (String[][] lines : new String[][][] { DevTools.about("1.17.3", null, null, null), DevTools.about("1.17.3", "ILCE-6000", "3.21", "6.40") }) {
                float kc = 0, value = 0;
                for (String[] l : lines) { kc = Math.max(kc, w(REGULAR, PAGE_TEXT, l[0])); value = Math.max(value, w(REGULAR, PAGE_TEXT, l[1])); }
                for (String[] l : lines) fit("about line", "about_*", l[0] + "  " + l[1], MENU_PAD + kc + 12 + w(REGULAR, PAGE_TEXT, l[1]), W - MENU_PAD);
            }
            String love = DevTools.aboutFooter()[0];
            fit("about footer", "about_love", love, w(REGULAR, PAGE_TEXT, love) + 16, W - 2 * MENU_PAD);
            String sponsor = DevTools.sponsorLine();
            fit("sponsor line", "about_love", sponsor, SPONSOR_LEFT + SPONSOR_EXTRA + w(REGULAR, SPONSOR_TEXT, sponsor), W);
        } });
        verdict("about");
    }

    @Test void theTransferPageFits() {
        final String[] problems = { "transfer_hotspot_unavailable", "transfer_hotspot_refused", "transfer_hotspot_no_config", "transfer_hotspot_error",
            "transfer_hotspot_failed", "transfer_hotspot_timeout", "transfer_no_card", "transfer_port_failed" };
        eachLanguage(new Runnable() { public void run() {
            for (String title : new String[] { DevTools.transferTitle(), DevTools.syncTitle() })
                for (String chip : new String[] { "transfer_chip_starting", "transfer_chip_ready", "transfer_chip_error" }) {
                    float chipL = W - MENU_PAD - (w(REGULAR, TRANSFER_CHIP, Lang.t(chip)) + 22);
                    fit("transfer head", "title+" + chip, title + "  [" + Lang.t(chip) + "]", TRANSFER_TITLE_X + w(REGULAR, TRANSFER_HEAD, title), chipL - 8);
                }
            for (String k : new String[] { "transfer_network", "transfer_password" })
                fit("transfer label", k, Lang.t(k), w(REGULAR, TRANSFER_LABEL, Lang.t(k)), TRANSFER_INNER - 24);
            for (String k : problems) fit("transfer problem", k, filled(k), w(REGULAR, TRANSFER_BODY, filled(k)), TRANSFER_INNER);
            for (String k : new String[] { "transfer_instruction", "sync_instruction", "transfer_hint_retry" }) {
                String[] out = new String[20];
                int n = TextFit.wrap(Lang.t(k), ScreenText.measure(lang, REGULAR, TRANSFER_BODY), TRANSFER_INNER, out, out.length);
                lines("transfer text", k, Lang.t(k), n, TRANSFER_LINES);
            }
            float addr = w(REGULAR, TRANSFER_FOOT, com.voxivoid.recipelab.transfer.TransferState.address() + "   ");
            for (String k : new String[] { "transfer_waiting", "transfer_phone_joined", "transfer_phone_left" })
                fit("transfer footer", k, Lang.t(k), addr + w(REGULAR, TRANSFER_FOOT, Lang.t(k)), TRANSFER_INNER);
            for (String k : new String[] { "transfer_totals", "transfer_totals_active" })
                fit("transfer footer", k, filled(k), w(REGULAR, TRANSFER_FOOT, filled(k)), TRANSFER_INNER);
            lines("transfer legend", "action_stop", Lang.t("action_stop"), legendLines(lang, Keys.hints(Keys.H_TRANSFER, Keys.Caps.UNKNOWN), TRANSFER_INNER), 1);
        } });
        verdict("transfer page");
    }

    // ------------------------------------------------------------ the brand list
    @Test void theBrandListFits() {
        eachLanguage(new Runnable() { public void run() {
            int legend = 0;
            for (int m : new int[] { Keys.H_BRANDS, Keys.H_RECIPES, Keys.H_RECIPES_CUSTOM })
                for (Keys.Caps caps : new Keys.Caps[] { Keys.Caps.UNKNOWN, new Keys.Caps(true) })
                    legend = Math.max(legend, legendLines(lang, Keys.hints(m, caps), W - 2 * PICK_PAD));
            fit("brand header", "picker_brand", Lang.t("picker_brand"), PICK_PAD + w(REGULAR, PICK_HEAD, Lang.t("picker_brand")), PICK_COL - 8);
            float gRight = pickGroupRight(legend);
            for (int row = 0; row < Favorites.groupRows(); row++) {
                int g = Favorites.groupAt(row);
                String name = Favorites.groupName(g), count = g == Favorites.ALL ? String.valueOf(Library.BASE + 9) : g < 0 ? "12" : String.valueOf(Recipes.GROUP_COUNT[g]);
                fit("brand row", "group " + name, name, PICK_PAD + w(REGULAR, PICK_ITEM, name), gRight - 6 - w(REGULAR, PICK_SMALL, count) - PICK_GAP);
                String header = Lang.upper(name) + "  ·  " + count;
                fit("brand head", "group " + name, header, w(REGULAR, PICK_HEAD, header), W - PICK_PAD - PICK_X);
            }
            float tag = w(REGULAR, PICK_HEAD, Lang.t("tag_jpeg_only")) + 8;
            for (Recipes.Recipe r : Recipes.ALL) {
                String name = Recipes.displayName(r);
                float right = (r.isEffect() ? PICK_RIGHT - 4 - tag : PICK_RIGHT) - PICK_STAR - PICK_GAP;
                fit("recipe row", "recipe_" + Lang.slug(r.name), name, PICK_X + w(REGULAR, PICK_ITEM, name), right);
                String original = Recipes.originalName(r), brand = Recipes.groupLabel(r.group);
                String detail = original != null ? brand + "  ·  " + original : brand;
                fit("recipe detail", "recipe_" + Lang.slug(r.name), detail, PICK_X + w(REGULAR, PICK_SMALL, detail), PICK_RIGHT);
            }
            for (int g : new int[] { Favorites.GROUP, Favorites.CUSTOM }) for (boolean card : new boolean[] { true, false }) {
                String t = Favorites.emptyTitle(g, card), h = Favorites.emptyHint(g);
                fit("empty list", "empty title", t, PICK_X + w(REGULAR, PICK_ITEM, t), W - PICK_PAD);
                fit("empty list", "empty hint", h, PICK_X + w(REGULAR, PICK_SMALL, h), W - PICK_PAD);
            }
        } });
        verdict("brand list");
    }

    // ------------------------------------------------------------ prompts
    @Test void everyPromptFitsTheScreen() {
        eachLanguage(new Runnable() { public void run() {
            List<String[][]> prompts = new ArrayList<String[][]>();   // { title, body, note }, options
            prompts.add(new String[][] { { DevTools.resetTitle(), DevTools.resetBody(), null }, DevTools.resetOptions() });
            prompts.add(new String[][] { { CustomRecipes.discardTitle(Recipes.displayName(Recipes.ALL[36])), CustomRecipes.discardBody(), null }, CustomRecipes.discardOptions() });
            prompts.add(new String[][] { { CUSTOM_NAME, CustomRecipes.optionsBody(CUSTOM_FILE), null }, CustomRecipes.options() });
            prompts.add(new String[][] { { CustomRecipes.deleteTitle(CUSTOM_NAME), CustomRecipes.deleteBody(CUSTOM_FILE), null }, CustomRecipes.deleteOptions() });
            String[] pp = Params.pictureProfilePrompt();
            prompts.add(new String[][] { { pp[0], pp[1], null }, Params.pictureProfileOptions() });
            String summary = "";
            for (Recipes.Recipe r : Recipes.ALL) if (r.summary().length() > summary.length()) summary = r.summary();
            prompts.add(new String[][] { { Lang.t("qr_add_title", CUSTOM_NAME), summary, null }, CustomRecipes.addOptions() });
            String[] accept = { Lang.t("button_accept"), Lang.t("button_cancel") };
            for (int pe : new int[] { 0, 1 }) for (int q : new int[] { Params.Q_RAW, Params.Q_FINE }) {
                int[] cur = new int[Params.N], edit = new int[Params.N];
                cur[Params.R_QUAL] = q; edit[Params.R_QUAL] = Params.Q_RAWJPG; edit[Params.R_PE] = pe;
                String[] qp = Params.qualityPrompt(cur, edit);
                prompts.add(new String[][] { { qp[0], qp[1], Lang.t("quality_slot_note") }, accept });
            }
            for (String[][] p : prompts) prompt(p[0][0], p[0][1], p[0][2], p[1]);
        } });
        verdict("prompts");
    }

    /** every question of the colour mixer test, with the sentences a step can add, in PromptView's compact strip */
    @Test void everyColourMixerTestQuestionFitsItsStrip() {
        eachLanguage(new Runnable() { public void run() {
            for (int step : new int[] { LutTest.ASK_START, LutTest.ASK_CHANGED, LutTest.ASK_BACK, LutTest.POWER, LutTest.ASK_POWER, LutTest.POWER_RESTORE, LutTest.DONE })
                for (int extra = 0; extra < 3; extra++) {
                    LutTest t = new LutTest();
                    t.step = step; t.cand = 11;
                    t.slept = extra == 1; t.retried = extra == 2; t.error = extra == 1 ? "exit 1" : "";
                    compactPrompt(LutTest.title(), t.body("RECIPLAB/REPORT.TXT"), t.options());
                }
        } });
        verdict("colour mixer test");
    }

    @Test void theColourChartQuestionFitsItsStrip() {
        eachLanguage(new Runnable() { public void run() { compactPrompt(LutChart.title(), LutChart.body(), LutChart.options()); } });
        verdict("colour chart shots");
    }

    /** PromptView.onMeasure and onDraw with setCompact, measured */
    private void compactPrompt(String title, String body, String[] options) {
        float k = PROMPT_COMPACT, inner = PROMPT_COMPACT_WIDTH - 2 * PROMPT_PAD * k;
        int tl = nLines(REGULAR, PROMPT_TITLE * k, inner, title), bl = nLines(REGULAR, PROMPT_BODY * k, inner, body);
        lines("mixer title", title, title, tl, 1);
        fit("mixer box", title, body, (14 + tl * 19 + bl * 15 + 12 + 30 + 14) * k, PROMPT_COMPACT_HEIGHT);
        float total = (options.length - 1) * 8 * k;
        for (String o : options) total += w(REGULAR, PROMPT_OPT * k, o) + 28 * k;
        fit("mixer pills", String.join(" | ", options), body, total, PROMPT_COMPACT_WIDTH - 16);
    }

    /** PromptView.onMeasure and onDraw, measured */
    private void prompt(String title, String body, String note, String[] options) {
        float pad = PROMPT_PAD, wd = Math.max(w(REGULAR, PROMPT_TITLE, title), w(REGULAR, PROMPT_BODY, body)) + 2 * pad, ow = 0;
        for (String o : options) ow += w(REGULAR, PROMPT_OPT, o) + 36;
        wd = Math.min(Math.max(wd, ow + 20), PROMPT_MAX);
        int tl = nLines(REGULAR, PROMPT_TITLE, wd - 2 * pad, title), bl = nLines(REGULAR, PROMPT_BODY, wd - 2 * pad, body);
        lines("prompt title", title, title, tl, PROMPT_TITLE_LINES);
        lines("prompt body", title, body, bl, PROMPT_BODY_LINES);
        float h = 14 + tl * 19 + bl * 15 + 12 + 30 + 14 + (note != null ? 14 : 0);
        fit("prompt box", title, title, h, H - 2 * 8);
        float k = 1f, total;
        while (true) {
            total = 0;
            for (String o : options) total += ScreenText.width(lang, REGULAR, PROMPT_OPT * k, o) + 28 * k;
            total += (options.length - 1) * 8 * k;
            if (total <= wd - 16 || k <= 0.6f) break;
            k -= 0.05f;
        }
        String opts = String.join(" | ", options);
        fit("prompt pills", opts, opts, total, wd - 16);
        if (k < PROMPT_MIN_SCALE - 0.001f) misses.add(new Miss(lang, "prompt pills", "scale", opts, k * 100, PROMPT_MIN_SCALE * 100, "% of 13px"));
        if (note != null) fit("prompt note", "quality_slot_note", note, w(REGULAR, 7, note), wd - 2 * pad);
    }

    // ------------------------------------------------------------ Share, QR codes, the scanner
    @Test void theShareAndScanScreensFit() {
        eachLanguage(new Runnable() { public void run() {
            // Share: the rows beside the card (QrView.drawCard), the first with its shape value between arrows
            float rw = shareRowWidth(legendLines(lang, Keys.hints(Keys.H_SHARE, Keys.Caps.UNKNOWN), W - 2 * QR_PAD));
            float vw = 0;
            for (String v : RecipeCardLayout.LABEL) vw = Math.max(vw, w(REGULAR, QR_OPTION, v));
            fit("share row", "share_shape", Lang.t("share_shape"), 14 + w(REGULAR, QR_OPTION, Lang.t("share_shape")) + 8, rw - 14 - 4 * 4 - 12 - vw);
            for (String k : new String[] { "share_save", "share_show_qr" }) fit("share row", k, Lang.t(k), 14 + w(REGULAR, QR_OPTION, Lang.t(k)), rw - 14);
            // the code alone (drawShare): name and hint in the column right of the code, above the legend
            float legTop = H - QR_PAD - legendHeight(legendLines(lang, Keys.hints(Keys.H_PAGE, Keys.Caps.UNKNOWN), W - 2 * QR_PAD));
            float side = legTop - 2 * QR_PAD, tw = W - (QR_PAD + side + 2 * QR_PAD) - QR_PAD;
            int tl = nLines(REGULAR, QR_TITLE, tw, CUSTOM_NAME), bl = nLines(REGULAR, QR_BODY, tw, Lang.t("qr_share_hint"));
            fit("qr hint", "qr_share_hint", Lang.t("qr_share_hint"), QR_PAD + 18 + tl * 20 + 12 + (bl - 1) * 16 + 4, legTop);
            // the scanner (drawScan): title on one line; what to do under the frame, before the legend
            fit("scan title", "qr_scan_title", Lang.t("qr_scan_title"), QR_PAD + w(REGULAR, QR_TITLE, Lang.t("qr_scan_title")), W - QR_PAD);
            float top = QR_PAD + 26, bottom = legTop - 34, sq = Math.min(bottom - top, W - 2 * QR_PAD), first = top + (bottom - top - sq) / 2 + sq + 20;
            int room = 1 + (int) ((legTop - 2 - first) / 15);
            for (String k : new String[] { "qr_scan_live", "qr_scan_shutter", "qr_no_photo", "qr_no_code" })
                lines("scan text", k, filled(k), nLines(REGULAR, QR_BODY, W - 2 * QR_PAD, filled(k)), room);
            // the spinner over black (drawCover)
            int coverRoom = 1 + (int) ((legTop - ((QR_PAD + legTop) / 2 - 8 + 22 + 24)) / 16);
            for (String k : new String[] { "share_saving", "qr_scan_reading" })
                lines("spinner", k, Lang.t(k), nLines(REGULAR, QR_BODY, W - 2 * QR_PAD, Lang.t(k)), Math.min(3, coverRoom));
        } });
        verdict("share and scan");
    }

    // ------------------------------------------------------------ the name editor
    @Test void theNameEditorFits() {
        eachLanguage(new Runnable() { public void run() {
            for (String t : new String[] { Lang.t("name_title_new"), Lang.t("name_title_rename", CUSTOM_NAME) })
                fit("name title", "name_title_*", Lang.upper(t), 16 + w(REGULAR, NAME_HEAD, Lang.upper(t)), W - 16);
            for (String k : new String[] { "name_empty", "name_too_long", "name_bad_chars", "name_taken" })
                fit("name error", k, filled(k), 16 + w(REGULAR, NAME_ERR, filled(k)), W - 16);
            for (int r = 0; r < NameEntry.rows(); r++) for (int c = 0; c < NameEntry.cols(r); c++) {
                char ch = NameEntry.cell(r, c);
                String key = ch == NameEntry.OK ? "key_ok" : ch == ' ' ? "key_space" : null;
                if (key == null) continue;
                float cell = (W - 32) / NameEntry.cols(r) - 3;
                fit("key cap", key, Lang.t(key), w(REGULAR, KEY_TEXT, Lang.t(key)), cell - 2 * KEY_PAD);
            }
        } });
        verdict("name editor");
    }
}
