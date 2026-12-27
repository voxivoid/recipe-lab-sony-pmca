package com.voxivoid.recipelab;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;

/**
 * The advance widths of a TrueType font, read straight from its tables (head, hhea, hmtx, cmap), so a test can measure
 * text the way the camera's Canvas does without Android. Android 2.3 lays text out one glyph after another: no kerning,
 * no ligatures, no shaping, so a run is as wide as the sum of its glyphs' advances. Thai vowel and tone marks carry no
 * advance in the bundled font (tools/subset-font.py), so they add nothing, as on the camera.
 */
final class TtfMetrics {
    final int unitsPerEm;
    private final int[] advances;                       // per glyph, in font units
    private final Map<Integer, Integer> glyphs;         // code point -> glyph

    private TtfMetrics(int unitsPerEm, int[] advances, Map<Integer, Integer> glyphs) {
        this.unitsPerEm = unitsPerEm; this.advances = advances; this.glyphs = glyphs;
    }

    static TtfMetrics load(File f) throws IOException { return parse(Files.readAllBytes(f.toPath())); }

    static TtfMetrics parse(byte[] ttf) {
        ByteBuffer b = ByteBuffer.wrap(ttf);
        int head = table(ttf, "head"), hhea = table(ttf, "hhea"), hmtx = table(ttf, "hmtx"), maxp = table(ttf, "maxp");
        int upm = b.getShort(head + 18) & 0xffff;
        int metrics = b.getShort(hhea + 34) & 0xffff, count = b.getShort(maxp + 4) & 0xffff;
        int[] adv = new int[Math.max(count, metrics)];
        for (int g = 0; g < adv.length; g++) adv[g] = b.getShort(hmtx + 4 * Math.min(g, metrics - 1)) & 0xffff;   // the last advance repeats
        return new TtfMetrics(upm, adv, cmap(ttf));
    }

    /** whether the font has a glyph for {@code cp} */
    boolean has(int cp) { return glyphs.containsKey(cp); }

    /** the advance of {@code cp} in font units; the missing glyph's (glyph 0) when the font has none */
    int advance(int cp) {
        Integer g = glyphs.get(cp);
        return advances[g == null ? 0 : g];
    }

    /** where a TrueType table starts */
    static int table(byte[] ttf, String tag) {
        ByteBuffer b = ByteBuffer.wrap(ttf);
        for (int i = 0; i < (b.getShort(4) & 0xffff); i++)
            if (new String(ttf, 12 + 16 * i, 4, StandardCharsets.US_ASCII).equals(tag)) return b.getInt(12 + 16 * i + 8);
        throw new IllegalArgumentException("no " + tag + " table");
    }

    /** code point -> glyph, from the font's Unicode cmap subtables (formats 4 and 12) */
    static Map<Integer, Integer> cmap(byte[] ttf) {
        ByteBuffer b = ByteBuffer.wrap(ttf);
        int cmap = table(ttf, "cmap");
        Map<Integer, Integer> out = new HashMap<Integer, Integer>();
        int subtables = b.getShort(cmap + 2) & 0xffff;
        for (int i = 0; i < subtables; i++) {
            int platform = b.getShort(cmap + 4 + 8 * i) & 0xffff, encoding = b.getShort(cmap + 6 + 8 * i) & 0xffff;
            int st = cmap + b.getInt(cmap + 8 + 8 * i), format = b.getShort(st) & 0xffff;
            boolean unicode = platform == 0 || (platform == 3 && (encoding == 1 || encoding == 10));
            if (!unicode) continue;
            if (format == 4) {
                int segs = (b.getShort(st + 6) & 0xffff) / 2, ends = st + 14, starts = ends + 2 * segs + 2, deltas = starts + 2 * segs, ranges = deltas + 2 * segs;
                for (int s = 0; s < segs; s++) {
                    int end = b.getShort(ends + 2 * s) & 0xffff, start = b.getShort(starts + 2 * s) & 0xffff;
                    int delta = b.getShort(deltas + 2 * s), range = b.getShort(ranges + 2 * s) & 0xffff;
                    for (int c = start; c <= end && c != 0xffff; c++) {
                        int g = range == 0 ? c + delta : b.getShort(ranges + 2 * s + range + 2 * (c - start)) & 0xffff;
                        if (range != 0 && g != 0) g += delta;
                        g &= 0xffff;
                        if (g != 0 && !out.containsKey(c)) out.put(c, g);
                    }
                }
            } else if (format == 12) {
                int groups = b.getInt(st + 12);
                for (int g = 0; g < groups; g++) {
                    int start = b.getInt(st + 16 + 12 * g), end = b.getInt(st + 20 + 12 * g), glyph = b.getInt(st + 24 + 12 * g);
                    for (int c = start; c <= end; c++) if (glyph + (c - start) != 0 && !out.containsKey(c)) out.put(c, glyph + (c - start));
                }
            }
        }
        return out;
    }
}
