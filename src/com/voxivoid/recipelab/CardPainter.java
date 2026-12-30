package com.voxivoid.recipelab;

import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;

/**
 * Draws a recipe card ({@link RecipeCardLayout}) on a canvas: on screen scaled down for Share's preview, and full size
 * into a bitmap for {@link Playback}. Recipe Lab Studio's card: its colours, its logo drawn the same way, its sizes, and
 * its fonts (static cuts of them, tools/card-fonts.py) with its letter spacing and line heights. A line one of those
 * cannot draw (Chinese, Japanese, Korean) is drawn in the language's own font.
 */
final class CardPainter {
    private static final int BG = 0xFF10161F, INK = 0xFFE7E4DD, MUTED = 0xFFA7B0BA;
    private static final int[] DUSK = { 0xFFE6D49A, 0xFFD9A178, 0xFFC98B86, 0xFFA8433E };

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private Typeface face = Typeface.DEFAULT, bold = Typeface.DEFAULT_BOLD;

    /** Studio's styles on the card (Lab.* in its app_theme.dart): the font, the letter spacing in ems, the line height */
    static final int TITLE = 0, VALUE = 1, LABEL = 2, WORDMARK = 3, PLATE = 4;
    private static final String[] FONT = { "fonts/CardInter-SemiBold650.ttf", "fonts/CardInter-SemiBold.ttf",
            "fonts/CardInter-Medium.ttf", "fonts/CardArchivo-Wordmark.ttf", "fonts/CardSpaceMono-Bold.ttf" };
    private static final float[] SPACING = { -0.02f, 0, 0, -0.005f, 0.04f }, HEIGHT = { 1.2f, 1.3f, 1.3f, 1.08f, 1.3f };
    private static Typeface[] studio;
    private Typeface[] fonts = new Typeface[FONT.length];

    /** Studio's fonts, from the APK's assets, loaded once; one that will not load leaves its lines in the camera's */
    void useStudioFonts(AssetManager assets) {
        synchronized (CardPainter.class) {
            if (studio == null) {
                studio = new Typeface[FONT.length];
                for (int i = 0; i < FONT.length; i++)
                    try { studio[i] = Typeface.createFromAsset(assets, FONT[i]); } catch (Throwable t) { studio[i] = null; }
            }
            fonts = studio;
        }
    }

    /** the display language's typeface (a CJK one draws its own bold); null for the default */
    void setTypeface(Typeface tf) {
        face = tf == null ? Typeface.DEFAULT : tf;
        bold = tf == null || tf == Typeface.DEFAULT ? Typeface.DEFAULT_BOLD : tf;
    }

    /** the card at its own size, from (0, 0); scale the canvas for anything else */
    void draw(Canvas c, RecipeCardLayout l, Recipes.Recipe recipe, boolean[] modules, int size) {
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(BG);
        c.drawRect(0, 0, l.width, l.height, fill);
        logo(c, RecipeCardLayout.MARGIN, l.headerTop, 80);
        line(c, "RECIPE LAB", header(l, 4, 40, WORDMARK), 40, INK, WORDMARK, false);
        line(c, Lang.upper(Lang.t("card_heading")), header(l, 52, 22, PLATE), 22, MUTED, PLATE, false);

        line(c, recipe.name, l.name, l.nameSize, INK, TITLE, false);
        line(c, RecipeCardLayout.pitchLine(), l.pitch, l.pitchSize, MUTED, LABEL, false);

        float stripe = (l.band[3] - l.band[1]) / DUSK.length;
        for (int i = 0; i < DUSK.length; i++) { fill.setColor(DUSK[i]); c.drawRect(0, l.band[1] + i * stripe, l.width, l.band[1] + (i + 1) * stripe, fill); }
        float[] t = l.tile();
        fill.setColor(0xFFFFFFFF);
        r.set(t[0], t[1], t[2], t[3]);
        c.drawRoundRect(r, 28, 28, fill);
        qr(c, l.qr, modules, size);

        line(c, RecipeCardLayout.scanLine(), l.scan, l.scanSize, INK, VALUE, true);
    }

    /** the code, black on the white the tile already is, four modules of quiet zone around it */
    private void qr(Canvas c, float[] at, boolean[] modules, int size) {
        if (modules == null || size <= 0) return;
        float side = at[2] - at[0], mod = side / (size + 8);
        fill.setColor(0xFF000000);
        for (int y = 0; y < size; y++)
            for (int x = 0; x < size; x++)
                if (modules[y * size + x]) {
                    float left = at[0] + (x + 4) * mod, top = at[1] + (y + 4) * mod;
                    c.drawRect(left, top, left + mod + 0.5f, top + mod + 0.5f, fill);
                }
    }

    /** a line beside the logo, {@code down} the header, as tall as its line box, so its text starts at the top of it */
    private static float[] header(RecipeCardLayout l, float down, float size, int style) {
        float left = RecipeCardLayout.MARGIN + 104;
        return RecipeCardLayout.rect(left, l.headerTop + down, l.width - RecipeCardLayout.MARGIN - left, HEIGHT[style] * size);
    }

    /**
     * One line of text in {@code style}, laid out as Flutter lays out Studio's: its line box ({@link #HEIGHT} × size)
     * centred down {@code at}, the leading split in proportion to the font's ascent and descent, {@link #SPACING} after
     * every character. Drawn smaller when it is wider than {@code at}; centred across it when {@code centre}.
     */
    private void line(Canvas c, String s, float[] at, float size, int colour, int style, boolean centre) {
        Typeface studioFace = fonts[style];
        boolean own = studioFace != null && RecipeCardLayout.latin(s);
        boolean strong = style != LABEL;
        text.setTypeface(own ? studioFace : strong ? bold : face);
        text.setFakeBoldText(!own && strong && bold == face);  // a CJK face has no bold of its own
        text.setColor(colour);
        text.setTextSize(size);
        float room = at[2] - at[0], em = own ? SPACING[style] : 0;
        float fit = RecipeCardLayout.fitted(size, width(s, em * size), room);
        text.setTextSize(fit);
        float spacing = em * fit, box = HEIGHT[style] * fit;
        float x = centre ? at[0] + (room - width(s, spacing)) / 2 : at[0];
        float baseline = RecipeCardLayout.baseline((at[1] + at[3] - box) / 2, box, -text.ascent(), text.descent());
        if (spacing == 0) { c.drawText(s, x, baseline, text); return; }
        for (int i = 0; i < s.length(); i++) {
            String ch = s.substring(i, i + 1);
            c.drawText(ch, x, baseline, text);
            x += text.measureText(ch) + spacing;
        }
    }

    /** a line's width with {@code spacing} after each character, as Flutter measures letter spacing */
    private float width(String s, float spacing) {
        if (spacing == 0) return text.measureText(s);
        float w = 0;
        for (int i = 0; i < s.length(); i++) w += text.measureText(s, i, i + 1) + spacing;
        return w;
    }

    /** Recipe Lab's icon, as Studio draws it: a film strip with three sky-over-clay frames, {@code side} across */
    private void logo(Canvas c, float left, float top, float side) {
        c.save();
        c.translate(left, top);
        c.scale(side / 512f, side / 512f);
        fill.setColor(0xFF1A1208);
        r.set(0, 0, 512, 512); c.drawRoundRect(r, 104, 104, fill);
        fill.setColor(0xFFF2B85C);
        c.drawRect(52, 133, 460, 379, fill);
        fill.setColor(0xFF1A1208);
        for (float x : new float[] { 73, 155, 237, 319, 401 })
            for (float y : new float[] { 152, 333 }) { r.set(x, y, x + 38, y + 27); c.drawRoundRect(r, 6, 6, fill); }
        for (float x : new float[] { 73, 199, 325 }) {
            fill.setColor(0xFF1A1208); c.drawRect(x, 194, x + 114, 316, fill);
            fill.setColor(0xFF5C8AAA); c.drawRect(x + 9, 203, x + 105, 263, fill);
            fill.setColor(0xFFBE7846); c.drawRect(x + 9, 263, x + 105, 307, fill);
        }
        c.restore();
    }

    /** the card as a bitmap of its own size, for Playback; RGB_565 halves the memory and the card has no gradients */
    Bitmap bitmap(RecipeCardLayout l, Recipes.Recipe recipe, boolean[] modules, int size) {
        Bitmap b = Bitmap.createBitmap(l.width, l.height, Bitmap.Config.RGB_565);
        draw(new Canvas(b), l, recipe, modules, size);
        return b;
    }
}
