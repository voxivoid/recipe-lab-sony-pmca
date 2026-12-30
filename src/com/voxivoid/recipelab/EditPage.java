package com.voxivoid.recipelab;

import java.util.Arrays;

/**
 * The recipe's settings as tabs, with the names and the order of Recipe Lab Studio's recipe editor: Style, Light, Color,
 * Grading, Mixer, LUT (with a recipe that brings one) and Profile, then Quality, which is the camera's own. A tab holds
 * rows of {@link Params}: the ones that do something for the look staged ({@link Params#rowVisible}). Mixer and Grading hold
 * the same few for each of their colours or ranges, so they have a second line, the groups, between the tab and its values.
 *
 * The cursor is on one thing: the tab, a group, or a value. Centre goes in and MENU goes back a step; UP / DOWN never do
 * either: they walk the values, round and round, and on the tab go to the panel's other lines. From a value of a group
 * centre goes back to the groups, for the next one. LEFT / RIGHT pick a tab or a group, or change a value; any wheel or dial
 * does too, except that on a group it changes the picked value and takes the cursor there. Trash puts a value at its default;
 * on the tab it and MENU are the panel's own.
 *
 * What a key does and what the page shows is decided here; {@link EditPageView} draws it and MainActivity runs it.
 * Camera-free (tools/test.sh): no android.* import may appear here.
 */
final class EditPage {
    static final int STYLE = 0, LIGHT = 1, COLOR = 2, GRADING = 3, MIXER = 4, LUT = 5, PROFILE = 6, QUALITY = 7, TABS = 8;
    /** what a key did: not the page's (the shutter; on a tab, whatever works on the panel) · nothing · the cursor moved · a value changed · the user picked the quality · down, out of the page */
    static final int PASS = 0, NOTHING = 1, MOVED = 2, CHANGED = 3, QUALITY_PICKED = 4, BELOW = 5;
    /** what the cursor is on */
    static final int ON_TAB = 0, ON_GROUP = 1, ON_VALUE = 2;
    /** the last group of Grading: how the three ranges meet */
    static final int GROUP_BLEND = LutGrade.RANGES;
    /** the most values shown at once; a tab with more scrolls */
    static final int SHOWN = 5;

    private static final String[] TAB = { "tab_style", "tab_light", "tab_color", "tab_grading", "tab_mixer", "tab_lut", "tab_profile", "tab_quality" };
    private static final String[] BAND = { "lut_red", "lut_orange", "lut_yellow", "lut_green", "lut_aqua", "lut_blue", "lut_purple", "lut_magenta" };
    private static final String[] RANGE = { "lut_shadows", "lut_midtones", "lut_highlights", "lut_global", "lut_blending" };
    private static final String[] PROP = { "lut_hue", "lut_saturation", "lut_luminance" };
    private static final String[] TONE = { "lut_blacks", "lut_shadows", "lut_midtones", "lut_highlights", "lut_whites" };
    private static final String[] BLEND = { "lut_blending", "lut_balance" };
    /** the rows of each tab, top to bottom; Grading's and Mixer's come from their group */
    private static final int[][] ROWS = {
        { Params.R_LOOK, Params.R_STYLE, Params.R_SAT, Params.R_CON, Params.R_SHARP, Params.R_PE, Params.R_SUB },
        { Params.R_EV, Params.R_DRO, Params.R_TONE0, Params.R_TONE0 + 1, Params.R_TONE0 + 2, Params.R_TONE0 + 3, Params.R_TONE0 + 4 },
        { Params.R_WBMODE, Params.R_KELVIN, Params.R_AB, Params.R_GM },
        null, null,
        { Params.R_STRENGTH },
        { Params.R_GAMMA, Params.R_GAMUT, Params.R_BLACK, Params.R_BGAMMA, Params.R_BRANGE, Params.R_KNEE, Params.R_KSLOPE, Params.R_CSAT, Params.R_PHASE, Params.R_SCURVE },
        { Params.R_QUAL },
    };

    private int tab, on;
    private final int[] group = new int[TABS];
    /** the row picked last on each tab; on Mixer and Grading the value, the same one from group to group */
    private final int[] pick = new int[TABS];
    private int blend;                                          // the same for the blending group

    // ------------------------------------------------------------ where the cursor is
    int tab() { return tab; }
    /** ON_TAB, ON_GROUP or ON_VALUE */
    int on() { return on; }
    /** the cursor goes to the tab: it was left, or is entered again */
    void home() { on = ON_TAB; }

    /** the tabs a look has, in order: LUT only with a cube */
    static int[] tabs(LutLook.Cube cube) {
        int[] t = new int[cube == null ? TABS - 1 : TABS];
        for (int i = 0, n = 0; i < TABS; i++) if (i != LUT || cube != null) t[n++] = i;
        return t;
    }

    /** another recipe may lack the tab: then the first one */
    void settle(LutLook.Cube cube) { if (tab == LUT && cube == null) { tab = STYLE; on = ON_TAB; } }

    private static int groupsOf(int t) { return t == MIXER ? BAND.length : t == GRADING ? RANGE.length : 0; }
    /** how many groups the tab has: 0 for one without */
    int groups() { return groupsOf(tab); }
    int group() { return group[tab]; }

    private static int[] rowsOf(int t, int g, int[] edit) {
        if (t == MIXER || t == GRADING) {
            int first = (t == MIXER ? Params.R_MIX0 : Params.R_GRADE0) + g * PROP.length;
            int[] r = new int[t == GRADING && g == GROUP_BLEND ? BLEND.length : PROP.length];
            for (int i = 0; i < r.length; i++) r[i] = first + i;
            return r;
        }
        int[] all = ROWS[t], r = new int[all.length];
        int n = 0;
        for (int row : all) if (t == LUT || Params.rowVisible(row, edit)) r[n++] = row;
        return Arrays.copyOf(r, n);
    }

    /** the rows of {@link Params} the tab, or its group, shows, top to bottom */
    int[] rows(int[] edit) { return rowsOf(tab, group(), edit); }

    private boolean blending() { return tab == GRADING && group() == GROUP_BLEND; }

    /** which of {@link #rows} is picked: where centre and the wheel take the cursor */
    int item(int[] edit) {
        if (groups() > 0) return blending() ? blend : pick[tab];
        int[] rows = rows(edit);
        for (int i = 0; i < rows.length; i++) if (rows[i] == pick[tab]) return i;
        return 0;                                                // not picked yet, or what was is gone
    }

    private void pick(int item, int[] edit) {
        if (blending()) blend = item; else pick[tab] = groups() > 0 ? item : rows(edit)[item];
    }

    /** the first value shown, of a tab that has more than {@link #SHOWN}: the picked one is among them, the ones around it too */
    int first(int[] edit) { return Math.max(0, Math.min(item(edit) - SHOWN / 2, rows(edit).length - SHOWN)); }

    // ------------------------------------------------------------ the keys
    /**
     * One key press on the page, which moves the cursor or changes {@code edit}; repeats of a held key come here too.
     * {@code cube} is the one beside the rows, {@code recipeQuality} as {@link Params#step} takes it.
     */
    int key(int sc, int[] edit, LutLook.Cube cube, int recipeQuality) {
        settle(cube);
        int turn = Keys.turn(sc), side = sc == Keys.K_RIGHT ? 1 : sc == Keys.K_LEFT ? -1 : turn;
        if (on == ON_TAB) {
            if (side != 0) {
                int[] t = tabs(cube);
                for (int i = 0; i < t.length; i++) if (t[i] == tab) { tab = t[wrap(i, side, t.length)]; break; }
                return MOVED;
            }
            switch (sc) {
                case Keys.K_ENTER: on = inner(); return MOVED;
                case Keys.K_DOWN: return BELOW;
                default: return PASS;
            }
        }
        if (on == ON_GROUP && turn == 0) {
            if (side != 0) { group[tab] = wrap(group(), side, groups()); return MOVED; }
            switch (sc) {
                case Keys.K_MENU: case Keys.K_SK1: on = ON_TAB; return MOVED;
                case Keys.K_ENTER: on = ON_VALUE; return MOVED;
            }
            return own(sc) || sc == Keys.K_UP || sc == Keys.K_DOWN || Keys.isTrash(sc) ? NOTHING : PASS;
        }
        int item = item(edit), row = rows(edit)[item];
        pick(item, edit);                                        // the first of the tab counts as picked once it is used
        if (side != 0 || Keys.isTrash(sc)) {
            int[] was = edit.clone();
            boolean moved = on != ON_VALUE, quality = false;
            on = ON_VALUE;                                       // what a turn changes is what the cursor shows
            if (side != 0) quality = Params.step(edit, row, side, recipeQuality); else Params.reset(edit, row, recipeQuality);
            return Arrays.equals(was, edit) ? (moved ? MOVED : NOTHING) : quality ? QUALITY_PICKED : CHANGED;
        }
        switch (sc) {
            case Keys.K_UP: case Keys.K_DOWN: {
                int n = rows(edit).length;
                pick(wrap(item, sc == Keys.K_UP ? -1 : 1, n), edit);
                return n > 1 ? MOVED : NOTHING;
            }
            case Keys.K_ENTER: if (groups() == 0) return NOTHING; on = ON_GROUP; return MOVED;
            case Keys.K_MENU: case Keys.K_SK1: on = outer(); return MOVED;
        }
        return own(sc) ? NOTHING : PASS;
    }

    /** the keys that do nothing off the tab, where they would leave the value for something else */
    private static boolean own(int sc) { return sc == Keys.K_FN || sc == Keys.K_PLAY || sc == Keys.K_AEL || sc == Keys.K_C1 || sc == Keys.K_DISP; }

    /** a step in from the tab, and a step back from a value */
    private int inner() { return groups() > 0 ? ON_GROUP : ON_VALUE; }
    private int outer() { return groups() > 0 ? ON_GROUP : ON_TAB; }

    private static int wrap(int at, int dir, int n) { return (at + n + dir) % n; }

    // ------------------------------------------------------------ what it shows
    static String tabName(int t) { return Lang.t(TAB[t]); }
    String groupName(int g) { return Lang.t((tab == MIXER ? BAND : RANGE)[g]); }

    /** a row's name on its tab, which says the colour or the range where the tab's groups do */
    static String name(int row) {
        if (row >= Params.R_TONE0 && row <= Params.R_MIXEND) return Lang.t(TONE[row - Params.R_TONE0]);
        if (Params.mixRow(row)) return Lang.t(PROP[(row - Params.R_MIX0) % PROP.length]);
        if (Params.gradeRow(row)) {
            int i = row - Params.R_GRADE0, ranges = GROUP_BLEND * PROP.length;
            return Lang.t(i < ranges ? PROP[i % PROP.length] : BLEND[i - ranges]);
        }
        return Params.rowName(row);
    }

    /** the legend under it ({@link Keys#hints}); {@code edited}: the buttons that keep or drop the edits are under the tabs */
    int legend(boolean edited) {
        if (on == ON_TAB) return edited ? Keys.H_TABS_EDITED : Keys.H_TABS;
        if (tab == MIXER) return on == ON_GROUP ? Keys.H_MIXER : Keys.H_MIXER_VALUE;
        if (tab == GRADING) return on == ON_GROUP ? Keys.H_GRADING : Keys.H_GRADING_VALUE;
        return Keys.H_VALUE;
    }

    /** whether a tab holds a setting off the camera's neutral look: marked on it, so what is set is never hidden. Quality is not part of a look */
    static boolean changed(int t, int[] edit, LutLook.Cube cube) {
        if (t == QUALITY) return false;
        if (t == LUT) return cube != null;
        for (int g = 0; g < Math.max(1, groupsOf(t)); g++) if (off(rowsOf(t, g, edit), edit)) return true;
        return false;
    }

    /** the same for one of the tab's groups */
    boolean groupChanged(int g, int[] edit) { return off(rowsOf(tab, g, edit), edit); }

    private static boolean off(int[] rows, int[] edit) {
        for (int r : rows) if (r != Params.R_KELVIN && rowChanged(r, edit)) return true;   // a temperature counts where the white balance says so
        return false;
    }

    /** whether a row that shows is marked as off the neutral look; not EFFECT, which its own row says, nor the quality */
    static boolean rowChanged(int row, int[] edit) {
        return row != Params.R_LOOK && row != Params.R_QUAL && edit[row] != Params.def(row);
    }

    /** where on its track, 0 to 1, a row's value sits, and its default */
    static float place(int row, int[] edit) { return at(row, edit[row]); }
    static float defaultPlace(int row) { return at(row, Params.def(row)); }
    private static float at(int row, int v) {
        return Math.max(0, Math.min(1, (v - Params.ROW_MIN[row]) / (float) (Params.ROW_MAX[row] - Params.ROW_MIN[row])));   // the camera may hold more than the menu offers
    }

    /** the colour that stands for a group: a band's own, a range's tint, grey while it has none, or grey */
    int swatch(int g, int[] edit) {
        if (tab == MIXER) return hsv(LutMix.wheel(g), 1, 1);
        if (g == GROUP_BLEND) return GREY;
        int first = rowsOf(tab, g, edit)[0], sat = edit[first + LutGrade.SAT];
        return sat == 0 ? GREY : hsv(edit[first + LutGrade.HUE], 0.35f + 0.65f * sat / 100, 1);   // a weak tint must still show as one
    }

    /** the colours a row's value runs through, left to right, for its track; null where no colour says anything */
    int[] track(int row, int[] edit) {
        if (row == Params.R_KELVIN || row == Params.R_AB) return new int[] { COLD, WHITE, WARM };
        if (row == Params.R_GM) return new int[] { 0xFFE060D0, WHITE, 0xFF50C850 };
        if (row >= Params.R_TONE0 && row <= Params.R_MIXEND) return new int[] { BLACK, WHITE };
        if (groups() == 0 || blending()) return null;
        int item = row - rows(edit)[0], hue = tab == MIXER ? LutMix.wheel(group()) : edit[rows(edit)[LutGrade.HUE]];
        if (item == LutGrade.SAT) return new int[] { GREY, hsv(hue, 1, 1) };
        if (item == LutGrade.LUM) return new int[] { BLACK, tab == MIXER ? hsv(hue, 1, 1) : GREY, WHITE };
        int from = tab == MIXER ? hue - LutMix.HUE_MAX : 0, step = tab == MIXER ? LutMix.HUE_MAX : 60;
        int[] c = new int[tab == MIXER ? 3 : 7];
        for (int i = 0; i < c.length; i++) c[i] = hsv(from + i * step, 1, 1);
        return c;
    }

    static final int BLACK = 0xFF000000, WHITE = 0xFFFFFFFF, GREY = 0xFF999999, COLD = 0xFF4A90F0, WARM = 0xFFF0A030;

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
