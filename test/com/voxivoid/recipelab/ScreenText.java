package com.voxivoid.recipelab;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * How wide the camera draws a string: the font each display language is drawn in ({@link UiFont}), its advances
 * ({@link TtfMetrics}), at a pixel size. Test-side; the camera measures with a Paint.
 *
 * Fonts. English and the Latin languages are drawn in the camera's firmware font, Droid Sans: Typeface.DEFAULT, or its
 * bold face for a TextView whose style is bold (UiFont.apply keeps that style). The tests read the Gingerbread copy
 * from AOSP that tools/fetch-test-fonts.sh puts in out/test-fonts/ (not committed). Chinese, Japanese, Korean and Thai
 * are drawn in the bundled assets/fonts/RecipeLab*.ttf, which have no bold face: a bold TextView and every
 * {@code setFakeBoldText} paint are drawn emboldened, on the regular advances — so {@link Face#BOLD} changes the
 * width of the Latin languages only. A character the bundled font lacks is drawn by the camera's own font.
 *
 * Widths. Android 2.3 draws without subpixel positioning: each glyph's advance is rounded to whole pixels, and the
 * run is their sum — no kerning, no shaping. The firmware's hinting may move a glyph's advance by a pixel; that is
 * the error of this model.
 */
final class ScreenText {
    private ScreenText() {}

    /** a TextView with textStyle bold / Typeface.DEFAULT_BOLD; Canvas paints with setFakeBoldText measure as REGULAR */
    enum Face { REGULAR, BOLD }

    static final File FONT_DIR = new File(System.getenv("RECIPELAB_TEST_FONTS") != null ? System.getenv("RECIPELAB_TEST_FONTS") : "out/test-fonts");
    static final File DROID = new File(FONT_DIR, "DroidSans.ttf"), DROID_BOLD = new File(FONT_DIR, "DroidSans-Bold.ttf");
    /** the bundled font of each language (UiFont.ASSET); null where the camera's own font draws it */
    static final String[] BUNDLED = {
        null,
        "assets/fonts/RecipeLabCJKsc-Regular.ttf",
        "assets/fonts/RecipeLabCJKtc-Regular.ttf",
        "assets/fonts/RecipeLabCJKjp-Regular.ttf",
        "assets/fonts/RecipeLabCJKkr-Regular.ttf",
        null,
        null, null, null, null, null, null, null, null, null,
        "assets/fonts/RecipeLabThai-Regular.ttf",
        null,
    };

    private static TtfMetrics droid, droidBold;
    private static final TtfMetrics[] BUNDLED_METRICS = new TtfMetrics[Lang.COUNT];

    /** whether the camera's font is here to measure with: tools/fetch-test-fonts.sh puts it there */
    static boolean available() { return DROID.isFile() && DROID_BOLD.isFile(); }

    static String missingMessage() {
        return "the camera's font (" + DROID + ") is not here: run tools/fetch-test-fonts.sh (tools/test.sh does) to measure text";
    }

    private static synchronized void load() {
        if (droid != null) return;
        try {
            droid = TtfMetrics.load(DROID);
            droidBold = TtfMetrics.load(DROID_BOLD);
            for (int l = 0; l < Lang.COUNT; l++) if (BUNDLED[l] != null) BUNDLED_METRICS[l] = TtfMetrics.load(new File(BUNDLED[l]));
        } catch (Exception e) { throw new IllegalStateException("cannot read the fonts: " + e, e); }
    }

    /** the font {@code cp} is drawn in, in {@code lang} with {@code face} */
    private static TtfMetrics font(int lang, Face face, int cp) {
        load();
        TtfMetrics own = BUNDLED_METRICS[lang];
        if (own != null && own.has(cp)) return own;                 // bundled fonts have no bold face: emboldened, same advances
        return face == Face.BOLD ? droidBold : droid;
    }

    /** how wide {@code s} is drawn at {@code px} pixels in {@code lang}, {@code face} */
    static float width(int lang, Face face, float px, String s) { return width(lang, face, px, s, 0, s.length()); }

    static float width(int lang, Face face, float px, String s, int start, int end) {
        float w = 0;
        for (int i = start; i < end; ) {
            int cp = s.codePointAt(i);
            i += Character.charCount(cp);
            TtfMetrics f = font(lang, face, cp);
            w += Math.round(f.advance(cp) * px / f.unitsPerEm);
        }
        return w;
    }

    /** the same, as the {@link TextFit.Width} the app's own fitting code takes */
    static TextFit.Width measure(final int lang, final Face face, final float px) {
        return new TextFit.Width() {
            @Override public float of(String s, int start, int end) { return width(lang, face, px, s, start, end); }
        };
    }

    /** {@code s} broken as the app breaks it ({@link TextFit#lines}), its toasts included; at least one line */
    static List<String> wrap(int lang, Face face, float px, float max, String s) {
        List<String> out = TextFit.lines(s, measure(lang, face, px), max);
        if (out.isEmpty()) out.add("");
        return out;
    }

    private static boolean cjk(int cp) {
        return (cp >= 0x3000 && cp <= 0x9FFF) || (cp >= 0xF900 && cp <= 0xFAFF) || (cp >= 0xFF00 && cp <= 0xFFEF);
    }
}
