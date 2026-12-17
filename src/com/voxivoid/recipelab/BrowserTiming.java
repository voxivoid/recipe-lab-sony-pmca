package com.voxivoid.recipelab;

import java.util.Arrays;
import java.util.Locale;

/** One browser burst, in memory. All times are caller-supplied uptime milliseconds.
 * Only frames requested by a step count; Android may also redraw the view on its own. */
final class BrowserTiming {
    static final boolean ENABLED = true;   // disable the camera hooks without changing navigation
    private final long[] gaps = new long[256];
    private int n;
    private long first, last, minGap, maxGap, stepMax = -1;
    private boolean awaitingSet;
    private long start = -1, latest, pre = -1, frame = -1;
    private final Stats total = new Stats(), wait = new Stats(), body = new Stats();
    private final Stats merged = new Stats(), traversal = new Stats(), dispatch = new Stats();
    private final Stats fill = new Stats(), chrome = new Stats(), right = new Stats(), other = new Stats();
    private int clipped, clips;
    private long clipPercent;

    private static final class Stats {
        int count;
        long min, max, sum;

        void add(long ms) {
            if (count++ == 0) min = max = ms;
            min = Math.min(min, ms);
            max = Math.max(max, ms);
            sum += ms;
        }

        void clear() { count = 0; sum = 0; }

        void append(StringBuilder s, String label) {
            if (count > 0) s.append(label).append(min).append('-').append(max)
                    .append(" ms (avg ").append(decimal((double) sum / count)).append(')');
        }
    }

    void opened() {
        n = 0;
        awaitingSet = false;
        stepMax = start = pre = frame = -1;
        total.clear(); wait.clear(); body.clear();
        merged.clear(); traversal.clear(); dispatch.clear();
        fill.clear(); chrome.clear(); right.clear(); other.clear();
        clipped = clips = 0;
        clipPercent = 0;
    }

    void step(long now) {
        if (n == 0) first = now;
        else {
            long gap = now - last;
            if (n <= gaps.length) gaps[n - 1] = gap;
            minGap = n == 1 ? gap : Math.min(minGap, gap);
            maxGap = n == 1 ? gap : Math.max(maxGap, gap);
        }
        last = now;
        n++;
        awaitingSet = true;
    }

    void drawStart(long now) {
        if (!awaitingSet) return;
        awaitingSet = false;
        stepMax = Math.max(stepMax, now - last);
        if (start < 0) start = now;
        latest = now;
        pre = frame = -1;
    }

    void preDraw(long now) { if (start >= 0) pre = now; }
    void drawFrame(long now) { if (start >= 0) frame = now; }

    /** Actual canvas clip bounds, not the area requested from invalidate. */
    void clip(int pixels, int full) {
        if (frame < 0 || full <= 0) return;
        clips++;
        if (pixels < full) clipped++;
        clipPercent += 100L * pixels / full;
    }

    void drawEnd(long now) { drawEnd(now, -1, -1, -1); }

    /** Setup, opaque fill, chrome and recipe rows partition the measured onDraw body. */
    void drawEnd(long now, long fillAt, long chromeAt, long rightAt) {
        if (start < 0) return;
        // Keep the last step's invalidate as the round-3 reference. Report earlier waiting separately.
        total.add(now - latest);
        if (frame >= 0) {
            wait.add(frame - latest);
            body.add(now - frame);
            merged.add(latest - start);
            if (pre >= latest && pre <= frame) {
                traversal.add(pre - latest);
                dispatch.add(frame - pre);
            }
            if (fillAt >= frame && chromeAt >= fillAt && rightAt >= chromeAt && rightAt <= now) {
                other.add(fillAt - frame);
                fill.add(chromeAt - fillAt);
                chrome.add(rightAt - chromeAt);
                right.add(now - rightAt);
            }
        }
        start = pre = frame = -1;
    }

    int steps() { return n; }
    int draws() { return total.count; }

    String report() {
        if (n == 0) return "";
        StringBuilder s = new StringBuilder();
        s.append(n).append(n == 1 ? " step" : " steps").append(" in ").append(decimal((last - first) / 1000.0)).append(" s");
        int m = Math.min(n - 1, gaps.length);
        if (m > 0) {
            long[] sorted = Arrays.copyOf(gaps, m);
            Arrays.sort(sorted);
            double median = (sorted[(m - 1) / 2] + sorted[m / 2]) / 2.0;
            s.append(" · gaps min ").append(minGap).append(" med ").append(decimal(median));
            if (m < n - 1) s.append(" (first ").append(m).append(')');
            s.append(" max ").append(maxGap).append(" ms");
        }
        s.append(" · ").append(draws()).append(draws() == 1 ? " redraw" : " redraws");
        total.append(s, " ");
        body.append(s, " · in onDraw ");
        wait.append(s, " · before onDraw ");
        merged.append(s, " · first-last invalidate ");
        traversal.append(s, " · to preDraw ");
        dispatch.append(s, " · preDraw-onDraw ");
        fill.append(s, " · fill ");
        chrome.append(s, " · chrome ");
        if (clips > 0) s.append(" · partial ").append(clipped).append('/').append(clips)
                .append(" (avg area ").append(decimal((double) clipPercent / clips)).append("%)");
        right.append(s, " · right ");
        other.append(s, " · other ");
        if (stepMax >= 0) s.append(" · step-invalidate max ").append(stepMax).append(" ms");
        return s.toString();
    }

    private static String decimal(double v) { return String.format(Locale.US, "%.1f", v); }
}
