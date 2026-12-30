package com.voxivoid.recipelab;

/**
 * A recipe card: the picture Share saves to playback, with the recipe's name, a line that invites and the QR code that
 * adds it. No settings: a recipe has too many to print, and whoever scans the code sees them all (the app it opens, or
 * recipelab.io). Recipe Lab Studio draws the same card (its RecipeCardLayout, same shapes, same numbers). This holds
 * where everything goes and what it says, so CardPainter only draws. No Android here (tools/test.sh).
 *
 * Rectangles are {left, top, right, bottom} in the card's pixels. A line of text is centred down its rectangle, and
 * drawn smaller, never cut, when it is too long for it.
 */
final class RecipeCardLayout {
    /** the shapes, the common ones of feeds and chats: 4:5 a post, 1:1 a square, 9:16 a story. The first is the default */
    static final int PORTRAIT = 0, SQUARE = 1, STORY = 2, SHAPES = 3;
    static final String[] LABEL = { "4:5", "1:1", "9:16" };
    /**
     * Studio's sizes, but 4:5 two rows taller: the camera makes its images in heights of 8 rows, and refused 1350 (the
     * A6000, 2026-11-03), so the card fills 1352 — 0.15 % off 4:5, which no feed notices.
     */
    static final int[] WIDTH = { 1080, 1080, 1080 }, HEIGHT = { 1352, 1080, 1920 };

    static final float MARGIN = 72;
    /** what a story shows clear of the app's own bars, top and bottom */
    static final float STORY_SAFE_TOP = 250, STORY_SAFE_BOTTOM = 1920 - 250;

    final int shape, width, height;
    final float headerTop;
    /** the text sizes of the name, the pitch under it and the line under the code */
    final float nameSize, pitchSize, scanSize;
    /** the lines of text: the name, the pitch, and the line under the code (centred across) */
    final float[] name, pitch, scan;
    /** the dusk stripes across the card, behind the code: four, one under the other, of the same height */
    final float[] band;
    /** the QR code with its quiet zone */
    final float[] qr;

    private RecipeCardLayout(int shape, float headerTop, float nameTop, float nameSize, float pitchTop, float pitchSize,
                             float side, float qrTop, float scanTop, float scanSize) {
        this.shape = shape; width = WIDTH[shape]; height = HEIGHT[shape];
        this.headerTop = headerTop; this.nameSize = nameSize; this.pitchSize = pitchSize; this.scanSize = scanSize;
        float w = width - 2 * MARGIN;
        name = rect(MARGIN, nameTop, w, nameSize * 1.25f);
        pitch = rect(MARGIN, pitchTop, w, pitchSize * 1.5f);
        scan = rect(MARGIN, scanTop, w, scanSize * 1.5f);
        qr = rect((width - side) / 2, qrTop, side, side);
        band = rect(0, qrTop + BAND_INSET, width, side - 2 * BAND_INSET);
    }

    /** how far the code stands out of the stripes, above and below */
    static final float BAND_INSET = 40;

    /** the card in {@code shape}, the same for every recipe: the name and the pitch over the code, a line under it */
    static RecipeCardLayout of(int shape) {
        switch (shape) {
            case SQUARE: return new RecipeCardLayout(SQUARE, 60, 172, 80, 284, 36, 540, 380, 968, 36);
            case STORY: return new RecipeCardLayout(STORY, 270, 412, 104, 556, 44, 780, 684, 1520, 44);
            default: return new RecipeCardLayout(PORTRAIT, 80, 220, 104, 362, 40, 680, 482, 1216, 40);
        }
    }

    static float[] rect(float left, float top, float w, float h) { return new float[] { left, top, left + w, top + h }; }

    /** the white tile behind the code */
    float[] tile() { return new float[] { qr[0] - 12, qr[1] - 12, qr[2] + 12, qr[3] + 12 }; }

    /** the shape after / before {@code shape}, wrapping */
    static int next(int shape, int dir) { return ((shape + dir) % SHAPES + SHAPES) % SHAPES; }

    // ------------------------------------------------------------ what the card says
    /** under the name: "Love this look? Make it yours." */
    static String pitchLine() { return Lang.t("card_pitch"); }

    /** the size a line of {@code size}, {@code width} wide, is drawn at to fit in {@code room}: its own, or smaller */
    static float fitted(float size, float width, float room) { return width > room ? size * room / width : size; }

    /** the line under the code: "Scan to add · recipelab.io" */
    static String scanLine() { return Lang.t("card_scan") + " · recipelab.io"; }

    /**
     * Whether Studio's card fonts (tools/card-fonts.py: ASCII, Latin-1, Latin Extended-A, Vietnamese and a few
     * punctuation marks) hold every character of {@code s}; a line that is not is drawn in the language's own font.
     */
    static boolean latin(String s) {
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            boolean ok = (ch >= 0x20 && ch < 0x7F) || (ch >= 0xA0 && ch < 0x180) || ch == 0x1A0 || ch == 0x1A1 || ch == 0x1AF
                    || ch == 0x1B0 || (ch >= 0x300 && ch < 0x304) || ch == 0x309 || ch == 0x323 || (ch >= 0x1EA0 && ch < 0x1EFA)
                    || ch == 0x2013 || ch == 0x2014 || ch == 0x2018 || ch == 0x2019 || ch == 0x201C || ch == 0x201D
                    || ch == 0x2022 || ch == 0x2026 || ch == 0x2192 || ch == 0x2212;
            if (!ok) return false;
        }
        return true;
    }

    /**
     * Where a line's baseline goes, as Flutter places it: a line box {@code lineHeight} tall from {@code top}, its
     * leading split above and below in proportion to the font's {@code ascent} and {@code descent} (both positive).
     */
    static float baseline(float top, float lineHeight, float ascent, float descent) {
        return ascent + descent <= 0 ? top : top + ascent * lineHeight / (ascent + descent);
    }
}
