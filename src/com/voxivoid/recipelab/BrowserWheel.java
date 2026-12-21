package com.voxivoid.recipelab;

/**
 * The brand list's wheel, counted. The list covers the live view, so a step under it moves the highlight only: the
 * camera keeps the recipe the list opened with, and comes up to the highlighted one when the list closes — or when
 * the shutter fires inside it. The count is the steps the camera has not caught up with; the opening itself never
 * counts, or closing would re-apply the recipe the camera already holds.
 *
 * No android.* import may appear here (tools/test.sh).
 */
final class BrowserWheel {
    private int pending;
    private final int[] rows = new int[Params.N];

    /** the list opened, or the camera caught up inside it: the steps from here on are the ones it has not seen */
    void opened() { pending = 0; }

    /** Stage each landing in order (a recipe may keep the previous WB). Preview callbacks
     * still see the last settled rows while the user is moving through the list. */
    int[] stage(int[] live) {
        if (!pending()) System.arraycopy(live, 0, rows, 0, rows.length);
        pending++;
        return rows;
    }

    boolean settle(int[] live) {
        if (!pending()) return false;
        System.arraycopy(rows, 0, live, 0, rows.length);
        pending = 0;
        return true;
    }

    /** how many steps the camera has not caught up with */
    int owed() { return pending; }

    /** whether closing the list has to bring the camera up to the highlight */
    boolean pending() { return pending > 0; }

}
