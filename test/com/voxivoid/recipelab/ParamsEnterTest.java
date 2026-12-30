package com.voxivoid.recipelab;

import static com.voxivoid.recipelab.Params.*;
import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** The centre button: what a short press does, and where a hold marks a favorite instead; and where a MENU hold opens the app menu. */
class ParamsEnterTest {

    @Test void theChipStripOnlyTakesTheKeysUnderTheFullPanel() {
        assertTrue(onRecipeLine(OV_FULL, LINE_RECIPE));
        assertFalse(onRecipeLine(OV_FULL, LINE_TABS), "the full panel with the cursor on the tabs");
        assertTrue(onRecipeLine(OV_PILL, LINE_TABS), "no tabs under the pill, so the keys stay on the recipe");
        assertTrue(onRecipeLine(OV_HIDDEN, LINE_TABS), "nor with the overlay hidden");
    }

    @Test void aShortPressPicksTheRecipeFromTheRecipeLine() {
        assertEquals(ENTER_PICK, enterAction(OV_FULL, LINE_RECIPE, COL_RECIPES));
        assertEquals(ENTER_PICK, enterAction(OV_PILL, LINE_TABS, COL_RECIPES), "the pill has no tabs");
        assertEquals(ENTER_PICK, enterAction(OV_HIDDEN, LINE_TABS, COL_RECIPES));
    }

    @Test void aShortPressFocusesAChipFromTheChipStrip() {
        assertEquals(ENTER_BUTTON, enterAction(OV_FULL, LINE_TABS, COL_RECIPES));
        assertEquals(ENTER_BUTTON, enterAction(OV_FULL, LINE_ACTIONS, COL_GROUPS), "the browser column is meaningless here");
    }

    @Test void aShortPressInTheBrowserStepsIntoTheRecipeColumnThenPicks() {
        assertEquals(ENTER_BROWSER_COLUMN, enterAction(OV_BROWSER, LINE_RECIPE, COL_GROUPS));
        assertEquals(ENTER_BROWSER_PICK, enterAction(OV_BROWSER, LINE_RECIPE, COL_RECIPES));
        assertEquals(ENTER_BROWSER_COLUMN, enterAction(OV_BROWSER, LINE_TABS, COL_GROUPS), "the tabs are not reachable in the browser");
    }

    @Test void aHoldMarksAFavoriteWhereverARecipeIsWhatTheScreenIsAbout() {
        assertTrue(holdMarksFavorite(OV_FULL, LINE_RECIPE, COL_RECIPES));
        assertTrue(holdMarksFavorite(OV_PILL, LINE_TABS, COL_RECIPES), "the pill names a recipe");
        assertTrue(holdMarksFavorite(OV_HIDDEN, LINE_TABS, COL_RECIPES));
        assertTrue(holdMarksFavorite(OV_BROWSER, LINE_RECIPE, COL_RECIPES));
    }

    @Test void aHoldDoesNothingOnAChipOrOnTheGroupColumn() {
        assertFalse(holdMarksFavorite(OV_FULL, LINE_TABS, COL_RECIPES), "the highlight is a value, not a recipe");
        assertFalse(holdMarksFavorite(OV_BROWSER, LINE_RECIPE, COL_GROUPS), "the highlight is a group");
    }

    @Test void aHoldNeverStealsTheKeyFromFocusingAChip() {
        // the two must agree: wherever a hold marks, the short press is a pick; wherever it focuses, a hold is inert
        for (int overlay : new int[] { OV_FULL, OV_QUIET, OV_PILL, OV_HIDDEN, OV_BROWSER }) {
            for (int row : new int[] { LINE_RECIPE, LINE_TABS, LINE_ACTIONS }) {
                for (int col : new int[] { COL_GROUPS, COL_RECIPES }) {
                    int action = enterAction(overlay, row, col);
                    boolean marks = holdMarksFavorite(overlay, row, col);
                    String at = "overlay " + overlay + " row " + row + " col " + col;
                    if (action == ENTER_BUTTON || action == ENTER_BROWSER_COLUMN) assertFalse(marks, at);
                    else assertTrue(marks, at);
                }
            }
        }
    }

    @Test void thePanelWithoutKeysIsTheFullPanel() {
        assertTrue(panelUp(OV_FULL));
        assertTrue(panelUp(OV_QUIET));
        assertFalse(panelUp(OV_PILL));
        assertFalse(panelUp(OV_HIDDEN));
        assertFalse(panelUp(OV_BROWSER));
        assertFalse(onRecipeLine(OV_QUIET, LINE_TABS), "its tabs take the keys as with the legend");
        assertEquals(ENTER_BUTTON, enterAction(OV_QUIET, LINE_TABS, COL_RECIPES));
        assertTrue(menuHoldArms(OV_QUIET, false));
    }

    @Test void downWalksRecipeChipsButtonsAndWraps() {
        assertEquals(LINE_ACTIONS, nextLine(LINE_RECIPE, +1, true), "the buttons are under the name");
        assertEquals(LINE_TABS, nextLine(LINE_ACTIONS, +1, true));
        assertEquals(LINE_RECIPE, nextLine(LINE_TABS, +1, true));
        assertEquals(LINE_TABS, nextLine(LINE_RECIPE, -1, true), "up from the recipe name wraps to the tabs");
        assertEquals(LINE_ACTIONS, nextLine(LINE_TABS, -1, true));
        assertEquals(LINE_RECIPE, nextLine(LINE_ACTIONS, -1, true));
        // without buttons
        assertEquals(LINE_TABS, nextLine(LINE_RECIPE, +1, false));
        assertEquals(LINE_RECIPE, nextLine(LINE_TABS, +1, false), "as before the buttons: recipe and tabs toggle");
        assertEquals(LINE_TABS, nextLine(LINE_RECIPE, -1, false));
        assertEquals(LINE_RECIPE, nextLine(LINE_TABS, -1, false));
        assertEquals(LINE_TABS, nextLine(LINE_ACTIONS, +1, false), "buttons that just went away count as the recipe");
    }

    @Test void aMenuHoldOpensTheAppMenuFromTheLiveScreen() {
        assertTrue(menuHoldArms(OV_FULL, false));
        assertTrue(menuHoldArms(OV_PILL, false));
        assertTrue(menuHoldArms(OV_HIDDEN, false), "hidden is where a body without AEL most needs the way back");
    }

    @Test void aMenuHoldDoesNotArmWhereMenuActsOnThePress() {
        assertFalse(menuHoldArms(OV_FULL, true), "MENU goes back a step");
        assertFalse(menuHoldArms(OV_BROWSER, false), "MENU closes the browser");
    }

    @Test void leavingTheBrowserGoesBackToTheFullPanelItCameFrom() {
        assertEquals(OV_QUIET, fullPanel(OV_BROWSER, OV_QUIET), "the one without the legend, if that is how it was left");
        assertEquals(OV_FULL, fullPanel(OV_BROWSER, OV_FULL));
        assertEquals(OV_FULL, fullPanel(OV_BROWSER, OV_PILL), "the pill and hidden come back as the full panel");
        assertEquals(OV_FULL, fullPanel(OV_BROWSER, OV_HIDDEN));
    }

    @Test void theFullPanelOfALiveScreenIsItsOwn() {
        assertEquals(OV_QUIET, fullPanel(OV_QUIET, OV_FULL));
        assertEquals(OV_FULL, fullPanel(OV_FULL, OV_QUIET), "where it was before only counts from the browser");
        assertEquals(OV_FULL, fullPanel(OV_PILL, OV_QUIET));
        assertEquals(OV_FULL, fullPanel(OV_HIDDEN, OV_FULL));
    }
}
