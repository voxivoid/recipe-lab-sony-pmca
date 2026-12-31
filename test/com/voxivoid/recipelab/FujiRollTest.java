package com.voxivoid.recipelab;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Fujifilm-style dual-roll picker model and single/dual rotary mapping. */
class FujiRollTest {

    @Test void everyBuiltInRecipeBelongsToExactlyOneCategory() {
        Library lib = new Library();
        List<Integer> favs = new ArrayList<Integer>();
        Set<Integer> seen = new HashSet<Integer>();
        int total = 0;
        for (int c = FujiRoll.CAT_FUJI; c < FujiRoll.CATS; c++) {
            int n = FujiRoll.count(c, favs, lib);
            assertTrue(n > 0, "category " + FujiRoll.shortName(c) + " should not be empty");
            total += n;
            for (int i = 0; i < n; i++) {
                int idx = FujiRoll.recipeAt(c, i, favs, lib);
                assertTrue(seen.add(idx), "recipe " + idx + " duplicated across rolls");
                assertEquals(i, FujiRoll.positionIn(c, idx, favs, lib));
            }
        }
        assertEquals(Recipes.ALL.length, total);
        assertEquals(Recipes.ALL.length, seen.size());
    }

    @Test void everyRecipeHasAShortNonEmptyBadgeCode() {
        for (Recipes.Recipe r : Recipes.ALL) {
            String code = FujiRoll.badgeCode(r);
            assertNotNull(code, r.name);
            assertTrue(code.length() >= 1 && code.length() <= 4, r.name + " -> " + code);
        }
    }

    @Test void categoryAndItemSteppingWrapInBothDirections() {
        Library lib = new Library();
        List<Integer> favs = Arrays.asList(0, 1);
        assertEquals(FujiRoll.CATS - 1, FujiRoll.nextCategory(0, -1));
        assertEquals(0, FujiRoll.nextCategory(FujiRoll.CATS - 1, +1));

        int first = FujiRoll.landing(FujiRoll.CAT_FUJI, favs, lib);
        int second = FujiRoll.nextIn(FujiRoll.CAT_FUJI, first, +1, favs, lib);
        assertEquals(first, FujiRoll.nextIn(FujiRoll.CAT_FUJI, second, -1, favs, lib));
        assertEquals(-1, FujiRoll.landing(FujiRoll.CAT_CUSTOM, favs, lib), "empty custom roll");
        assertEquals(-1, FujiRoll.nextIn(FujiRoll.CAT_CUSTOM, 0, +1, favs, lib));
    }

    @Test void openingCategoryKeepsCurrentRollWhenItContainsTheRecipe() {
        Library lib = new Library();
        int velvia = Fixtures.indexOf("Velvia");
        List<Integer> favs = Arrays.asList(velvia);
        assertEquals(FujiRoll.CAT_FAV, FujiRoll.openingCategory(favs, velvia, lib, FujiRoll.CAT_FAV));
        assertEquals(FujiRoll.CAT_FUJI, FujiRoll.openingCategory(favs, velvia, lib, FujiRoll.CAT_SONY));
    }

    @Test void dualWheelAndSingleWheelRotaryRouting() {
        assertTrue(Keys.singleRotaryModel("ILCE-5000"));
        assertTrue(Keys.singleRotaryModel("ILCE-5100"));
        assertTrue(Keys.singleRotaryModel("DSC-HX60V"));
        assertTrue(Keys.singleRotaryModel("DSC-WX500"));
        assertFalse(Keys.singleRotaryModel("ILCE-6000"));
        assertFalse(Keys.singleRotaryModel("ILCE-7M2"));
        assertFalse(Keys.singleRotaryModel(null));

        // Dual-wheel (e.g. A6000): DIAL_2 is inner recipe roll, DIAL_1 is outer group roll
        assertEquals(+1, Keys.fujiWheelTurn(Keys.K_DIAL2_CW, false));
        assertEquals(-1, Keys.fujiWheelTurn(Keys.K_DIAL2_CCW, false));
        assertEquals(0, Keys.fujiWheelTurn(Keys.K_DIAL_CW, false));
        assertEquals(+1, Keys.fujiDialTurn(Keys.K_DIAL_CW, false));
        assertEquals(-1, Keys.fujiDialTurn(Keys.K_DIAL_CCW, false));
        assertEquals(0, Keys.fujiDialTurn(Keys.K_DIAL2_CW, false));

        // Single-wheel (e.g. A5000/A5100/HX60): sole rotary arrives as DIAL_1 -> walks recipes, never steals groups
        assertEquals(+1, Keys.fujiWheelTurn(Keys.K_DIAL_CW, true));
        assertEquals(-1, Keys.fujiWheelTurn(Keys.K_DIAL_CCW, true));
        assertEquals(0, Keys.fujiDialTurn(Keys.K_DIAL_CW, true));
        assertEquals(0, Keys.fujiDialTurn(Keys.K_DIAL_CCW, true));
    }
}
