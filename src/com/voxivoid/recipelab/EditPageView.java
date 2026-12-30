package com.voxivoid.recipelab;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;

/**
 * Draws an {@link EditPage}. In the panel, under the recipe's name, only its tabs ({@link #setTabs}). With the cursor on
 * the page, in the panel's place over the bottom of the live view ({@link #set}): the recipe's name, its edit buttons, the tabs, the tab's
 * groups with their colour, the values of the tab, each on a track or between arrows, the key legend. Under the tabs there is
 * always room for {@link EditPage#SHOWN} values (the groups and their three take the same), so the tabs stay where they are
 * from one tab to the next. At most a third of the screen (ScreenBudget, in the tests), as the picture is what the page is about.
 */
public class EditPageView extends View {
    private static final int ACCENT = 0xFFF2B85C, BADGE_ACTIVE = 0xFF2E8B57, BADGE_PREVIEW = 0xFFB8741A, BADGE_EDITED = 0xFF3A6EA5, INK = 0xFF1A1208, WHITE = 0xFFFFFFFF, DIM = 0xB3FFFFFF;
    /** in dp; ScreenBudget holds the same numbers */
    static final int PAD = 12, TOP = 6, HEAD = 14, ROW = 16, GROUPS = 27, TABS = 18, BUTTONS = 18, GAP = 5, BOTTOM = 6, NAME = 150, VALUE = 52;

    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint(Paint.ANTI_ALIAS_FLAG), shade = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final float d;
    private final Legend legend;
    private Keys.Caps caps = Keys.Caps.UNKNOWN;
    private EditPage page;
    private int[] rows;
    private LutLook.Cube cube;
    private String title, note;
    private String[] buttons;
    private boolean open, preview, changed, keys;

    public EditPageView(Context c, AttributeSet a) {
        super(c, a);
        d = c.getResources().getDisplayMetrics().density;
        legend = new Legend(d);
    }

    public void setTypeface(Typeface tf) { text.setTypeface(tf); legend.setTypeface(tf); invalidate(); }
    void setCaps(Keys.Caps k) { caps = k; }

    /** the tabs alone, the cursor elsewhere on the panel */
    void setTabs(EditPage page, int[] rows, LutLook.Cube cube) {
        this.page = page; this.rows = rows; this.cube = cube; open = false;
        invalidate();
    }

    /**
     * The whole page. {@code title}: the recipe's name; {@code preview}, {@code changed}: its badges, as on the panel (PREVIEW
     * or ACTIVE, then EDITED); {@code note}: a warning, null for none; {@code buttons}: the labels of the panel's edit buttons, drawn under the name as the panel has them; {@code keys}: with the legend, which No keys hides here too.
     */
    void set(EditPage page, int[] rows, LutLook.Cube cube, String title, boolean preview, boolean changed, String note, String[] buttons, boolean keys) {
        this.page = page; this.rows = rows; this.cube = cube; this.title = title; this.preview = preview; this.changed = changed; this.note = note;
        this.buttons = buttons; this.keys = keys; open = true;
        requestLayout(); invalidate();                           // another tab may have more values
    }

    private Keys.Hints hints() { return Keys.hints(page.legend(), caps); }

    @Override
    protected void onMeasure(int w, int h) {
        float width = MeasureSpec.getSize(w), need = TABS * d;
        if (open && page != null) {
            need += (TOP + HEAD + 2 + (buttons.length > 0 ? BUTTONS + GAP : 0) + GAP + EditPage.SHOWN * ROW + BOTTOM) * d;
            if (keys) need += GAP * d + legend.height(legend.lines(width - 2 * PAD * d, hints()));
        }
        setMeasuredDimension((int) width, (int) Math.ceil(need));
    }

    @Override
    protected void onDraw(Canvas c) {
        if (page == null) return;
        float w = getWidth(), pad = PAD * d, y = TOP * d;
        if (!open) { tabs(c, 0, 0, w); return; }
        fill.setColor(0xB8000000); c.drawRect(0, 0, w, getHeight(), fill);

        head(c, pad, y, w - 2 * pad);
        y += (HEAD + 2) * d;
        if (buttons.length > 0) { buttons(c, pad, y); y += (BUTTONS + GAP) * d; }
        tabs(c, pad, y, w - 2 * pad);
        y += (TABS + GAP) * d;
        float legendTop = y + (EditPage.SHOWN * ROW + GAP) * d;
        if (page.groups() > 0) { groups(c, pad, y, w - 2 * pad); y += (GROUPS + GAP) * d; }

        int[] all = page.rows(rows);
        int first = page.first(rows), n = Math.min(EditPage.SHOWN, all.length);
        if (all.length > n) {                                    // the scroll bar, in the right margin
            float h = n * ROW * d, x = w - 6 * d;
            fill.setColor(0x33FFFFFF); c.drawRect(x, y, x + 2 * d, y + h, fill);
            fill.setColor(DIM); c.drawRect(x, y + h * first / all.length, x + 2 * d, y + h * (first + n) / all.length, fill);
        }
        for (int i = first; i < first + n; i++, y += ROW * d) {
            int row = all[i];
            boolean on = page.on() == EditPage.ON_VALUE && i == page.item(rows);
            float left = pad + NAME * d, right = w - pad - VALUE * d;
            if (on) { fill.setColor(0x26FFFFFF); r.set(pad - 5 * d, y, w - pad + 4 * d, y + ROW * d); c.drawRoundRect(r, 4 * d, 4 * d, fill); }
            style(11, on ? ACCENT : DIM, on, Paint.Align.LEFT); String name = EditPage.name(row);
            c.drawText(name, pad, baseline(y, ROW), text);
            if (EditPage.rowChanged(row, rows)) { fill.setColor(ACCENT); c.drawCircle(pad + text.measureText(name) + 5 * d, y + 6 * d, 2 * d, fill); }
            String value = Params.fmt(row, rows[row], rows);
            if (Params.isChoice(row)) {                          // where the tracks are, between arrows
                float cx = (left + right) / 2, cy = y + ROW * d / 2;
                style(11, on ? ACCENT : WHITE, true, Paint.Align.CENTER); c.drawText(value, cx, baseline(y, ROW), text);
                float half = Math.max(60 * d, text.measureText(value) / 2 + 10 * d);
                fill.setColor(on ? ACCENT : 0x66FFFFFF);
                arrow(c, cx - half, cy, -1); arrow(c, cx + half, cy, 1);
            } else {
                style(11, on ? ACCENT : WHITE, true, Paint.Align.RIGHT); c.drawText(value, w - pad, baseline(y, ROW), text);
                track(c, row, left, right, y + ROW * d / 2, on);
            }
        }
        if (keys) legend.drawWrapped(c, pad, legendTop, w - 2 * pad, hints());
    }

    /** the recipe's name, its badges, then a warning on the right, which gives way first */
    private void head(Canvas c, float x, float y, float w) {
        String name = title;
        if (page.tab() == EditPage.LUT && cube != null && !cube.name.equals(LutLook.CUBE_NAME)) name += "  ·  " + cube.name;   // which LUT it is the strength of
        String state = Lang.t(preview ? "state_preview" : "state_active"), mark = changed ? Lang.t("state_edited") : null;
        float badges = 8 * d + badgeWidth(state) + (mark == null ? 0 : 4 * d + badgeWidth(mark));
        style(10, WHITE, true, Paint.Align.LEFT);
        name = TextFit.ellipsize(name, width, w - badges);
        c.drawText(name, x, baseline(y, HEAD), text);
        float used = text.measureText(name) + 8 * d;
        used += badge(c, state, preview ? BADGE_PREVIEW : BADGE_ACTIVE, x + used, y);
        if (mark != null) used += 4 * d + badge(c, mark, BADGE_EDITED, x + used + 4 * d, y);
        used += 10 * d;
        if (note == null || w - used < 60 * d) return;
        style(9, ACCENT, false, Paint.Align.RIGHT); c.drawText(TextFit.ellipsize(note, width, w - used), x + w, baseline(y, HEAD), text);
    }

    /** the panel's edit buttons, none with the cursor: UP from the tabs goes to them */
    private void buttons(Canvas c, float x, float y) {
        style(12, WHITE, true, Paint.Align.LEFT);
        for (String s : buttons) {
            float bw = text.measureText(s) + 24 * d;
            fill.setColor(0x4DFFFFFF); r.set(x, y, x + bw, y + BUTTONS * d); c.drawRoundRect(r, 4 * d, 4 * d, fill);
            c.drawText(s, x + 12 * d, baseline(y, BUTTONS), text);
            x += bw + 6 * d;
        }
    }

    private float badgeWidth(String s) {
        style(9, WHITE, true, Paint.Align.LEFT);
        return text.measureText(s) + 12 * d;
    }

    /** one badge as the panel draws them (res/drawable/badge_*.xml); returns its width */
    private float badge(Canvas c, String s, int color, float x, float y) {
        float bw = badgeWidth(s);
        fill.setColor(color); r.set(x, y, x + bw, y + HEAD * d); c.drawRoundRect(r, 3 * d, 3 * d, fill);
        c.drawText(s, x + 6 * d, baseline(y, HEAD), text);
        return bw;
    }

    private final TextFit.Width width = new TextFit.Width() {
        public float of(String s, int start, int end) { return text.measureText(s, start, end); }
    };

    /** the tab line; orange is the cursor, and only one thing on the screen has it */
    private void tabs(Canvas c, float x, float y, float w) {
        int[] tabs = EditPage.tabs(cube);
        float tw = w / tabs.length;
        for (int i = 0; i < tabs.length; i++, x += tw) {
            boolean picked = tabs[i] == page.tab(), on = open && picked && page.on() == EditPage.ON_TAB;
            fill.setColor(on ? ACCENT : picked ? 0x40FFFFFF : 0x14FFFFFF);
            r.set(x + d, y, x + tw - d, y + TABS * d); c.drawRoundRect(r, 4 * d, 4 * d, fill);
            String name = EditPage.tabName(tabs[i]);
            style(10, on ? INK : picked ? WHITE : DIM, picked, Paint.Align.CENTER); c.drawText(name, x + tw / 2, baseline(y, TABS), text);
            if (EditPage.changed(tabs[i], rows, cube)) {
                fill.setColor(on ? INK : ACCENT); c.drawCircle(x + tw / 2 + text.measureText(name) / 2 + 5 * d, y + 6 * d, 2 * d, fill);
            }
        }
    }

    /** the colours or ranges of Mixer and Grading */
    private void groups(Canvas c, float x, float y, float w) {
        float tw = w / page.groups();
        for (int g = 0; g < page.groups(); g++, x += tw) {
            boolean picked = g == page.group(), on = picked && page.on() == EditPage.ON_GROUP;
            float cx = x + tw / 2;
            if (picked) { fill.setColor(on ? ACCENT : 0x33FFFFFF); r.set(x + d, y, x + tw - d, y + GROUPS * d); c.drawRoundRect(r, 4 * d, 4 * d, fill); }
            if (on) { fill.setColor(INK); r.set(cx - 12.5f * d, y + 2.5f * d, cx + 12.5f * d, y + 13.5f * d); c.drawRoundRect(r, 4 * d, 4 * d, fill); }   // an orange swatch on the orange box
            fill.setColor(page.swatch(g, rows)); r.set(cx - 11 * d, y + 4 * d, cx + 11 * d, y + 12 * d); c.drawRoundRect(r, 3 * d, 3 * d, fill);
            if (page.groupChanged(g, rows)) { fill.setColor(on ? INK : ACCENT); c.drawCircle(cx + 18 * d, y + 8 * d, 2 * d, fill); }
            style(9, on ? INK : picked ? WHITE : DIM, picked, Paint.Align.CENTER); c.drawText(page.groupName(g), cx, baseline(y + 14 * d, 12), text);
        }
    }

    /** a value's track: its colours, a notch at the default, and the value's mark */
    private void track(Canvas c, int row, float left, float right, float cy, boolean on) {
        int[] colors = page.track(row, rows);
        r.set(left, cy - 2.5f * d, right, cy + 2.5f * d);
        if (colors == null) { fill.setColor(0x66FFFFFF); c.drawRoundRect(r, 2.5f * d, 2.5f * d, fill); }
        else { shade.setShader(new LinearGradient(left, 0, right, 0, colors, null, Shader.TileMode.CLAMP)); c.drawRoundRect(r, 2.5f * d, 2.5f * d, shade); }
        float at = left + (right - left) * EditPage.defaultPlace(row);
        fill.setColor(WHITE); c.drawRect(at - 0.5f * d, cy + 3.5f * d, at + 0.5f * d, cy + 6 * d, fill);
        at = left + (right - left) * EditPage.place(row, rows);
        fill.setColor(0xFF000000); r.set(at - 3 * d, cy - 6 * d, at + 3 * d, cy + 6 * d); c.drawRoundRect(r, 2 * d, 2 * d, fill);
        fill.setColor(on ? ACCENT : WHITE); r.set(at - 2 * d, cy - 5 * d, at + 2 * d, cy + 5 * d); c.drawRoundRect(r, 1.5f * d, 1.5f * d, fill);
    }

    private final android.graphics.Path path = new android.graphics.Path();
    private void arrow(Canvas c, float x, float cy, int dir) {
        path.reset(); path.moveTo(x + dir * 4 * d, cy); path.lineTo(x, cy - 3.5f * d); path.lineTo(x, cy + 3.5f * d); path.close();
        c.drawPath(path, fill);
    }

    private void style(float size, int color, boolean bold, Paint.Align align) {
        text.setTextSize(size * d); text.setColor(color); text.setFakeBoldText(bold); text.setTextAlign(align);
    }

    /** where text is drawn to sit in the middle of a line {@code height} dp high from {@code top} */
    private float baseline(float top, float height) { return top + height * d / 2 - (text.ascent() + text.descent()) / 2; }
}
