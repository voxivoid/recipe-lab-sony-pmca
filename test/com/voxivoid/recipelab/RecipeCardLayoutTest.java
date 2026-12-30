package com.voxivoid.recipelab;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

/** The recipe card Share saves: Recipe Lab Studio's shapes and layout, and what it says. */
class RecipeCardLayoutTest {
    @Test void theShapesAreStudiosFourFiveFirst() {
        assertEquals(Arrays.asList("4:5", "1:1", "9:16"), Arrays.asList(RecipeCardLayout.LABEL));
        assertEquals(RecipeCardLayout.SHAPES, RecipeCardLayout.LABEL.length);
        int[][] sizes = { { 1080, 1352 }, { 1080, 1080 }, { 1080, 1920 } };
        for (int s = 0; s < RecipeCardLayout.SHAPES; s++) {
            RecipeCardLayout l = RecipeCardLayout.of(s);
            assertEquals(s, l.shape);
            assertEquals(sizes[s][0], l.width);
            assertEquals(sizes[s][1], l.height);
            String[] wh = RecipeCardLayout.LABEL[s].split(":");
            float ratio = (float) l.width / l.height, want = Float.parseFloat(wh[0]) / Float.parseFloat(wh[1]);
            assertEquals(want, ratio, want * 0.002f, "its own ratio, within what the camera's sizes allow");
            assertEquals(0, l.width % 2, "UYVY: an even width");
            assertEquals(0, l.height % 8, "the camera makes images in heights of 8 rows: it refused 1350");
        }
        assertEquals(RecipeCardLayout.PORTRAIT, 0, "the default");
    }

    @Test void theShapeStepsRoundBothWays() {
        assertEquals(RecipeCardLayout.SQUARE, RecipeCardLayout.next(RecipeCardLayout.PORTRAIT, +1));
        assertEquals(RecipeCardLayout.STORY, RecipeCardLayout.next(RecipeCardLayout.SQUARE, +1));
        assertEquals(RecipeCardLayout.PORTRAIT, RecipeCardLayout.next(RecipeCardLayout.STORY, +1));
        assertEquals(RecipeCardLayout.STORY, RecipeCardLayout.next(RecipeCardLayout.PORTRAIT, -1));
        assertEquals(RecipeCardLayout.SQUARE, RecipeCardLayout.next(RecipeCardLayout.PORTRAIT, -5));
    }

    private static boolean overlap(float[] a, float[] b) {
        return Math.min(a[2], b[2]) - Math.max(a[0], b[0]) > 0.5f && Math.min(a[3], b[3]) - Math.max(a[1], b[1]) > 0.5f;
    }

    @Test void everythingIsInsideNothingOnAnythingElseAndTheCodeIsBig() {
        for (int s = 0; s < RecipeCardLayout.SHAPES; s++) {
            RecipeCardLayout l = RecipeCardLayout.of(s);
            String card = RecipeCardLayout.LABEL[s];
            float[] t = l.tile();
            float[][] blocks = { RecipeCardLayout.rect(RecipeCardLayout.MARGIN, l.headerTop, 400, 80), l.name, l.pitch, t, l.scan };
            String[] names = { "header", "name", "pitch", "code", "scan" };
            for (int i = 0; i < blocks.length; i++) {
                float[] b = blocks[i];
                String why = card + " " + names[i];
                assertTrue(b[0] >= RecipeCardLayout.MARGIN && b[2] <= l.width - RecipeCardLayout.MARGIN, why + " keeps the margin");
                assertTrue(b[1] >= 40 && b[3] <= l.height - 40, why + " inside");
                if (s == RecipeCardLayout.STORY)
                    assertTrue(b[1] >= RecipeCardLayout.STORY_SAFE_TOP && b[3] <= RecipeCardLayout.STORY_SAFE_BOTTOM, why + " clear of the story bars");
                if (i > 0) assertTrue(b[1] - blocks[i - 1][3] >= 8, why + " under the " + names[i - 1]);
            }
            assertTrue(t[1] - l.pitch[3] >= 24 && l.scan[1] - t[3] >= 24, card + ": the code stands clear of the words");
            assertEquals(l.qr[2] - l.qr[0], l.qr[3] - l.qr[1], 0.01, "square code");
            assertTrue((l.qr[2] - l.qr[0]) / (49 + 8) >= 9, card + ": 9 px a module for the longest link with a code");
            assertEquals(l.width / 2f, (l.qr[0] + l.qr[2]) / 2, 0.01, card + ": the code in the middle");
            assertArrayEquals(new float[] { 0, l.qr[1] + 40, l.width, l.qr[3] - 40 }, l.band, 0.01f, card + ": the stripes behind the code, edge to edge");
            assertTrue(l.nameSize * 1.2f <= l.name[3] - l.name[1] && l.pitchSize * 1.3f <= l.pitch[3] - l.pitch[1] && l.scanSize * 1.3f <= l.scan[3] - l.scan[1],
                    card + ": each line fits its box");
            assertTrue(l.nameSize >= 2 * l.pitchSize, card + ": the name leads");
        }
    }

    @Test void theSameNumbersAsStudio() {
        RecipeCardLayout p = RecipeCardLayout.of(RecipeCardLayout.PORTRAIT);
        assertArrayEquals(new float[] { 200, 482, 880, 1162 }, p.qr, 0.01f);
        assertArrayEquals(new float[] { 188, 470, 892, 1174 }, p.tile(), 0.01f);
        assertArrayEquals(new float[] { 80, 104, 40, 40 }, new float[] { p.headerTop, p.nameSize, p.pitchSize, p.scanSize }, 0.01f);
        RecipeCardLayout q = RecipeCardLayout.of(RecipeCardLayout.SQUARE);
        assertArrayEquals(new float[] { 270, 380, 810, 920 }, q.qr, 0.01f);
        assertArrayEquals(new float[] { 60, 80, 36, 36 }, new float[] { q.headerTop, q.nameSize, q.pitchSize, q.scanSize }, 0.01f);
        RecipeCardLayout s = RecipeCardLayout.of(RecipeCardLayout.STORY);
        assertArrayEquals(new float[] { 150, 684, 930, 1464 }, s.qr, 0.01f);
        assertArrayEquals(new float[] { 270, 104, 44, 44 }, new float[] { s.headerTop, s.nameSize, s.pitchSize, s.scanSize }, 0.01f);
    }

    @Test void theWords() {
        assertEquals("Love this look? Make it yours.", RecipeCardLayout.pitchLine());
        assertEquals("Scan to add · recipelab.io", RecipeCardLayout.scanLine());
    }

    @Test void aLineTooLongIsDrawnSmallerNeverBigger() {
        assertEquals(104, RecipeCardLayout.fitted(104, 900, 936), 1e-4f, "it fits: its own size");
        assertEquals(104, RecipeCardLayout.fitted(104, 936, 936), 1e-4f, "just");
        assertEquals(52, RecipeCardLayout.fitted(104, 1872, 936), 1e-4f, "twice as wide: half the size");
    }

    @Test void studiosFontsDrawLatinAndVietnameseLines() {
        assertTrue(RecipeCardLayout.latin("Sony PT (portrait) 2"));
        assertTrue(RecipeCardLayout.latin("Toy camera · Normal"), "the middle dot");
        assertTrue(RecipeCardLayout.latin("Auto A5 G−2"), "the minus sign");
        assertTrue(RecipeCardLayout.latin("Cân bằng trắng"), "Vietnamese");
        assertTrue(RecipeCardLayout.latin("ƠƯ ơư Ỹ"), "Vietnamese's own letters, both ends of its block");
        assertTrue(RecipeCardLayout.latin("Quét để thêm · recipelab.io"));
        assertTrue(RecipeCardLayout.latin(""));
        assertTrue(RecipeCardLayout.latin("Naïve – “x” … → •"));
        assertFalse(RecipeCardLayout.latin("クリエイティブスタイル"), "Japanese: its own font");
        assertFalse(RecipeCardLayout.latin("白平衡"));
        assertFalse(RecipeCardLayout.latin("화이트 밸런스"));
        assertFalse(RecipeCardLayout.latin("Auto\u00a0\u1EFA"), "past Vietnamese");
        assertFalse(RecipeCardLayout.latin("\u0180"), "past Latin Extended-A");
        assertFalse(RecipeCardLayout.latin("a\tb"), "a control character");
        assertFalse(RecipeCardLayout.latin("\u007f"));
        assertFalse(RecipeCardLayout.latin("x\u2190"), "an arrow the cut does not hold");
    }

    @Test void aLineSitsInItsBoxAsFlutterPutsIt() {
        // Inter at 64 px (ascent 1984, descent 494 per 2048) in Lab.title's 1.2 line: 76.8 px, split 62 : 15.44
        assertEquals(100 + 76.8f * 62f / 77.44f, RecipeCardLayout.baseline(100, 76.8f, 62f, 15.44f), 1e-3f);
        assertEquals(10 + 30f, RecipeCardLayout.baseline(10, 40, 30, 10), 1e-4f, "3 : 1 of a 40 px line");
        assertEquals(10 + 15f, RecipeCardLayout.baseline(10, 20, 30, 10), 1e-4f, "a line smaller than the font");
        assertEquals(5f, RecipeCardLayout.baseline(5, 20, 0, 0), "no metrics: the top");
    }
}
