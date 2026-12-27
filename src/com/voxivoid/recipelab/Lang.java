package com.voxivoid.recipelab;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * The display language: which one the app menu picked, which one that resolves to on this camera, and the text of
 * every message, label and legend in it.
 *
 * Text lives in one table per language ({@link TextEn}, {@link TextZhHans}, {@link TextZhHant}, {@link TextJa},
 * {@link TextKo}, {@link TextVi}, then {@link TextDe}, {@link TextEs}, {@link TextFr}, {@link TextId}, {@link TextIt}, {@link TextMs}, {@link TextNl}, {@link TextPl}, {@link TextPtPt}, {@link TextTh}, {@link TextTr}), a key → text pair
 * each. English is the source: a key another table lacks falls back to it. Recipe, brand, style, effect and quality
 * names are not in the English table at all — their canonical English lives in {@link Recipes} and {@link Params},
 * where the manifest, the favorites and the tests read it — so {@link #label} takes that canonical text as its
 * fallback, and only a translation adds the key.
 *
 * What the app writes to files (samples.txt, the RECIPLAB logs, custom recipes) stays English whatever the menu says:
 * compatibility reports quote those files. The few places that build file text from a label switch to English for
 * the length of it with {@link #use}.
 *
 * No android.* import may appear in this class (tools/test.sh).
 */
final class Lang {
    private Lang() {}

    /** the languages the tables hold, in menu order */
    static final int EN = 0, ZH_HANS = 1, ZH_HANT = 2, JA = 3, KO = 4, VI = 5,
        DE = 6, ES = 7, FR = 8, ID = 9, IT = 10, MS = 11, NL = 12, PL = 13, PT_PT = 14, TH = 15, TR = 16, COUNT = 17;
    /** the menu choice that follows the camera's own language */
    static final int AUTO = -1;
    /** how a choice is kept in the app's preferences: by code, so a new language never shifts a stored one */
    static final String[] CODES = { "en", "zh-Hans", "zh-Hant", "ja", "ko", "vi",
        "de", "es", "fr", "id", "it", "ms", "nl", "pl", "pt-PT", "th", "tr" };
    static final String AUTO_CODE = "auto";

    private static final String[][][] TABLES = { TextEn.TEXT, TextZhHans.TEXT, TextZhHant.TEXT, TextJa.TEXT, TextKo.TEXT, TextVi.TEXT,
        TextDe.TEXT, TextEs.TEXT, TextFr.TEXT, TextId.TEXT, TextIt.TEXT, TextMs.TEXT, TextNl.TEXT, TextPl.TEXT, TextPtPt.TEXT, TextTh.TEXT, TextTr.TEXT };
    private static final Map<String, String>[] TEXT = maps();
    private static int current = EN;

    @SuppressWarnings("unchecked")
    private static Map<String, String>[] maps() {
        Map<String, String>[] m = new Map[TABLES.length];
        for (int l = 0; l < TABLES.length; l++) {
            m[l] = new HashMap<String, String>();
            for (String[] kv : TABLES[l]) m[l].put(kv[0], kv[1]);
        }
        return m;
    }

    // ------------------------------------------------------------ the current language
    static int current() { return current; }

    /**
     * Switches the display language and returns the one it replaces. The menu calls it when the choice changes; file
     * output calls it around the text it writes, and restores the previous language after.
     */
    static int use(int lang) {
        int was = current;
        current = lang >= 0 && lang < COUNT ? lang : EN;
        return was;
    }

    // ------------------------------------------------------------ text
    /**
     * The text of {@code key} in the current language, with {@code args} put into its {@code %1$s}-style
     * placeholders. A key the current table lacks comes from English; a key English lacks comes back as itself, so a
     * missing one shows on screen instead of crashing the camera app (LangTest checks that none is missing).
     */
    static String t(String key, Object... args) {
        String s = TEXT[current].get(key);
        if (s == null) s = TEXT[EN].get(key);
        if (s == null) return key;
        return args.length == 0 ? s : String.format(Locale.US, s, args);   // Locale.US: digits stay ASCII whatever the camera's locale
    }

    /** a name whose canonical text is English data elsewhere: its translation in the current language, else {@code canonical} */
    static String label(String key, String canonical) {
        String s = current == EN ? null : TEXT[current].get(key);
        return s != null ? s : canonical;
    }

    /** whether a language's own table holds a key — for the tests, which check every table is complete */
    static boolean has(int lang, String key) { return TEXT[lang].containsKey(key); }

    /** the keys and texts of a language's table, in the order they are written */
    static String[][] table(int lang) { return TABLES[lang]; }

    /**
     * {@code s} in capitals, by the current language's rule: Turkish keeps the dot of i ("İ") and has a dotless one
     * ("I"). For translated text only — an English name (a brand) takes Locale.US, or "Fujifilm" gets dotted capitals.
     */
    static String upper(String s) { return s.toUpperCase(current == TR ? new Locale("tr", "TR") : Locale.US); }

    /**
     * A key made from canonical text: lower case, every run of anything but a letter or a digit a single underscore.
     * "Kodak Tri-X 400" → "kodak_tri_x_400", "posterization-bw" → "posterization_bw".
     */
    static String slug(String s) {
        StringBuilder b = new StringBuilder();
        boolean gap = false;
        for (char ch : s.toLowerCase(Locale.US).toCharArray()) {
            if ((ch >= 'a' && ch <= 'z') || (ch >= '0' && ch <= '9')) { if (gap && b.length() > 0) b.append('_'); b.append(ch); gap = false; }
            else gap = true;
        }
        return b.toString();
    }

    // ------------------------------------------------------------ the menu choice
    /** the choices the language page lists: follow the camera, then each language */
    static final int[] CHOICES = { AUTO, EN, ZH_HANS, ZH_HANT, JA, KO, VI, DE, ES, FR, ID, IT, MS, NL, PL, PT_PT, TH, TR };

    /** the language page's columns: enough for every choice to show at once, each column read top to bottom */
    static final int PAGE_COLUMNS = 2;
    static final int PAGE_LINES = (COUNT + 1 + PAGE_COLUMNS - 1) / PAGE_COLUMNS;

    /** where a choice is in {@link #CHOICES}; Auto's place for an unknown one */
    static int indexOf(int choice) {
        for (int i = 0; i < CHOICES.length; i++) if (CHOICES[i] == choice) return i;
        return 0;
    }

    /** up / down or a wheel: the next place in the list, on into the other column and round */
    static int nextIndex(int index, int dir) { return (index + CHOICES.length + dir) % CHOICES.length; }

    /** left / right: the same line of the column beside, wrapping; the column's last choice where it is shorter */
    static int sideIndex(int index, int dir) {
        int column = (index / PAGE_LINES + PAGE_COLUMNS + dir) % PAGE_COLUMNS;
        return Math.min(column * PAGE_LINES + index % PAGE_LINES, CHOICES.length - 1);
    }

    /** the Language row's value: "Auto" in the current language, a language by its own name in its own script */
    static String choiceLabel(int choice) {
        return choice == AUTO ? t("lang_auto") : TEXT[choice].get("lang_name");
    }

    /** the language a choice shows its label in: the current one for Auto, the language itself for the others */
    static int choiceScript(int choice) { return choice == AUTO ? current : choice; }

    /** a stored preference back to a choice; anything unknown — nothing stored yet, a dropped language — is Auto */
    static int parseChoice(String code) {
        for (int l = 0; l < CODES.length; l++) if (CODES[l].equals(code)) return l;
        return AUTO;
    }

    static String choiceCode(int choice) { return choice == AUTO ? AUTO_CODE : CODES[choice]; }

    /**
     * The language the camera itself is set to, from its locale: Traditional Chinese for Taiwan, Hong Kong and Macau
     * (or a Hant script tag), Simplified for any other Chinese, every other language with a table for its own code
     * (Spain's Spanish for any Spanish, Portugal's Portuguese for any Portuguese; Indonesian also by "in", the code
     * Java's Locale reports for it), English for everything else — there is no table for it.
     */
    static int fromLocale(String language, String country) {
        String l = language == null ? "" : language.toLowerCase(Locale.US);
        if (l.equals("in")) return ID;
        if (l.equals("pt")) return PT_PT;
        for (int i = JA; i < COUNT; i++) if (CODES[i].equals(l)) return i;
        if (!"zh".equals(l)) return EN;
        String c = country == null ? "" : country.toUpperCase(Locale.US);
        return c.equals("TW") || c.equals("HK") || c.equals("MO") || c.equals("HANT") ? ZH_HANT : ZH_HANS;
    }

    /** the language a choice shows: the camera's for Auto, else the one chosen */
    static int resolve(int choice, String language, String country) {
        return choice == AUTO ? fromLocale(language, country) : choice;
    }
}
