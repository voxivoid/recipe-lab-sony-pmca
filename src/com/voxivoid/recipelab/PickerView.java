package com.voxivoid.recipelab;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewTreeObserver;

import java.util.ArrayList;
import java.util.List;

/**
 * Two-column recipe browser: groups left, recipes of the highlighted group right. Canvas-drawn.
 * The first group is All (every recipe), the second Favorites (the marked recipes, in marking order), the third Custom
 * (the custom recipes from the memory card, A to Z); the rest are the brands.
 *
 * The wheel normally invalidates only the recipe column. Paint the actual clip directly:
 * copying a translucent full-screen bitmap took over 100 ms per frame on the A6300.
 */
public class PickerView extends View implements ViewTreeObserver.OnPreDrawListener {
    private static final int ACCENT = 0xFFF2B85C, INK = 0xFF1A1208;

    private final Paint sel = new Paint(Paint.ANTI_ALIAS_FLAG),
            head = new Paint(Paint.ANTI_ALIAS_FLAG), item = new Paint(Paint.ANTI_ALIAS_FLAG), small = new Paint(Paint.ANTI_ALIAS_FLAG), rule = new Paint(),
            track = new Paint(Paint.ANTI_ALIAS_FLAG), thumb = new Paint(Paint.ANTI_ALIAS_FLAG), tagBg = new Paint(Paint.ANTI_ALIAS_FLAG),
            star = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final Rect clip = new Rect();
    private final float d;
    private final Legend legend;
    private Keys.Caps caps = Keys.Caps.UNKNOWN;
    private final Paint outline = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int selected = 0, column = 1, group = 0;              // column: 0 groups, 1 recipes · group: Favorites.ALL, .GROUP, .CUSTOM or a brand
    private List<Integer> favs = new ArrayList<Integer>();
    private Library lib = new Library();
    private boolean card = true;                                  // a memory card is in, so custom recipes can be kept
    private final BrowserTiming timing;                           // what the wheel's burst costs, measured over the frames
    // the rows' text, kept per recipe index: the list redraws every wheel step, and the names, the lines under them
    // and the tag are the same text every time. Kept until the library moves (its revision), the language switches
    // (its code) or the list is built over another library.
    private Library rowLib; private int rowRev = -1, rowLang = -1;
    private String[] rowNames, rowOriginals, rowBrands;
    private String jpegTag; private int jpegTagLang = -1;        // Lang.t is a lookup per row: kept for the language
    // Last drawn state: whether the next invalidation can leave the brand column alone.
    private int chromeW = -1, chromeH = -1, chromeGroup, chromeCol, chromeMode, chromeLang, chromeRev, chromeFavsN, chromeVer = -1;
    private Library chromeLib; private Keys.Caps chromeCaps; private boolean chromeCard; private List<Integer> chromeFavs;
    private int typeVer;

    /** the burst capture: the activity records the wheel's steps over the same object the frames are measured on */
    BrowserTiming timing() { return timing; }

    public PickerView(Context c, AttributeSet a) {
        super(c, a);
        d = c.getResources().getDisplayMetrics().density;
        legend = new Legend(d);
        timing = new BrowserTiming();
        sel.setColor(ACCENT);
        outline.setColor(ACCENT); outline.setStyle(Paint.Style.STROKE); outline.setStrokeWidth(1.5f * d);
        head.setColor(0x99FFFFFF); head.setTextSize(9 * d); head.setFakeBoldText(true);
        item.setColor(0xFFFFFFFF); item.setTextSize(13 * d);
        small.setColor(0x99FFFFFF); small.setTextSize(10 * d);
        rule.setColor(0x33FFFFFF);
        track.setColor(0x26FFFFFF); thumb.setColor(0xCCF2B85C);
    }

    /** what the key probe found; until it is set only the universal keys are named */
    public void setCaps(Keys.Caps k) { caps = k; invalidate(); }

    /** the display language's typeface ({@link UiFont}) */
    public void setTypeface(Typeface tf) { head.setTypeface(tf); item.setTypeface(tf); small.setTypeface(tf); legend.setTypeface(tf); typeVer++; invalidate(); }

    /**
     * The highlighted recipe, the active column, the group the left column is on, the favorites in
     * marking order, the recipes with the custom ones, and whether a memory card is in.
     */
    public void set(int recipe, int col, int grp, List<Integer> favorites, Library library, boolean cardIn) {
        selected = recipe; column = col; group = grp; favs = favorites; lib = library; card = cardIn;
        if (BrowserTiming.ENABLED) timing.drawStart(SystemClock.uptimeMillis());
        // Request only the moving column. Android may widen the dirty region (e.g. a
        // toast disappeared), so onDraw always honours the actual canvas clip.
        if (column == Params.COL_RECIPES && chromeValid(getWidth(), getHeight(), hintMode()))
            invalidate((int) (getWidth() * 0.30f), 0, getWidth(), getHeight());
        else invalidate();
    }

    private int hintMode() {
        return column == Params.COL_GROUPS ? Keys.H_BRANDS : lib.isCustom(selected) ? Keys.H_RECIPES_CUSTOM : Keys.H_RECIPES;
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (BrowserTiming.ENABLED) getViewTreeObserver().addOnPreDrawListener(this);
    }

    @Override protected void onDetachedFromWindow() {
        if (BrowserTiming.ENABLED) getViewTreeObserver().removeOnPreDrawListener(this);
        super.onDetachedFromWindow();
    }

    @Override public boolean onPreDraw() {
        if (BrowserTiming.ENABLED && getVisibility() == VISIBLE) timing.preDraw(SystemClock.uptimeMillis());
        return true;
    }

    @Override public boolean isOpaque() { return true; }

    @Override
    protected void onDraw(Canvas c) {
        if (BrowserTiming.ENABLED) timing.drawFrame(SystemClock.uptimeMillis());
        int wi = getWidth(), hi = getHeight();
        float w = wi, h = hi, pad = 12 * d;
        int mode = hintMode();
        Keys.Hints hints = Keys.hints(mode, caps);
        long fillAt = BrowserTiming.ENABLED ? SystemClock.uptimeMillis() : -1;
        c.drawColor(0xFF101010);
        long chromeAt = BrowserTiming.ENABLED ? SystemClock.uptimeMillis() : -1;
        drawChrome(c, wi, hi, pad, hints, mode);
        long rightAt = BrowserTiming.ENABLED ? SystemClock.uptimeMillis() : -1;
        drawRecipes(c, w, h, pad, hints);
        if (BrowserTiming.ENABLED) {
            long end = SystemClock.uptimeMillis();
            if (c.getClipBounds(clip) && clip.intersect(0, 0, wi, hi))
                timing.clip(clip.width() * clip.height(), wi * hi);
            timing.drawEnd(end, fillAt, chromeAt, rightAt);
        }
    }

    /** A mode change can rewrap the legend and change the space for both columns. */
    private boolean chromeValid(int wi, int hi, int mode) {
        return chromeW == wi && chromeH == hi && chromeGroup == group && chromeCol == column
                && chromeMode == mode && chromeLang == Lang.current() && chromeLib == lib && chromeRev == lib.revision()
                && chromeFavs == favs && chromeFavsN == favs.size() && chromeCard == card
                && chromeCaps == caps && chromeVer == typeVer;
    }

    /** Brand column, headers, rules and legend, clipped by the view's canvas. */
    private void drawChrome(Canvas c, int wi, int hi, float pad, Keys.Hints hints, int mode) {
        float w = wi, h = hi;

        int g = group;
        float colX = w * 0.30f;                                 // divider
        float legTop = h - pad - legend.height(legend.lines(w - 2 * pad, hints)) + 2 * d;   // the legend, on as many lines as it needs
        float top = pad + 12 * d, bottom = legTop - 6 * d;      // header / footer reserved
        float sbW = 4 * d;                                      // scrollbar width
        head.setColor(column == 0 ? ACCENT : 0x99FFFFFF);
        c.drawText(Lang.t("picker_brand"), pad, pad + 7 * d, head);
        head.setColor(column == 1 ? ACCENT : 0x99FFFFFF);
        c.drawText(Favorites.groupName(g).toUpperCase() + "  ·  " + Favorites.groupCount(g, favs, lib), colX + pad, pad + 7 * d, head);
        head.setColor(0x99FFFFFF);
        c.drawLine(colX, pad, colX, h - pad, rule);
        c.drawLine(pad, top + 3 * d, w - pad, top + 3 * d, rule);

        // ---- left: All, Favorites, Custom, then the brands
        int ng = Favorites.groupRows(), gRow = Favorites.groupRow(g);
        float listTop = top + 6 * d, listH = bottom - listTop;
        float rowH = 24 * d;
        int gVisible = Math.max(1, (int) (listH / rowH));
        int gFirst = ng > gVisible ? Math.max(0, Math.min(gRow - gVisible / 2, ng - gVisible)) : 0;
        float gRight = colX - 8 * d - (ng > gVisible ? sbW + 4 * d : 0);
        float y = listTop;
        for (int i = gFirst; i < Math.min(ng, gFirst + gVisible); i++, y += rowH) {
            int gi = Favorites.groupAt(i);
            boolean on = i == gRow, active = on && column == 0;
            if (on) { r.set(pad - 4 * d, y, gRight, y + rowH); c.drawRoundRect(r, 3 * d, 3 * d, active ? sel : outline); }
            item.setColor(active ? INK : on || gi < 0 ? ACCENT : 0xCCFFFFFF); item.setFakeBoldText(on);   // All, Favorites and Custom in the accent
            c.drawText(Favorites.groupName(gi), pad, y + rowH / 2 + item.getTextSize() * 0.36f, item);
            small.setColor(active ? 0xAA1A1208 : 0x66FFFFFF);
            String n = String.valueOf(Favorites.groupCount(gi, favs, lib));
            c.drawText(n, gRight - 6 * d - small.measureText(n), y + rowH / 2 + small.getTextSize() * 0.36f, small);
            if (i == Favorites.SPECIAL_ROWS - 1) c.drawLine(pad, y + rowH - d, gRight, y + rowH - d, rule);   // set apart from the brands
        }
        item.setFakeBoldText(false);
        if (ng > gVisible) scrollbar(c, colX - 6 * d - sbW, listTop, listH, sbW, gFirst, gVisible, ng);

        // ---- footer: icon legend
        c.drawLine(pad, legTop - 2 * d, w - pad, legTop - 2 * d, rule);
        legend.drawWrapped(c, pad, legTop, w - 2 * pad, hints);

        chromeW = wi; chromeH = hi; chromeGroup = group; chromeCol = column; chromeMode = mode; chromeLang = Lang.current();
        chromeLib = lib; chromeRev = lib.revision(); chromeFavs = favs; chromeFavsN = favs.size(); chromeCard = card;
        chromeCaps = caps; chromeVer = typeVer;
    }

    /** the right column: the group's recipes, windowed around the highlight — the only part a wheel step moves */
    private void drawRecipes(Canvas c, float w, float h, float pad, Keys.Hints hints) {
        int g = group;
        boolean favGroup = g == Favorites.GROUP, mixed = favGroup || g == Favorites.ALL;   // mixed: rows of several brands
        int count = Favorites.groupCount(g, favs, lib);
        float colX = w * 0.30f;
        float legTop = h - pad - legend.height(legend.lines(w - 2 * pad, hints)) + 2 * d;
        float top = pad + 12 * d, bottom = legTop - 6 * d;
        float listTop = top + 6 * d, listH = bottom - listTop;
        float sbW = 4 * d;
        float x = colX + pad;
        rows();                                                   // the names and the lines under them, kept per recipe
        if (count == 0) {                                       // an empty Favorites or Custom group says so, and how to fill it
            item.setColor(0xCCFFFFFF);
            c.drawText(Favorites.emptyTitle(g, card), x, listTop + 20 * d, item);
            small.setColor(0x99FFFFFF);
            c.drawText(Favorites.emptyHint(g), x, listTop + 36 * d, small);
        } else {
            float rh = 26 * d;
            int visible = Math.max(1, (int) (listH / rh));
            int selPos = Math.max(0, Favorites.positionIn(g, selected, favs, lib));
            int first = 0;
            boolean scroll = count > visible;
            if (scroll) { first = Math.max(0, Math.min(selPos - visible / 2, count - visible)); }
            float xr = w - pad - (scroll ? sbW + 6 * d : 0);
            float y = listTop;
            for (int k = first; k < Math.min(count, first + visible); k++, y += rh) {
                int idx = Favorites.recipeAt(g, k, favs, lib);
                boolean on = idx == selected, active = on && column == 1;
                if (on) { r.set(x - 4 * d, y, xr, y + rh); c.drawRoundRect(r, 3 * d, 3 * d, active ? sel : outline); }
                Recipes.Recipe rc = lib.get(idx);
                item.setColor(active ? INK : on ? ACCENT : 0xFFFFFFFF); item.setFakeBoldText(on);
                // under the name only what tells recipes apart: the brand in All and Favorites, the canonical name under a
                // translated one — the values are on the chips once it is picked. A row with neither centres its name
                String original = rowOriginals[idx], brand = mixed ? rowBrands[idx] : null;
                String detail = brand != null && original != null ? brand + "  ·  " + original : brand != null ? brand : original;
                c.drawText(rowNames[idx], x, detail == null ? y + rh / 2 + item.getTextSize() * 0.36f : y + 13 * d, item);
                small.setColor(active ? 0xAA1A1208 : 0x80FFFFFF);
                if (detail != null) c.drawText(detail, x, y + 22 * d, small);
                // a Picture Effect recipe works only as JPEG: say so; every other recipe needs no tag
                float tx = rc.isEffect() ? tag(c, jpegTag(), xr - 4 * d, y, active, active ? 0x331A1208 : 0x55B8741A, active ? INK : 0xCCFFFFFF) : xr;
                if (!favGroup && favs.contains(idx)) { star.setColor(active ? INK : ACCENT); Legend.star(c, tx - 4 * d - 6 * d, y + 11 * d, 6 * d, star); }
            }
            item.setFakeBoldText(false);
            if (scroll) scrollbar(c, w - pad - sbW, listTop, listH, sbW, first, visible, count);
        }
    }

    /**
     * The rows' text, built when the library moves, the language switches or another library arrives — the brand
     * list redraws every wheel step, and a step changes which rows are on screen, not their text.
     */
    private void rows() {
        int n = Library.BASE + lib.customCount();
        if (rowNames != null && rowLib == lib && rowRev == lib.revision() && rowLang == Lang.current()) return;
        rowNames = new String[n]; rowOriginals = new String[n]; rowBrands = new String[n];
        for (int i = 0; i < n; i++) {
            Recipes.Recipe rc = lib.get(i);
            rowNames[i] = Recipes.displayName(rc);
            rowOriginals[i] = Recipes.originalName(rc);
            rowBrands[i] = Recipes.groupLabel(rc.group);
        }
        rowLib = lib; rowRev = lib.revision(); rowLang = Lang.current();
    }

    /** the JPEG tag's text, kept for the language like the rows' */
    private String jpegTag() {
        if (jpegTag == null || jpegTagLang != Lang.current()) { jpegTag = Lang.t("tag_jpeg_only"); jpegTagLang = Lang.current(); }
        return jpegTag;
    }

    /** a small pill ending at {@code right} on the row at {@code y}; returns its left edge */
    private float tag(Canvas c, String text, float right, float y, boolean active, int bgColor, int textColor) {
        float tw = head.measureText(text) + 8 * d, tx = right - tw;
        r.set(tx, y + 5 * d, tx + tw, y + 17 * d);
        tagBg.setColor(bgColor);
        c.drawRoundRect(r, 2 * d, 2 * d, tagBg);
        head.setColor(textColor);
        c.drawText(text, tx + 4 * d, y + 14 * d, head);
        head.setColor(0x99FFFFFF);
        return tx;
    }

    /** vertical scrollbar: track + thumb proportional to the visible window */
    private void scrollbar(Canvas c, float x, float top, float height, float width, int first, int visible, int total) {
        r.set(x, top, x + width, top + height); c.drawRoundRect(r, width / 2, width / 2, track);
        float thumbH = Math.max(12 * d, height * visible / total);
        float thumbY = top + (height - thumbH) * first / Math.max(1, total - visible);
        r.set(x, thumbY, x + width, thumbY + thumbH); c.drawRoundRect(r, width / 2, width / 2, thumb);
    }
}
