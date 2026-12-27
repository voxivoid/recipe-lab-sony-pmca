package com.voxivoid.recipelab;

import android.content.Context;
import android.graphics.Typeface;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

/**
 * The typeface each display language ({@link Lang}) is drawn in. English, Vietnamese and the other Latin languages keep the camera's own font; Thai has its own,
 * also cut down by tools/subset-font.py.
 * Chinese, Japanese and Korean need the fonts in assets/fonts — the firmware font has no CJK or Hangul glyphs — which
 * tools/subset-font.py cuts down to what the tables use, one per script so each gets its own glyph forms. Vietnamese is
 * Latin with diacritics, which the firmware font draws. A font that will not load falls back to the camera's: the text
 * is then boxes, but the app still opens.
 */
final class UiFont {
    private UiFont() {}

    private static final String[] ASSET = {
        null,                                  // English
        "fonts/RecipeLabCJKsc-Regular.ttf",    // 简体中文
        "fonts/RecipeLabCJKtc-Regular.ttf",    // 繁體中文
        "fonts/RecipeLabCJKjp-Regular.ttf",    // 日本語
        "fonts/RecipeLabCJKkr-Regular.ttf",    // 한국어
        null,                                  // Tiếng Việt: Latin with diacritics, which the camera's font draws
        null, null, null, null, null, null,    // Deutsch, Español, Français, Bahasa Indonesia, Italiano, Bahasa Melayu
        null, null, null,                      // Nederlands, Polski, Português: Latin, Latin-1 and Latin Extended-A
        "fonts/RecipeLabThai-Regular.ttf",     // ไทย
        null,                                  // Türkçe
    };
    private static final Typeface[] LOADED = new Typeface[Lang.COUNT];

    /** the typeface of a language, loaded the first time it is asked for */
    static Typeface of(Context c, int lang) {
        if (ASSET[lang] == null) return Typeface.DEFAULT;
        if (LOADED[lang] == null) {
            try { LOADED[lang] = Typeface.createFromAsset(c.getAssets(), ASSET[lang]); }
            catch (Throwable t) { LOADED[lang] = Typeface.DEFAULT; }
        }
        return LOADED[lang];
    }

    /**
     * Every TextView under {@code v} in {@code tf}, each keeping the style its layout gave it. That style is kept in the
     * view's tag the first time, because a typeface without a bold face reports plain once it is set.
     */
    static void apply(View v, Typeface tf) {
        if (v instanceof TextView) {
            TextView t = (TextView) v;
            if (!(t.getTag() instanceof Integer)) t.setTag(t.getTypeface() == null ? Typeface.NORMAL : t.getTypeface().getStyle());
            t.setTypeface(tf, (Integer) t.getTag());
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) apply(g.getChildAt(i), tf);
        }
    }
}
