package com.voxivoid.recipelab;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * Recipe browser: either the classic two-column full-screen browser ({@link DevTools#PICKER_CLASSIC})
 * or the optional Fujifilm-style translucent dual vertical roll over Live View ({@link DevTools#PICKER_FUJI}).
 * Canvas-drawn.
 */
public class PickerView extends View {
    private static final int ACCENT = 0xFFF2B85C, INK = 0xFF1A1208, FUJI_RED = 0xFFE0483E, SKY = 0xFF78C8FF;

    private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG), edge = new Paint(Paint.ANTI_ALIAS_FLAG), sel = new Paint(Paint.ANTI_ALIAS_FLAG),
            head = new Paint(Paint.ANTI_ALIAS_FLAG), item = new Paint(Paint.ANTI_ALIAS_FLAG), small = new Paint(Paint.ANTI_ALIAS_FLAG), rule = new Paint(),
            track = new Paint(Paint.ANTI_ALIAS_FLAG), thumb = new Paint(Paint.ANTI_ALIAS_FLAG), tagBg = new Paint(Paint.ANTI_ALIAS_FLAG),
            star = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint(Paint.ANTI_ALIAS_FLAG), codePaint = new Paint(Paint.ANTI_ALIAS_FLAG),
            tiny = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final Path tri = new Path();
    private final float d;
    private final Legend legend;
    private Keys.Caps caps = Keys.Caps.UNKNOWN;
    private final Paint outline = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int selected = 0, column = 1, group = 0;              // classic mode: column 0 groups, 1 recipes
    private boolean fujiMode = false;
    private int fujiCat = FujiRoll.CAT_FUJI;
    private boolean activeApplied = false;                        // true when highlighted recipe matches stored active recipe
    private List<Integer> favs = new ArrayList<Integer>();
    private Library lib = new Library();
    private boolean card = true;                                  // a memory card is in, so custom recipes can be kept

    public PickerView(Context c, AttributeSet a) {
        super(c, a);
        d = c.getResources().getDisplayMetrics().density;
        legend = new Legend(d);
        bg.setColor(0xF0101010);
        edge.setColor(0x66F2B85C); edge.setStyle(Paint.Style.STROKE); edge.setStrokeWidth(d);
        sel.setColor(ACCENT);
        outline.setColor(ACCENT); outline.setStyle(Paint.Style.STROKE); outline.setStrokeWidth(1.5f * d);
        head.setColor(0x99FFFFFF); head.setTextSize(9 * d); head.setFakeBoldText(true);
        item.setColor(0xFFFFFFFF); item.setTextSize(13 * d);
        small.setColor(0x99FFFFFF); small.setTextSize(10 * d);
        codePaint.setTextSize(10.5f * d); codePaint.setFakeBoldText(true); codePaint.setTextAlign(Paint.Align.CENTER);
        tiny.setTextSize(8 * d); tiny.setFakeBoldText(true);
        rule.setColor(0x33FFFFFF);
        track.setColor(0x26FFFFFF); thumb.setColor(0xCCF2B85C);
    }

    /** what the key probe found; until it is set only the universal keys are named */
    public void setCaps(Keys.Caps k) { caps = k; invalidate(); }

    /** the display language's typeface ({@link UiFont}) */
    public void setTypeface(Typeface tf) {
        head.setTypeface(tf); item.setTypeface(tf); small.setTypeface(tf);
        codePaint.setTypeface(tf); tiny.setTypeface(tf); legend.setTypeface(tf);
        invalidate();
    }

    /** Classic two-column full-screen browser state. */
    public void set(int recipe, int col, int grp, List<Integer> favorites, Library library, boolean cardIn) {
        fujiMode = false;
        selected = recipe; column = col; group = grp; favs = favorites; lib = library; card = cardIn; invalidate();
    }

    /** Fujifilm-style translucent dual vertical roll state (inner roll = recipes via wheel, outer roll = groups via top dial / left-right). */
    public void setFuji(int recipe, int cat, boolean applied, List<Integer> favorites, Library library, boolean cardIn) {
        fujiMode = true;
        selected = recipe; fujiCat = cat; activeApplied = applied; favs = favorites; lib = library; card = cardIn; invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        if (fujiMode) { drawFujiRoll(c); return; }
        drawClassic(c);
    }

    private void drawFujiRoll(Canvas c) {
        float w = getWidth(), h = getHeight(), pad = 8 * d;
        float footH = 20 * d, footTop = h - footH;
        float rollTop = 23 * d, rollBot = footTop - 5 * d, rollH = Math.max(80 * d, rollBot - rollTop);
        boolean singleWheel = caps != null && caps.singleRotary;

        // Two parallel translucent vertical rolls on the right edge (proportioned for 3" LCD)
        float redW = Math.min(48 * d, w * 0.115f);
        float blueW = Math.min(54 * d, w * 0.130f);
        float redRight = w - 6 * d, redLeft = redRight - redW;
        float blueRight = redLeft - 5 * d, blueLeft = blueRight - blueW;

        // Top-left slim translucent header pill
        String hdr = "FILM SIM  ·  " + FujiRoll.fullName(fujiCat);
        head.setColor(0xFFFFFFFF);
        float hdrW = Math.min(blueLeft - pad * 2, head.measureText(hdr) + 16 * d);
        r.set(pad, 5 * d, pad + hdrW, 20 * d);
        fill.setColor(0xA80E1014);
        c.drawRoundRect(r, 3 * d, 3 * d, fill);
        c.drawText(ellipsize(hdr, head, hdrW - 12 * d), pad + 7 * d, 15.5f * d, head);

        // Tiny dark header pills right above the two vertical rolls ("WHEEL" / "DIAL" or "< / >")
        drawRoleTag(c, "WHEEL", blueLeft, blueRight, 5 * d, 19 * d, SKY);
        drawRoleTag(c, singleWheel ? "< / >" : "DIAL", redLeft, redRight, 5 * d, 19 * d, ACCENT);

        // Roll tracks (translucent dark smoked glass so live view shines through)
        fill.setColor(0xC00C0E12);
        r.set(blueLeft, rollTop, blueRight, rollBot); c.drawRoundRect(r, 4 * d, 4 * d, fill);
        r.set(redLeft, rollTop, redRight, rollBot); c.drawRoundRect(r, 4 * d, 4 * d, fill);

        // ---- Outer roll: 7 major category groups (controlled by Top Dial / Left-Right)
        float grpH = rollH / FujiRoll.CATS;
        for (int g = 0; g < FujiRoll.CATS; g++) {
            float gy0 = rollTop + g * grpH, gy1 = gy0 + grpH, gym = (gy0 + gy1) / 2f;
            boolean on = g == fujiCat;
            int cnt = FujiRoll.count(g, favs, lib);
            if (on) {
                r.set(redLeft + 2 * d, gy0 + 2 * d, redRight - 2 * d, gy1 - 2 * d);
                fill.setColor(ACCENT);
                c.drawRoundRect(r, 3.5f * d, 3.5f * d, fill);
                // Pointer triangle pointing left toward the inner recipe roll
                tri.reset();
                tri.moveTo(redLeft - 2.5f * d, gym);
                tri.lineTo(redLeft + 2.5f * d, gym - 3.5f * d);
                tri.lineTo(redLeft + 2.5f * d, gym + 3.5f * d);
                tri.close();
                c.drawPath(tri, fill);
            } else if (g < FujiRoll.CATS - 1) {
                c.drawLine(redLeft + 6 * d, gy1, redRight - 6 * d, gy1, rule);
            }
            codePaint.setTextSize((on ? 9.5f : 8.5f) * d);
            codePaint.setColor(on ? INK : cnt > 0 ? 0xDDFFFFFF : 0x66FFFFFF);
            c.drawText(FujiRoll.shortName(g), (redLeft + redRight) / 2f, gym - 1 * d, codePaint);
            tiny.setTextAlign(Paint.Align.CENTER);
            tiny.setColor(on ? 0xCC1A1208 : 0x77FFFFFF);
            c.drawText(String.valueOf(cnt), (redLeft + redRight) / 2f, gym + 8.5f * d, tiny);
        }
        tiny.setTextAlign(Paint.Align.LEFT);

        // ---- Inner roll: recipes in active category (controlled by Rear Wheel / Up-Down)
        int count = FujiRoll.count(fujiCat, favs, lib);
        int visible = 7;
        float slotH = rollH / visible;
        float callW = Math.min(184 * d, blueLeft - pad - 4 * d);
        float callLeft = blueLeft - callW;

        if (count == 0) {
            // Empty FAV or CUSTOM roll: crisp translucent callout explaining how to populate it
            float cy0 = rollTop + rollH * 0.34f, cy1 = cy0 + 54 * d;
            r.set(callLeft, cy0, blueLeft + 2 * d, cy0 + 21 * d);
            fill.setColor(0xEEFFFFFF); c.drawRoundRect(r, 3 * d, 3 * d, fill);
            r.set(callLeft, cy0 + 20 * d, blueLeft + 2 * d, cy1);
            fill.setColor(0xBF10141C); c.drawRoundRect(r, 3 * d, 3 * d, fill);
            item.setTextSize(11.5f * d); item.setFakeBoldText(true); item.setColor(INK);
            String title = fujiCat == FujiRoll.CAT_FAV ? Favorites.emptyTitle(Favorites.GROUP, card) : Favorites.emptyTitle(Favorites.CUSTOM, card);
            c.drawText(ellipsize(title, item, callW - 14 * d), callLeft + 8 * d, cy0 + 14.5f * d, item);
            small.setTextSize(9.5f * d); small.setColor(0xDDFFFFFF);
            String hint = fujiCat == FujiRoll.CAT_FAV ? Favorites.emptyHint(Favorites.GROUP) : Favorites.emptyHint(Favorites.CUSTOM);
            c.drawText(ellipsize(hint, small, callW - 14 * d), callLeft + 8 * d, cy0 + 36 * d, small);
        } else {
            int selPos = Math.max(0, FujiRoll.positionIn(fujiCat, selected, favs, lib));
            int first = count > visible ? Math.max(0, Math.min(selPos - visible / 2, count - visible)) : 0;
            int shown = Math.min(visible, count - first);
            float actY0 = rollTop;

            for (int k = 0; k < shown; k++) {
                int pos = first + k;
                int idx = FujiRoll.recipeAt(fujiCat, pos, favs, lib);
                Recipes.Recipe rc = lib.get(idx);
                boolean on = idx == selected;
                float sy0 = rollTop + k * slotH, sy1 = sy0 + slotH, sym = (sy0 + sy1) / 2f;
                if (on) actY0 = sy0;

                String code = FujiRoll.badgeCode(rc);
                int stripe = FujiRoll.stripeColor(rc);

                if (on) {
                    // Fuji frosted-white active frame joined seamlessly to the callout box
                    r.set(blueLeft - 2 * d, sy0 - 1.5f * d, blueRight + 1 * d, sy1 + 1.5f * d);
                    fill.setColor(0xEEFFFFFF);
                    c.drawRoundRect(r, 3 * d, 3 * d, fill);
                    // Red notch on left edge
                    fill.setColor(FUJI_RED);
                    c.drawRect(blueLeft + 2 * d, sym - 1 * d, blueLeft + 9 * d, sym + 1 * d, fill);
                    // Dark film canister tile + color stripe
                    float bx0 = blueLeft + 12 * d, by0 = sy0 + 4.5f * d, bx1 = blueRight - 5 * d, by1 = sy1 - 4.5f * d;
                    r.set(bx0, by0, bx1, by1);
                    fill.setColor(INK); c.drawRoundRect(r, 2.5f * d, 2.5f * d, fill);
                    fill.setColor(stripe); c.drawRect(bx0, by0, bx0 + 4.5f * d, by1, fill);
                    codePaint.setTextSize((code.length() >= 4 ? 8.2f : 9.8f) * d);
                    codePaint.setColor(0xFFFFFFFF);
                    c.drawText(code, bx0 + 4.5f * d + (bx1 - bx0 - 4.5f * d) / 2f, sym + codePaint.getTextSize() * 0.36f, codePaint);
                } else {
                    // Mechanical tick notch on left edge
                    fill.setColor(0x88FFFFFF);
                    c.drawRect(blueLeft + 3 * d, sym - 0.6f * d, blueLeft + 8 * d, sym + 0.6f * d, fill);
                    // Light translucent film canister badge
                    float bx0 = blueLeft + 12 * d, by0 = sy0 + 6 * d, bx1 = blueRight - 6 * d, by1 = sy1 - 6 * d;
                    r.set(bx0, by0, bx1, by1);
                    fill.setColor(Math.abs(pos - selPos) == 1 ? 0xCBEBEEF4 : 0x8CEBEEF4);
                    c.drawRoundRect(r, 2 * d, 2 * d, fill);
                    fill.setColor(stripe); c.drawRect(bx0, by0, bx0 + 3.8f * d, by1, fill);
                    codePaint.setTextSize((code.length() >= 4 ? 7.6f : 8.8f) * d);
                    codePaint.setColor(INK);
                    c.drawText(code, bx0 + 3.8f * d + (bx1 - bx0 - 3.8f * d) / 2f, sym + codePaint.getTextSize() * 0.36f, codePaint);
                }
            }

            // ---- Floating translucent callout box extending left from active recipe row
            Recipes.Recipe cur = lib.get(selected);
            float callH = 66 * d;
            float cy0 = Math.max(rollTop, Math.min(actY0 - 1.5f * d, rollBot - callH));
            float cy1 = cy0 + callH;

            // Bright top title strip
            r.set(callLeft, cy0, blueLeft + 2 * d, cy0 + 23 * d);
            fill.setColor(0xEEFFFFFF); c.drawRoundRect(r, 3 * d, 3 * d, fill);
            // Dark translucent lower body strip (live view shows through)
            r.set(callLeft, cy0 + 22 * d, blueLeft + 2 * d, cy1);
            fill.setColor(0xBF10141C); c.drawRoundRect(r, 3 * d, 3 * d, fill);

            // Title + optional PP tag + Favorite star
            float tr = blueLeft - 6 * d;
            if (favs.contains(selected)) {
                star.setColor(0xFFD48814);
                Legend.star(c, tr - 4.5f * d, cy0 + 11.5f * d, 4.8f * d, star);
                tr -= 13 * d;
            }
            if (cur.hasProfile()) {
                String ppTag = "PP";
                float tw = tiny.measureText(ppTag) + 8 * d;
                r.set(tr - tw, cy0 + 5 * d, tr, cy0 + 18 * d);
                fill.setColor(0xE0181C24); c.drawRoundRect(r, 2 * d, 2 * d, fill);
                tiny.setColor(ACCENT);
                c.drawText(ppTag, tr - tw + 4 * d, cy0 + 14 * d, tiny);
                tr -= tw + 5 * d;
            }
            item.setTextSize(11.5f * d); item.setFakeBoldText(true); item.setColor(INK);
            c.drawText(ellipsize(Favorites.upperName(Recipes.displayName(cur)), item, tr - (callLeft + 8 * d)), callLeft + 8 * d, cy0 + 15.5f * d, item);
            item.setFakeBoldText(false);

            // Lower summary line + metadata line
            small.setTextSize(9.5f * d); small.setColor(0xEEFFFFFF);
            String sum = cur.summary();
            c.drawText(ellipsize(sum, small, callW - 16 * d), callLeft + 8 * d, cy0 + 37 * d, small);
            c.drawLine(callLeft + 8 * d, cy0 + 44 * d, blueLeft - 6 * d, cy0 + 44 * d, rule);
            String brand = cur.isCustom() ? Lang.t("group_custom") : Recipes.groupLabel(cur.group);
            String meta = (selPos + 1) + "/" + count + "  ·  " + brand + (activeApplied ? "  ·  " + Lang.t("state_active") : "");
            small.setTextSize(8.8f * d); small.setColor(activeApplied ? 0xFF6CC48A : ACCENT);
            c.drawText(ellipsize(meta, small, callW - 16 * d), callLeft + 8 * d, cy0 + 57 * d, small);
        }

        // Bottom slim translucent hint strip
        fill.setColor(0xCC0A0C10);
        c.drawRect(0, footTop, w, h, fill);
        c.drawLine(0, footTop, w, footTop, rule);
        small.setTextSize(8.5f * d); small.setColor(0xCCFFFFFF);
        String groupCtrl = singleWheel ? "< / >" : "DIAL";
        String fnHint = caps != null && caps.hasFn() ? "  ·  Fn: Chips" : "";
        String hintLine = "WHEEL: Recipe  ·  " + groupCtrl + ": Group  ·  OK: Apply" + fnHint + "  ·  MENU(hold): Menu  ·  MENU: Exit";
        c.drawText(ellipsize(hintLine, small, w - 2 * pad), pad, footTop + 13 * d, small);
        // Restore paint defaults for classic mode
        item.setTextSize(13 * d); small.setTextSize(10 * d);
    }

    private void drawRoleTag(Canvas c, String label, float left, float right, float top, float bottom, int color) {
        r.set(left, top, right, bottom);
        fill.setColor(0xA80E1014);
        c.drawRoundRect(r, 2.5f * d, 2.5f * d, fill);
        tiny.setTextAlign(Paint.Align.CENTER);
        tiny.setColor(color);
        c.drawText(label, (left + right) / 2f, bottom - 4 * d, tiny);
        tiny.setTextAlign(Paint.Align.LEFT);
    }

    private static String ellipsize(String s, final Paint p, float max) {
        return TextFit.ellipsize(s, new TextFit.Width() {
            @Override public float of(String t, int start, int end) { return p.measureText(t, start, end); }
        }, max);
    }

    private void drawClassic(Canvas c) {
        float w = getWidth(), h = getHeight(), pad = 12 * d;
        c.drawRect(0, 0, w, h, bg);

        int g = group;
        boolean favGroup = g == Favorites.GROUP, mixed = favGroup || g == Favorites.ALL;   // mixed: rows of several brands
        int count = Favorites.groupCount(g, favs, lib);
        float colX = w * 0.30f;                                 // divider
        int mode = column == 0 ? Keys.H_BRANDS : lib.isCustom(selected) ? Keys.H_RECIPES_CUSTOM : Keys.H_RECIPES;
        Keys.Hints hints = Keys.hints(mode, caps);
        float legTop = h - pad - legend.height(legend.lines(w - 2 * pad, hints)) + 2 * d;   // the legend, on as many lines as it needs
        float top = pad + 12 * d, bottom = legTop - 6 * d;      // header / footer reserved
        float sbW = 4 * d;                                      // scrollbar width
        head.setColor(column == 0 ? ACCENT : 0x99FFFFFF);
        c.drawText(Lang.t("picker_brand"), pad, pad + 7 * d, head);
        head.setColor(column == 1 ? ACCENT : 0x99FFFFFF);
        c.drawText(Favorites.upperName(Favorites.groupName(g)) + "  ·  " + Favorites.groupCount(g, favs, lib), colX + pad, pad + 7 * d, head);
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

        // ---- right: the group's recipes, windowed around the highlight
        float x = colX + pad;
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
            y = listTop;
            for (int k = first; k < Math.min(count, first + visible); k++, y += rh) {
                int idx = Favorites.recipeAt(g, k, favs, lib);
                boolean on = idx == selected, active = on && column == 1;
                if (on) { r.set(x - 4 * d, y, xr, y + rh); c.drawRoundRect(r, 3 * d, 3 * d, active ? sel : outline); }
                Recipes.Recipe rc = lib.get(idx);
                item.setColor(active ? INK : on ? ACCENT : 0xFFFFFFFF); item.setFakeBoldText(on);
                // under the name only what tells recipes apart: the brand in All and Favorites, the canonical name under a
                // translated one — the values are on the chips once it is picked. A row with neither centres its name
                String original = Recipes.originalName(rc), brand = mixed ? Recipes.groupLabel(rc.group) : null;
                String detail = brand != null && original != null ? brand + "  ·  " + original : brand != null ? brand : original;
                c.drawText(Recipes.displayName(rc), x, detail == null ? y + rh / 2 + item.getTextSize() * 0.36f : y + 13 * d, item);
                small.setColor(active ? 0xAA1A1208 : 0x80FFFFFF);
                if (detail != null) c.drawText(detail, x, y + 22 * d, small);
                // a Picture Effect recipe works only as JPEG: say so; every other recipe needs no tag
                float tx = rc.isEffect() ? tag(c, Lang.t("tag_jpeg_only"), xr - 4 * d, y, active, active ? 0x331A1208 : 0x55B8741A, active ? INK : 0xCCFFFFFF) : xr;
                if (!favGroup && favs.contains(idx)) { star.setColor(active ? INK : ACCENT); Legend.star(c, tx - 4 * d - 6 * d, y + 11 * d, 6 * d, star); }
            }
            item.setFakeBoldText(false);
            if (scroll) scrollbar(c, w - pad - sbW, listTop, listH, sbW, first, visible, count);
        }

        // ---- footer: icon legend
        c.drawLine(pad, legTop - 2 * d, w - pad, legTop - 2 * d, rule);
        legend.drawWrapped(c, pad, legTop, w - 2 * pad, hints);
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
