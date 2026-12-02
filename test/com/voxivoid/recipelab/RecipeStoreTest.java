package com.voxivoid.recipelab;

import static com.voxivoid.recipelab.Fixtures.*;
import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The camera's copy of the custom recipes (CustomRecipes.sync, keep, forget): what counts, and what goes back on the card. */
class RecipeStoreTest {
    @TempDir File root;
    File store, card;

    @BeforeEach void folders() { store = new File(root, "app/RECIPES"); card = new File(root, "card/RECIPES"); }

    private static Recipes.Recipe mine(String name, String builtIn) { return CustomRecipes.renamed(recipe(builtIn), name); }

    private static List<String> names(CustomRecipes.Loaded l) {
        List<String> out = new ArrayList<String>();
        for (CustomRecipes.Entry e : l.entries) out.add(e.recipe.name);
        return out;
    }

    private static byte[] bytes(File f) throws IOException { return Files.readAllBytes(f.toPath()); }
    private static void write(File f, String text) throws IOException { f.getParentFile().mkdirs(); Files.write(f.toPath(), text.getBytes(StandardCharsets.UTF_8)); }

    @Test void aSaveIsTheSameFileInTheCameraAndOnTheCard() throws IOException {
        CustomRecipes.Entry e = CustomRecipes.keep(store, card, mine("Golden Hour", "Velvia"), "ILCE-6000", null);
        assertEquals("GOLDENHO.YML", e.file);
        assertArrayEquals(bytes(new File(store, e.file)), bytes(new File(card, e.file)));
    }

    @Test void aFormattedCardGetsEveryRecipeBack() throws IOException {
        CustomRecipes.keep(store, card, mine("Golden Hour", "Velvia"), null, null);
        CustomRecipes.keep(store, card, mine("Night", "Acros"), null, null);
        byte[] before = bytes(new File(card, "GOLDENHO.YML"));
        for (File f : card.listFiles()) f.delete();
        card.delete();                                                   // a format: not even the folder is left

        CustomRecipes.Synced y = CustomRecipes.sync(store, card);
        assertEquals(Arrays.asList("Golden Hour", "Night"), y.restored);
        assertTrue(y.imported.isEmpty());
        assertEquals(Arrays.asList("Golden Hour", "Night"), names(y.store));
        assertArrayEquals(before, bytes(new File(card, "GOLDENHO.YML")));
        assertEquals(Arrays.asList("Golden Hour", "Night"), names(CustomRecipes.load(card)));
    }

    @Test void oneFileDeletedOnAComputerComesBack() throws IOException {
        CustomRecipes.keep(store, card, mine("Golden Hour", "Velvia"), null, null);
        CustomRecipes.keep(store, card, mine("Night", "Acros"), null, null);
        assertTrue(new File(card, "NIGHT.YML").delete());
        assertEquals(Arrays.asList("Night"), CustomRecipes.sync(store, card).restored);
        assertTrue(new File(card, "NIGHT.YML").isFile());
    }

    @Test void aCardInStepChangesNothing() throws IOException {
        CustomRecipes.keep(store, card, mine("Golden Hour", "Velvia"), null, null);
        long when = new File(card, "GOLDENHO.YML").lastModified();
        CustomRecipes.Synced y = CustomRecipes.sync(store, card);
        assertTrue(y.restored.isEmpty() && y.imported.isEmpty() && y.problems.isEmpty());
        assertEquals(when, new File(card, "GOLDENHO.YML").lastModified());
    }

    @Test void aCardEditOfARecipeTheCameraHasIsUndone() throws IOException {
        CustomRecipes.keep(store, card, mine("Golden Hour", "Velvia"), null, null);
        byte[] kept = bytes(new File(store, "GOLDENHO.YML"));
        CustomRecipes.save(card, mine("Golden Hour", "Acros"), null, "GOLDENHO.YML");   // edited elsewhere, same name
        CustomRecipes.Synced y = CustomRecipes.sync(store, card);
        assertEquals(Arrays.asList("Golden Hour"), y.restored);
        assertArrayEquals(kept, bytes(new File(card, "GOLDENHO.YML")));
    }

    @Test void theFirstRunCopiesTheCardsRecipesIn() throws IOException {
        CustomRecipes.save(card, mine("Golden Hour", "Velvia"), null, null);   // written by an older app: card only
        CustomRecipes.save(card, mine("Night", "Acros"), null, null);
        byte[] onCard = bytes(new File(card, "NIGHT.YML"));
        CustomRecipes.Synced y = CustomRecipes.sync(store, card);
        assertEquals(Arrays.asList("Golden Hour", "Night"), y.imported);
        assertTrue(y.restored.isEmpty());
        assertEquals(Arrays.asList("Golden Hour", "Night"), names(y.store));
        assertArrayEquals(onCard, bytes(new File(store, "NIGHT.YML")));     // the same file, not rewritten
    }

    @Test void aRecipeFromAnotherCardOrAPhoneJoins() throws IOException {
        CustomRecipes.keep(store, card, mine("Golden Hour", "Velvia"), null, null);
        CustomRecipes.save(card, mine("From Phone", "Acros"), null, null);
        CustomRecipes.Synced y = CustomRecipes.sync(store, card);
        assertEquals(Arrays.asList("From Phone"), y.imported);
        assertEquals(Arrays.asList("From Phone", "Golden Hour"), names(CustomRecipes.load(store)));
    }

    @Test void aCardRecipeUnderAFileNameTheCameraUsesIsKeptUnderAnother() throws IOException {
        CustomRecipes.keep(store, card, mine("Golden Hour", "Velvia"), null, null);
        // another card: its GOLDENHO.YML is a different recipe
        File other = new File(root, "other/RECIPES");
        CustomRecipes.save(other, mine("Goldenhour Two", "Acros"), null, null);
        assertTrue(new File(other, "GOLDENHO.YML").isFile());
        CustomRecipes.Synced y = CustomRecipes.sync(store, other);
        assertEquals(Arrays.asList("Goldenhour Two"), y.imported);
        assertEquals(Arrays.asList("Golden Hour", "Goldenhour Two"), names(CustomRecipes.load(store)));
        assertEquals(Arrays.asList("Golden Hour", "Goldenhour Two"), names(CustomRecipes.load(other)));   // nothing lost on that card
    }

    @Test void aCardFileTheAppCannotReadIsNeverOverwritten() throws IOException {
        CustomRecipes.keep(store, card, mine("Golden Hour", "Velvia"), null, null);
        String newer = "format: 99\nname: Golden Hour\n";
        write(new File(card, "GOLDENHO.YML"), newer);
        CustomRecipes.Synced y = CustomRecipes.sync(store, card);
        assertTrue(y.restored.isEmpty());
        assertEquals(1, y.problems.size());
        assertEquals(1, y.cardSkipped.size());
        assertEquals(newer, new String(bytes(new File(card, "GOLDENHO.YML")), StandardCharsets.UTF_8));
        assertEquals(Arrays.asList("Golden Hour"), names(y.store));                 // the camera still has it
    }

    @Test void noCardReadsTheCameraAndWritesNothing() throws IOException {
        CustomRecipes.keep(store, card, mine("Golden Hour", "Velvia"), null, null);
        CustomRecipes.Synced y = CustomRecipes.sync(store, null);
        assertEquals(Arrays.asList("Golden Hour"), names(y.store));
        assertTrue(y.restored.isEmpty() && y.imported.isEmpty());
    }

    @Test void aRenameLeavesNoOldFileToComeBackIn() throws IOException {
        CustomRecipes.Entry e = CustomRecipes.keep(store, card, mine("Old", "Velvia"), null, null);
        CustomRecipes.Entry r = CustomRecipes.keep(store, card, CustomRecipes.renamed(e.recipe, "New"), null, e.file);
        assertFalse(new File(card, e.file).exists());
        assertFalse(new File(store, e.file).exists());
        CustomRecipes.Synced y = CustomRecipes.sync(store, card);
        assertTrue(y.imported.isEmpty() && y.restored.isEmpty());
        assertEquals(Arrays.asList("New"), names(y.store));
        assertEquals(r.file, y.store.entries.get(0).file);
    }

    @Test void aSaveNeverTakesTheNameOfAFileOnTheCard() throws IOException {
        String newer = "format: 99\nname: Something\n";
        write(new File(card, "GOLDENHO.YML"), newer);                           // not readable here, but someone's
        CustomRecipes.Entry e = CustomRecipes.keep(store, card, mine("Golden Hour", "Velvia"), null, null);
        assertEquals("GOLDENH2.YML", e.file);
        assertEquals(newer, new String(bytes(new File(card, "GOLDENHO.YML")), StandardCharsets.UTF_8));
    }

    @Test void deleteInTheAppIsTheOnlyWayOut() throws IOException {
        CustomRecipes.Entry e = CustomRecipes.keep(store, card, mine("Gone", "Velvia"), null, null);
        CustomRecipes.forget(store, card, e.file);
        assertFalse(new File(card, e.file).exists());
        assertFalse(new File(store, e.file).exists());
        CustomRecipes.Synced y = CustomRecipes.sync(store, card);
        assertTrue(y.store.entries.isEmpty() && y.restored.isEmpty() && y.imported.isEmpty());
    }

    @Test void withoutACardNothingIsSavedOrDeleted() throws IOException {
        assertThrows(IOException.class, () -> CustomRecipes.keep(store, null, mine("X", "Velvia"), null, null));
        CustomRecipes.Entry e = CustomRecipes.keep(store, card, mine("Kept", "Velvia"), null, null);
        assertThrows(IOException.class, () -> CustomRecipes.forget(store, null, e.file));
        assertTrue(new File(store, e.file).isFile());
    }
}
