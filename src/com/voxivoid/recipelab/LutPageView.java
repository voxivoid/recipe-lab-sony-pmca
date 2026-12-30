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
 * Draws a {@link LutPage} over the bottom of the live view: the values of the picked tab, each on a track in the colours it
 * runs through, then the tabs with their colour, then the key legend. The tabs stay where they are when a tab has more
 * values than another; the box grows upwards. At most a third of the screen (ScreenBudget, in the tests), as the picture is
 * what the page is about.
 */
public class LutPageView extends View {
    private static final int ACCENT = 0xFFF2B85C, INK = 0xFF1A1208, WHITE = 0xFFFFFFFF, DIM = 0xB3FFFFFF;
    /** in dp; ScreenBudget holds the same numbers */
    static final int PAD = 12, TOP = 6, HEAD = 13, ROW = 16, TABS = 27, GAP = 5, BOTTOM = 6, NAME = 118, VALUE = 40;

    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint(Paint.ANTI_ALIAS_FLAG), shade = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final float d;
    private final Legend legend;
    private Keys.Caps caps = Keys.Caps.UNKNOWN;
    private LutPage page;
    private int[] rows;
    private boolean unseen, keys;

    public LutPageView(Context c, AttributeSet a) {
        super(c, a);
        d = c.getResources().getDisplayMetrics().density;
        legend = new Legend(d);
    }

    public void setTypeface(Typeface tf) { text.setTypeface(tf); legend.setTypeface(tf); invalidate(); }
    void setCaps(Keys.Caps k) { caps = k; }

    /** {@code unseen}: live view did not take the last change; {@code keys}: with the legend, which No keys hides here too */
    void set(LutPage page, int[] rows, boolean unseen, boolean keys) {
        this.page = page; this.rows = rows; this.unseen = unseen; this.keys = keys;
        requestLayout(); invalidate();                           // another tab may have more values
    }

    @Override
    protected void onMeasure(int w, int h) {
        float need = page == null ? 0 : (TOP + HEAD + page.items() * ROW + GAP + TABS + BOTTOM) * d + (keys ? GAP * d + legend.height() : 0);
        setMeasuredDimension(MeasureSpec.getSize(w), (int) Math.ceil(need));
    }

    @Override
    protected void onDraw(Canvas c) {
        if (page == null) return;
        float w = getWidth(), pad = PAD * d, y = TOP * d;
        fill.setColor(0xB8000000); c.drawRect(0, 0, w, getHeight(), fill);

        style(9, DIM, true, Paint.Align.LEFT); c.drawText(page.title(), pad, baseline(y, HEAD), text);
        if (unseen) { style(9, ACCENT, false, Paint.Align.RIGHT); c.drawText(Lang.t("lut_unseen"), w - pad, baseline(y, HEAD), text); }
        y += HEAD * d;

        for (int i = 0; i < page.items(); i++, y += ROW * d) {
            boolean on = page.onValue() && i == page.item();
            if (on) { fill.setColor(0x26FFFFFF); r.set(pad - 6 * d, y, w - pad + 6 * d, y + ROW * d); c.drawRoundRect(r, 4 * d, 4 * d, fill); }
            style(11, on ? ACCENT : DIM, on, Paint.Align.LEFT); c.drawText(page.itemName(i), pad, baseline(y, ROW), text);
            style(11, on ? ACCENT : WHITE, true, Paint.Align.RIGHT); c.drawText(page.value(i, rows), w - pad, baseline(y, ROW), text);
            track(c, i, pad + NAME * d, w - pad - VALUE * d, y + ROW * d / 2, on);
        }
        y += GAP * d;

        float tw = (w - 2 * pad) / page.tabs();
        for (int t = 0; t < page.tabs(); t++) {
            boolean picked = t == page.tab(), on = picked && !page.onValue();   // orange is the cursor, and only one thing has it
            float x = pad + t * tw, cx = x + tw / 2;
            if (picked) { fill.setColor(on ? ACCENT : 0x33FFFFFF); r.set(x + d, y, x + tw - d, y + TABS * d); c.drawRoundRect(r, 4 * d, 4 * d, fill); }
            if (on) { fill.setColor(INK); r.set(cx - 12.5f * d, y + 2.5f * d, cx + 12.5f * d, y + 13.5f * d); c.drawRoundRect(r, 4 * d, 4 * d, fill); }   // an orange swatch on the orange tab
            fill.setColor(page.swatch(t, rows)); r.set(cx - 11 * d, y + 4 * d, cx + 11 * d, y + 12 * d); c.drawRoundRect(r, 3 * d, 3 * d, fill);
            if (page.changed(t, rows)) { fill.setColor(on ? INK : WHITE); c.drawCircle(cx + 18 * d, y + 8 * d, 2 * d, fill); }
            style(9, on ? INK : picked ? WHITE : DIM, picked, Paint.Align.CENTER); c.drawText(page.tabName(t), cx, baseline(y + 14 * d, 12), text);
        }
        y += (TABS + GAP) * d;
        if (keys) legend.draw(c, pad, y + legend.height() / 2, w - 2 * pad, Keys.hints(page.legend(), caps));
    }

    /** a value's track: its colours, a notch at the default, and the value's mark */
    private void track(Canvas c, int item, float left, float right, float cy, boolean on) {
        int[] colors = page.track(item, rows);
        r.set(left, cy - 2.5f * d, right, cy + 2.5f * d);
        if (colors == null) { fill.setColor(0x66FFFFFF); c.drawRoundRect(r, 2.5f * d, 2.5f * d, fill); }
        else { shade.setShader(new LinearGradient(left, 0, right, 0, colors, null, Shader.TileMode.CLAMP)); c.drawRoundRect(r, 2.5f * d, 2.5f * d, shade); }
        float at = left + (right - left) * page.defaultPlace(item);
        fill.setColor(WHITE); c.drawRect(at - 0.5f * d, cy + 3.5f * d, at + 0.5f * d, cy + 6 * d, fill);
        at = left + (right - left) * page.place(item, rows);
        fill.setColor(0xFF000000); r.set(at - 3 * d, cy - 6 * d, at + 3 * d, cy + 6 * d); c.drawRoundRect(r, 2 * d, 2 * d, fill);
        fill.setColor(on ? ACCENT : WHITE); r.set(at - 2 * d, cy - 5 * d, at + 2 * d, cy + 5 * d); c.drawRoundRect(r, 1.5f * d, 1.5f * d, fill);
    }

    private void style(float size, int color, boolean bold, Paint.Align align) {
        text.setTextSize(size * d); text.setColor(color); text.setFakeBoldText(bold); text.setTextAlign(align);
    }

    /** where text is drawn to sit in the middle of a line {@code height} dp high from {@code top} */
    private float baseline(float top, float height) { return top + height * d / 2 - (text.ascent() + text.descent()) / 2; }
}
