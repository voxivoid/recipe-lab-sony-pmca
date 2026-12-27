package com.voxivoid.recipelab;

import java.util.ArrayList;
import java.util.List;

/**
 * Text fitted to a width: one line cut with an ellipsis, or a paragraph wrapped onto a few lines. How wide a run of
 * text is comes from the caller (a Paint on the camera), so none of this needs Android.
 */
final class TextFit {
    private TextFit() {}

    /** how wide {@code s} is from {@code start} to {@code end} */
    interface Width {
        float of(String s, int start, int end);
    }

    static final String ELLIPSIS = "…";

    /** {@code s} cut to {@code max} wide with an ellipsis, or as it is when it fits; "" for null */
    static String ellipsize(String s, Width w, float max) {
        if (s == null) return "";
        if (w.of(s, 0, s.length()) <= max) return s;
        int n = s.length();
        float ew = w.of(ELLIPSIS, 0, ELLIPSIS.length());
        while (n > 0 && w.of(s, 0, n) + ew > max) n--;
        return s.substring(0, n).trim() + ELLIPSIS;
    }

    /** never at the start of a line: closing punctuation, small kana and the long-vowel mark */
    private static final String NOT_FIRST = ")]}!?,.:;%、。，．：；？！）］｝」』】〉》”’…‥・ー々ぁぃぅぇぉっゃゅょゎァィゥェォッャュョヮヵヶ";
    /** never at the end of a line: opening punctuation */
    private static final String NOT_LAST = "([{（［｛「『【〈《“‘";

    /** Chinese and Japanese, which break between characters. Korean is written with spaces and breaks only there. */
    private static boolean cjk(char c) { return (c >= 0x2E80 && c <= 0x9FFF) || (c >= 0xF900 && c <= 0xFAFF) || (c >= 0xFF00 && c <= 0xFF60); }

    /** a Thai vowel or tone mark that belongs to the consonant before it, or the consonant after a leading vowel */
    private static boolean glued(char before, char c) {
        return c == '\u0E30' || c == '\u0E31' || (c >= '\u0E32' && c <= '\u0E3A') || (c >= '\u0E45' && c <= '\u0E4E')
                || (before >= '\u0E40' && before <= '\u0E44') || Character.isLowSurrogate(c);
    }

    /** whether a line may end before {@code s.charAt(i)}: at a space, after a path's "/", or beside a CJK character */
    private static boolean breakable(String s, int i) {
        char a = s.charAt(i - 1), b = s.charAt(i);
        if (b == ' ') {                                          // "0 / 0 / 0" stays together
            int n = i;
            while (n < s.length() && s.charAt(n) == ' ') n++;
            return a != '/' && (n >= s.length() || s.charAt(n) != '/');
        }
        if (a == ' ') return i >= 2 && breakable(s, i - 1);
        if (NOT_FIRST.indexOf(b) >= 0 || NOT_LAST.indexOf(a) >= 0) return false;
        return cjk(a) || cjk(b) || (a == '/' && i >= 2 && s.charAt(i - 2) != ' ');
    }

    /** where the line that starts at {@code start} ends: the last break that fits, else as much as fits */
    private static int lineEnd(String s, int start, Width w, float max) {
        int len = s.length(), fit = start + 1;
        while (fit < len && w.of(s, start, fit + 1) <= max) fit++;
        if (fit >= len) return len;
        for (int i = fit; i > start; i--) if (breakable(s, i)) return i;
        for (int i = fit; i > start; i--) if (!glued(s.charAt(i - 1), s.charAt(i))) return i;
        return fit;                                              // not even one whole letter fits
    }

    private static int skipSpaces(String s, int i) {
        while (i < s.length() && s.charAt(i) == ' ') i++;
        return i;
    }

    private static String trimEnd(String s) {
        int n = s.length();
        while (n > 0 && s.charAt(n - 1) == ' ') n--;
        return s.substring(0, n);
    }

    /** {@code s} broken into as many lines of {@code max} wide as it takes; a newline in it starts a new one */
    static List<String> lines(String s, Width w, float max) {
        List<String> out = new ArrayList<String>();
        if (s == null) return out;
        for (String para : s.split("\n")) {
            for (int start = skipSpaces(para, 0); start < para.length(); ) {
                int end = lineEnd(para, start, w, max);
                out.add(trimEnd(para.substring(start, end)));
                start = skipSpaces(para, end);
            }
        }
        return out;
    }

    /**
     * {@code s} broken as by {@link #lines} into at most {@code maxLines} lines in {@code lines}, the last one
     * ellipsized if text is left. Returns the count.
     */
    static int wrap(String s, Width w, float max, String[] lines, int maxLines) {
        int count = 0, len = s.length(), start = skipSpaces(s, 0);
        while (start < len && count < maxLines) {
            if (count == maxLines - 1) { lines[count++] = ellipsize(s.substring(start), w, max); break; }
            int end = lineEnd(s, start, w, max);
            lines[count++] = trimEnd(s.substring(start, end));
            start = skipSpaces(s, end);
        }
        return count;
    }
}
