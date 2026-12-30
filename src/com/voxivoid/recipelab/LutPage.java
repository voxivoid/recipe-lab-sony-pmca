package com.voxivoid.recipelab;

/**
 * The two pages over live view that edit what goes into the 3D LUT: the colour mixer (eight colours, then the tone points)
 * and the grading wheels (three ranges, the whole picture, then blending and balance). One of the strip's chips opens each
 * ({@link #of}). The cursor is on the tabs, where LEFT / RIGHT pick one, or on a value, where LEFT / RIGHT change it and
 * trash puts it at its default. Centre goes from one to the other; UP / DOWN walk the values and, past either end, the tabs.
 * Any wheel or dial changes the value from both, taking the cursor to it. MENU leaves. The values are rows of
 * {@link Params}, so the page holds only where the cursor is.
 *
 * What a key does and what the page shows is decided here; {@link LutPageView} draws it and MainActivity runs it.
 * Camera-free (tools/test.sh): no android.* import may appear here.
 */
final class LutPage {
    static final int MIXER = 0, GRADING = 1, KINDS = 2;
    /** what a key did: not the page's (the shutter) · nothing · the cursor moved · the value changed · leave the page */
    static final int PASS = 0, NOTHING = 1, MOVED = 2, CHANGED = 3, BACK = 4;
    /** the tab after the colours, and the one after the ranges */
    static final int TAB_TONE = LutMix.BANDS, TAB_BLEND = LutGrade.RANGES;

    private static final String[] COLOR = { "lut_red", "lut_orange", "lut_yellow", "lut_green", "lut_aqua", "lut_blue", "lut_purple", "lut_magenta", "lut_tone" };
    private static final String[] RANGE = { "lut_shadows", "lut_midtones", "lut_highlights", "lut_global", "lut_blending" };
    private static final String[] PROP = { "lut_hue", "lut_saturation", "lut_luminance" };
    private static final String[] TONE = { "lut_blacks", "lut_shadows", "lut_midtones", "lut_highlights", "lut_whites" };
    private static final String[] BLEND = { "lut_blending", "lut_balance" };

    final int kind;
    private int tab, prop, last;                                // prop: the value picked on the colour tabs, kept from one to the next; last: on the last tab

    private boolean onValue;                                    // the cursor is on the picked value, not on the tabs

    LutPage(int kind) { this.kind = kind; }

    /** the page a chip opens, or -1 for a chip that is edited in place */
    static int of(int chip) { return chip == Params.R_MIXER ? MIXER : chip == Params.R_GRADE ? GRADING : -1; }

    // ------------------------------------------------------------ where the highlight is
    /** the names of a tab's values, by key */
    private String[] keys(int t) { return t < tabs() - 1 ? PROP : kind == MIXER ? TONE : BLEND; }

    int tabs() { return kind == MIXER ? COLOR.length : RANGE.length; }
    int tab() { return tab; }
    /** how many values the tab has */
    int items() { return keys(tab).length; }
    /** whether the cursor is on the picked value; else it is on the tab */
    boolean onValue() { return onValue; }
    /** the value picked, top to bottom: where centre and the wheel take the cursor */
    int item() { return tab < tabs() - 1 ? prop : last; }

    /** the row of {@link Params} a tab's value is */
    int row(int t, int item) { return (kind == MIXER ? Params.R_MIX0 : Params.R_GRADE0) + t * PROP.length + item; }
    /** the row the wheel changes */
    int row() { return row(tab, item()); }

    // ------------------------------------------------------------ the keys
    /** one key press on the page, which moves the cursor or changes {@code edit}; repeats of a held key come here too */
    int key(int sc, int[] edit) {
        int dir = Keys.turn(sc), row = row(), was = edit[row];
        boolean moved = dir != 0 && !onValue;
        if (dir != 0) onValue = true;                            // what a turn changes is what the cursor shows
        else if (onValue) dir = sc == Keys.K_RIGHT ? 1 : sc == Keys.K_LEFT ? -1 : 0;
        if (dir != 0) Params.step(edit, row, dir, 0);
        else if (Keys.isTrash(sc)) { if (onValue) edit[row] = Params.def(row); }
        else switch (sc) {
            case Keys.K_LEFT: case Keys.K_RIGHT: tab = wrap(tab, sc == Keys.K_RIGHT ? 1 : -1, tabs()); return MOVED;
            case Keys.K_UP: case Keys.K_DOWN: {                  // a ring: the tabs, then the values top to bottom
                int to = wrap(onValue ? item() + 1 : 0, sc == Keys.K_DOWN ? 1 : -1, items() + 1);
                onValue = to > 0;
                if (onValue) { if (tab < tabs() - 1) prop = to - 1; else last = to - 1; }
                return MOVED;
            }
            case Keys.K_ENTER: onValue = !onValue; return MOVED;
            case Keys.K_MENU: case Keys.K_SK1: onValue = false; return BACK;   // it opens on the tabs
            case Keys.K_FN: case Keys.K_PLAY: case Keys.K_AEL: case Keys.K_C1: case Keys.K_DISP: return NOTHING;
            default: return PASS;
        }
        return edit[row] != was ? CHANGED : moved ? MOVED : NOTHING;
    }

    private static int wrap(int at, int dir, int n) { return (at + n + dir) % n; }

    // ------------------------------------------------------------ what it shows
    String title() { return Params.rowName(kind == MIXER ? Params.R_MIXER : Params.R_GRADE); }
    String tabName(int t) { return Lang.t((kind == MIXER ? COLOR : RANGE)[t]); }
    String itemName(int item) { return Lang.t(keys(tab)[item]); }
    String value(int item, int[] edit) { int r = row(tab, item); return Params.fmt(r, edit[r], edit); }

    /** the legend under it ({@link Keys#hints}) */
    int legend() {
        if (onValue) return kind == MIXER ? Keys.H_MIXER_VALUE : Keys.H_GRADING_VALUE;
        return kind == MIXER ? Keys.H_MIXER : Keys.H_GRADING;
    }

    /** whether a tab holds a value that is not at its default */
    boolean changed(int t, int[] edit) {
        for (int i = 0; i < keys(t).length; i++) if (edit[row(t, i)] != Params.def(row(t, i))) return true;
        return false;
    }

    /** where on its track, 0 to 1, a value sits, and its default */
    float place(int item, int[] edit) { return at(row(tab, item), edit[row(tab, item)]); }
    float defaultPlace(int item) { return at(row(tab, item), Params.def(row(tab, item))); }
    private static float at(int row, int v) { return (v - Params.ROW_MIN[row]) / (float) (Params.ROW_MAX[row] - Params.ROW_MIN[row]); }

    /** the colour that stands for a tab: a band's own, a range's tint, grey while it has none, or grey */
    int swatch(int t, int[] edit) {
        if (t == tabs() - 1) return GREY;
        if (kind == MIXER) return hsv(LutMix.wheel(t), 1, 1);
        int sat = edit[row(t, LutGrade.SAT)];
        return sat == 0 ? GREY : hsv(edit[row(t, LutGrade.HUE)], 0.35f + 0.65f * sat / 100, 1);   // a weak tint must still show as one
    }

    /** the colours a value runs through, left to right, for its track; null where no colour says anything */
    int[] track(int item, int[] edit) {
        if (tab == tabs() - 1) return kind == MIXER ? new int[] { BLACK, WHITE } : null;
        int hue = kind == MIXER ? LutMix.wheel(tab) : edit[row(tab, LutGrade.HUE)];
        if (item == LutGrade.SAT) return new int[] { GREY, hsv(hue, 1, 1) };
        if (item == LutGrade.LUM) return new int[] { BLACK, kind == MIXER ? hsv(hue, 1, 1) : GREY, WHITE };
        int from = kind == MIXER ? hue - LutMix.HUE_MAX : 0, step = kind == MIXER ? LutMix.HUE_MAX : 60;
        int[] c = new int[kind == MIXER ? 3 : 7];
        for (int i = 0; i < c.length; i++) c[i] = hsv(from + i * step, 1, 1);
        return c;
    }

    static final int BLACK = 0xFF000000, WHITE = 0xFFFFFFFF, GREY = 0xFF999999;

    /** a colour of the wheel (0 red, 120 green, 240 blue; any angle), as opaque ARGB */
    static int hsv(int hue, float sat, float val) {
        float h = ((hue % 360) + 360) % 360 / 60f;
        int c = 0xFF;
        for (int n = 5; n > 0; n -= 2) {                         // red, green, blue
            float k = (n + h) % 6;
            c = c << 8 | Math.round(255 * (val - val * sat * Math.max(0, Math.min(1, Math.min(k, 4 - k)))));
        }
        return c;
    }
}
