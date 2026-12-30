package com.voxivoid.recipelab;

import static com.voxivoid.recipelab.ScreenText.Face.BOLD;
import static com.voxivoid.recipelab.ScreenText.Face.REGULAR;

/**
 * How much room each part of the screen gives its text: the budget table ScreenFitTest checks every language against.
 * Every number is read off the code that draws the text (file and line of thought in the comment); change the layout,
 * change it here. Sizes are in pixels at the camera's density, 1 (dp = sp = px on the A6000's 640 × 480 UI buffer):
 * every view multiplies by {@code d = getDisplayMetrics().density}, and res/layout/main.xml's dp and sp scale alike.
 *
 * Text measured as {@link ScreenText.Face#BOLD} is a TextView with textStyle bold (or Typeface.DEFAULT_BOLD); Canvas
 * paints that {@code setFakeBoldText} keep the regular advances, so they measure REGULAR.
 *
 * A few limits are a choice, not a cut: a toast that grows, a list row that pushes a
 * name. Those are marked POLICY with the reason; everything else is the point where text would leave the screen, run
 * under something else, or be cut.
 */
final class ScreenBudget {
    private ScreenBudget() {}

    // ------------------------------------------------------------ the screen
    /** the A6000's UI buffer (stretched to its 16:9 panel); the app assumes density 1 */
    static final float W = 640, H = 480;

    // ------------------------------------------------------------ the key legend (Legend.java, Keys.lineCounts)
    /** Legend.setScale(1): labels at 10 px; Legend.WRAP_GAP between items when it wraps; LINE_STEP per extra line */
    static final float LEGEND_TEXT = 10, LEGEND_WRAP_GAP = 8, LEGEND_HEIGHT = 16, LEGEND_STEP = 18;
    /** POLICY: a legend may wrap (Legend.drawWrapped), but each line takes room from the screen above it: at most two */
    static final int LEGEND_MAX_LINES = 2;

    /** Legend.icon's width of a key cap at scale 1 (s = 6, a = 0.55 s, k = 1) */
    static float legendIcon(int icon) {
        float s = 6, a = s * 0.55f;
        switch (icon) {
            case Keys.I_WHEEL: case Keys.I_DIAL: return 2 * a + 2 * s + 3;
            case Keys.I_UPDOWN: return 2 * a;
            case Keys.I_LEFTRIGHT: return 2 * a + 3;
            case Keys.I_ENTER: case Keys.I_FN: case Keys.I_MENU: return 2 * s;
            case Keys.I_TRASH: return 1.6f * s;
            default: return 0;
        }
    }

    /** Legend.lineCounts: each item is its key cap(s) (Legend.keys), 4 px, its label */
    static float[] legendItems(int lang, Keys.Hints h) {
        float[] w = new float[h.icons.length];
        for (int i = 0; i < w.length; i++) {
            float keys = legendIcon(h.icons[i]);
            if (h.alts[i] != Keys.I_NONE) keys += legendIcon(h.alts[i]) + 2 + ScreenText.width(lang, REGULAR, LEGEND_TEXT, "/") + 2;
            w[i] = keys + 4 + ScreenText.width(lang, REGULAR, LEGEND_TEXT, h.labels[i]);
        }
        return w;
    }

    static int legendLines(int lang, Keys.Hints h, float width) { return Keys.lineCounts(legendItems(lang, h), width, LEGEND_WRAP_GAP).length; }

    /** Legend.height(lines) */
    static float legendHeight(int lines) { return LEGEND_HEIGHT + Math.max(0, lines - 1) * LEGEND_STEP; }

    // ------------------------------------------------------------ toasts (main.xml @id/toast)
    /** wrap_content in the 640 px FrameLayout, paddingLeft/Right 12dp, 12sp, no line limit */
    static final float TOAST_TEXT = 12, TOAST_WIDTH = W - 2 * 12;
    /** POLICY: a toast covers the live view from the top; a translation may take one line more than English, never more than 6 */
    static final int TOAST_EXTRA_LINES = 1, TOAST_MAX_LINES = 6;

    // ------------------------------------------------------------ the main panel (main.xml @id/panel, MainActivity.render)
    /** @id/panel: fill_parent, paddingLeft/Right 12dp */
    static final float PANEL_WIDTH = W - 2 * 12;
    /** @id/count 11sp singleLine (cut, not wrapped) */
    static final float COUNT_TEXT = 11;
    /** @id/name 21sp bold, ellipsized; then @id/badge (10sp bold, padding 7+7, marginLeft 10), @id/edited (10sp bold,
     *  padding 7+7, marginLeft 4), @id/tag (9sp bold, padding 5+5, marginLeft 6), @id/fav (StarView 16dp, marginLeft 6) */
    static final float BADGE_TEXT = 10, TAG_TEXT = 9, STAR = 16;
    static float badgeCluster(int lang) {
        float badge = Math.max(ScreenText.width(lang, BOLD, BADGE_TEXT, Lang.t("state_preview")), ScreenText.width(lang, BOLD, BADGE_TEXT, Lang.t("state_active")));
        return badge + 14 + 10
             + ScreenText.width(lang, BOLD, BADGE_TEXT, Lang.t("state_edited")) + 14 + 4
             + ScreenText.width(lang, BOLD, TAG_TEXT, Lang.t("tag_jpeg_only")) + 10 + 6
             + STAR + 6;
    }
    /** POLICY: the recipe name gives way (ellipsis) to the badges; it keeps at least half the row */
    static final float NAME_MIN = PANEL_WIDTH / 2;
    /** @id/meta 11sp, maxLines 3: a fourth line is cut */
    static final float META_TEXT = 11;
    static final int META_LINES = 3;
    /** the edit buttons (MainActivity.buildActions): 12sp bold, padding 12+12, marginRight 6; the row (wrap_content) is cut at the panel's edge */
    static final float ACTION_TEXT = 12, ACTION_PAD = 24, ACTION_GAP = 6;
    /** @id/mini (the pill): 13sp bold, layout_margin 10, padding 10+10; it wraps when wider */
    static final float PILL_TEXT = 13, PILL_WIDTH = W - 2 * 10 - 2 * 10;
    /** POLICY: the pill is one line over the live view */
    static final int PILL_LINES = 1;

    // ------------------------------------------------------------ the tabs of a recipe's settings (EditPageView)
    /** its constants of the same names; badges and group names 9 px, tabs and the recipe's name 10, a value's name and number 11 */
    static final float PAGE_PAD = 12, PAGE_TOP = 6, PAGE_HEAD = 14, PAGE_ROW = 16, PAGE_GROUPS = 27, PAGE_TABS = 18, PAGE_BUTTONS = 18, PAGE_GAP = 5, PAGE_BOTTOM = 6, PAGE_NAME = 150, PAGE_VALUE = 52;
    static final float PAGE_SMALL = 9, PAGE_TAB = 10, PAGE_LABEL = 11;
    /** the track starts at PAGE_NAME, its mark 3 px before it; the number ends at the right edge, the mark 3 px into its room */
    static final float PAGE_NAME_ROOM = PAGE_NAME - 6, PAGE_VALUE_ROOM = PAGE_VALUE - 6;
    /** a choice is centred where the tracks are, less its arrows: 10 px from the text, 4 wide */
    static final float PAGE_CHOICE_ROOM = PANEL_WIDTH - PAGE_NAME - PAGE_VALUE - 2 * 14;
    /** a tab, less the gap between two boxes; the name is centred, and its mark is 5 px after it, 2 in radius */
    static float pageTabRoom(int tabs) { return PANEL_WIDTH / tabs - 2 - 2 * 7; }
    /** a colour or range, less the gap and 1 px of air on each side; its mark is by the swatch */
    static float pageGroupRoom(int groups) { return PANEL_WIDTH / groups - 4; }
    static float pageHeight(boolean edited, int legendLines) {                  // under the tabs, the same room whatever the tab holds
        return PAGE_TOP + PAGE_HEAD + 2 + (edited ? PAGE_BUTTONS + PAGE_GAP : 0) + PAGE_TABS + PAGE_GAP + EditPage.SHOWN * PAGE_ROW + PAGE_GAP + legendHeight(legendLines) + PAGE_BOTTOM;
    }
    /** POLICY: the picture is what the page is about, so it takes at most a third of the screen, legend included */
    static final float PAGE_MAX = H / 3;
    /** POLICY: with the edit buttons on it, one row more */
    static final float PAGE_MAX_EDITED = PAGE_MAX + PAGE_BUTTONS;

    // ------------------------------------------------------------ the app and developer menus, the About page (MenuView)
    static final float MENU_PAD = 16, MENU_ROW = 38, MENU_TOP = MENU_PAD + 14 + 8, MENU_HEAD = 9, MENU_TITLE = 13, MENU_DETAIL = 10, MENU_VALUE = 13;
    /** rows with an icon start their text at pad + 26 */
    static final float MENU_TEXT_X = MENU_PAD + 26;
    /** POLICY: the least space between a row's title / detail and its value's left arrow */
    static final float MENU_VALUE_GAP = 8;

    /** MenuView.onDraw: the right edge of the rows, less the scrollbar when there are more rows than fit */
    static float menuRight(int rows, int legendLines) {
        float legTop = H - MENU_PAD - legendHeight(legendLines) + 2, bottom = legTop - 6;
        int visible = Math.max(1, (int) ((bottom - MENU_TOP) / MENU_ROW));
        return W - MENU_PAD - (rows > visible ? 4 + 8 : 0);
    }

    /** MenuView.drawValue: the value box's left edge (its left arrow); the box is at least as wide as "English" */
    static float menuValueLeft(float right, float widestValue, float english) {
        float a = 4.5f, gap = 7, tw = Math.max(widestValue, english);
        return right - 4 - a - gap - tw - gap - a;
    }

    /** About: the name column (10 bold, MenuView.keyColumn = widest + 12), the values after it at 10 */
    static final float PAGE_TEXT = 10;
    /** SponsorLine: 9 px, a pill of 2 × 6 padding and 14 for the heart, at marginLeft 8 */
    static final float SPONSOR_TEXT = 9, SPONSOR_EXTRA = 2 * 6 + 14 + 1, SPONSOR_LEFT = 8;

    /** Transfer page (MenuView.drawTransfer): header 9, chip 9.5 bold (+22), body 11, footer 9.5, labels 9 */
    static final float TRANSFER_HEAD = 9, TRANSFER_CHIP = 9.5f, TRANSFER_BODY = 11, TRANSFER_FOOT = 9.5f, TRANSFER_LABEL = 9;
    static final float TRANSFER_INNER = W - 2 * MENU_PAD, TRANSFER_TITLE_X = MENU_PAD + 16;
    /** the instruction wraps onto at most three lines (MenuView.wrapped), the last cut with … */
    static final int TRANSFER_LINES = 3;

    // ------------------------------------------------------------ the brand list (PickerView)
    static final float PICK_PAD = 12, PICK_COL = W * 0.30f, PICK_HEAD = 9, PICK_ITEM = 13, PICK_SMALL = 10, PICK_ROW_G = 24, PICK_ROW_R = 26;
    static float pickListHeight(int legendLines) {
        float legTop = H - PICK_PAD - legendHeight(legendLines) + 2, bottom = legTop - 6, listTop = PICK_PAD + 12 + 6;
        return bottom - listTop;
    }
    /** the brand column's right edge (gRight), less its scrollbar */
    static float pickGroupRight(int legendLines) {
        boolean scroll = Favorites.groupRows() > Math.max(1, (int) (pickListHeight(legendLines) / PICK_ROW_G));
        return PICK_COL - 8 - (scroll ? 4 + 4 : 0);
    }
    /** the recipe column: x and its right edge (xr), less its scrollbar (All always scrolls) */
    static final float PICK_X = PICK_COL + PICK_PAD, PICK_RIGHT = W - PICK_PAD - (4 + 6);
    /** the tag (head 9 + 8) ends 4 before xr; the star (radius 6) sits 4 left of what is left: 16 wide */
    static final float PICK_STAR = 4 + 6 + 6;
    /** POLICY: a recipe's name keeps 6 px from the tag or star after it */
    static final float PICK_GAP = 6;

    // ------------------------------------------------------------ prompts (PromptView)
    static final float PROMPT_TITLE = 15, PROMPT_BODY = 12, PROMPT_OPT = 13, PROMPT_NOTE = 10, PROMPT_PAD = 16;
    /** onMeasure: at most min(screen − 32, 360) wide */
    static final float PROMPT_MAX = Math.min(W - 32, 360);
    /** POLICY: titles ≤ 2 lines, bodies ≤ 6, so the question stays a glance; the box must fit the screen regardless */
    static final int PROMPT_TITLE_LINES = 2, PROMPT_BODY_LINES = 6;
    /** POLICY: onDraw shrinks the pills to fit, down to 60 %; below 75 % (10 px) they are harder to read than the legend */
    static final float PROMPT_MIN_SCALE = 0.75f;
    /** PromptView.setCompact (the colour mixer test): everything at COMPACT scale, min(screen − 16, 560) wide */
    static final float PROMPT_COMPACT = 0.8f, PROMPT_COMPACT_WIDTH = Math.min(W - 16, 560);
    /** POLICY: the strip sits over the live view the question is about, so it takes at most a third of the screen */
    static final float PROMPT_COMPACT_HEIGHT = H / 3;

    // ------------------------------------------------------------ QR, Share and the scanner (QrView), the name editor (KeyboardView)
    static final float QR_PAD = 12, QR_TITLE = 16, QR_BODY = 12, QR_OPTION = 14;
    /** QrView.drawCard: the rows beside the card are as wide as what the card (its widest shape) leaves */
    static float shareRowWidth(int legendLines) {
        float legTop = H - QR_PAD - legendHeight(legendLines), avail = legTop - 2 * QR_PAD, rw = Float.MAX_VALUE;
        for (int s = 0; s < RecipeCardLayout.WIDTH.length; s++) {
            float scale = Math.min(avail / RecipeCardLayout.HEIGHT[s], (W * 0.5f) / RecipeCardLayout.WIDTH[s]);
            rw = Math.min(rw, W - (QR_PAD * 2 + RecipeCardLayout.WIDTH[s] * scale) - QR_PAD);
        }
        return rw;
    }
    static final float KEY_TEXT = 13, KEY_PAD = 4, NAME_HEAD = 9, NAME_ERR = 10;
}
