package com.voxivoid.recipelab;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Updating the app loses nothing, and what it writes stays readable by the versions before it. test/fixtures/released
 * holds what released versions wrote, made with their own code; and a file, link or preference from a version after this
 * one is left as it is.
 */
class ReleasedFilesTest {
    private static final Path DIR = Paths.get("test/fixtures/released");

    /** released.tsv's lines of one kind: the columns after it */
    private static List<String[]> lines(String kind) throws Exception {
        List<String[]> out = new ArrayList<>();
        for (String l : Files.readAllLines(DIR.resolve("released.tsv"), StandardCharsets.UTF_8))
            if (l.startsWith(kind + "\t")) out.add(l.substring(kind.length() + 1).split("\t", -1));
        assertFalse(out.isEmpty(), kind);
        return out;
    }

    private static Map<String, String> folder(File dir) throws Exception {
        Map<String, String> m = new TreeMap<>();
        for (File f : dir.listFiles()) m.put(f.getName(), new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
        return m;
    }

    private static Recipes.Recipe named(String version, String name) {
        for (CustomRecipes.Entry e : CustomRecipes.load(DIR.resolve(version).toFile()).entries) if (e.recipe.name.equals(name)) return e.recipe;
        throw new AssertionError(name);
    }

    private static void assertRecipe(Recipes.Recipe r, int... want) {
        assertArrayEquals(want, new int[] { r.style, r.sat, r.con, r.sharp, r.wbMode, r.kelvin, r.ab, r.gm, r.pe, r.ev, r.dro, r.sub }, r.name);
        assertFalse(r.hasLut(), r.name);
    }

    // ------------------------------------------------------------ recipe files
    @Test void recipeFilesOfReleasedVersionsReadAsTheyWereSaved() {
        for (String v : new String[] { "v1.11.1", "v1.17.3" }) {        // formats 1 and 2: the same recipes
            CustomRecipes.Loaded l = CustomRecipes.load(DIR.resolve(v).toFile());
            assertEquals(Collections.<String>emptyList(), l.skipped, v);
            assertEquals(v.equals("v1.11.1") ? 3 : 6, l.entries.size(), v);
            assertRecipe(named(v, "N0&XA )0z)"), 14, 2, 1, -2, 0, 0, 1, -3, 5, -12, 3, 2);
            assertRecipe(named(v, "N8&BC&9"), 7, -3, 1, -2, 14, 4100, 6, -3, 5, 14, 3, 1);
            assertRecipe(named(v, "N20()x')B"), 5, 3, 2, 3, 14, 6400, 5, -2, 1, -10, 6, 4);
        }
        Recipes.Recipe r = named("v1.17.3", "N15B'&");                    // format 3
        assertRecipe(r, 5, 3, 2, -1, 0, 0, -4, 1, 0, 15, 1, 0);
        assertEquals(new IspProfiles.Look(IspProfiles.CINE1, IspProfiles.SGAMUT3, -4, 2, 0, 84, -4, -23, -6, 6), r.look);
    }

    /** a recipe without a mixer, grade or LUT is the file v1.17.3 wrote for it, byte for byte: it, and Studio, read it */
    @Test void aRecipeOldAppsCanHoldIsWrittenAsTheyWriteIt() throws Exception {
        for (Map.Entry<String, String> f : folder(DIR.resolve("v1.17.3").toFile()).entrySet()) {
            Recipes.Recipe r = RecipeFormats.parse(f.getValue(), f.getKey()).recipe;
            assertEquals(f.getValue(), RecipeFormats.write(r, f.getValue().contains("made-on:") ? "ILCE-6000" : null), f.getKey());
        }
        MessageDigest files = MessageDigest.getInstance("SHA-256"), links = MessageDigest.getInstance("SHA-256");
        String[] table = lines("table").get(0)[1].split("\\|");
        for (int i = 0; i < table.length; i++) {
            Recipes.Recipe r = CustomRecipes.renamed(Recipes.ALL[i], CustomRecipes.copyName(Recipes.ALL[i].name, new ArrayList<String>()));
            files.update(RecipeFormats.write(r, "ILCE-6000").getBytes(StandardCharsets.UTF_8));
            links.update(RecipeShare.encode(r).getBytes(StandardCharsets.UTF_8));
        }
        assertEquals(lines("sha256-files").get(0)[1], hex(files.digest()), "a built-in recipe's file changed");
        assertEquals(lines("sha256-links").get(0)[1], hex(links.digest()), "a built-in recipe's link changed");
    }

    private static String hex(byte[] b) {
        StringBuilder s = new StringBuilder();
        for (byte x : b) s.append(String.format("%02x", x));
        return s.toString();
    }

    // ------------------------------------------------------------ the preferences
    /** the preference "recipe" is an index: recipes are only added after the ones there were */
    @Test void theRecipeAnOldAppRememberedIsStillTheOne() throws Exception {
        String[] table = lines("table").get(0)[1].split("\\|");
        for (int i = 0; i < table.length; i++) assertEquals(table[i], Recipes.ALL[Library.restoredIndex(i)].name, "index " + i);
    }

    @Test void anEditAppliedBeforeTheUpdateStillShows() throws Exception {
        for (String[] l : lines("rows")) {
            Recipes.Recipe r = named("v1.17.3", l[1]);
            int[] rows = Params.rowsFrom(l[2]);
            assertNotNull(rows, l[0]);
            int[] want = new int[Params.N];
            want[Params.R_KELVIN] = 55; want[Params.R_WBMODE] = 4;       // what the camera had before, for a recipe that keeps it
            LutLook.Cube cube = Params.stage(r, want);
            want[Params.R_CON]--;
            assertNull(cube);
            assertTrue(Params.lut(rows, null).neutral(), "no mixer, grade or LUT: " + l[0]);
            assertTrue(Params.showsAppliedEdit("custom:" + r.name, rows, null, "custom:" + r.name, want, null), l[0] + " " + r.name);
            assertTrue(Params.differsFromRecipe(r, rows, null), "and is EDITED");
            want[Params.R_CON]++;
            assertFalse(Params.showsAppliedEdit("custom:" + r.name, rows, null, "custom:" + r.name, want, null), "not the camera's any more");
        }
    }

    @Test void theStoredPictureProfileAndTheFavouritesStay() throws Exception {
        for (String[] l : lines("isplook")) assertEquals(named("v1.17.3", l[1]).look, Params.lookFrom(l[2]), l[0]);
        Library lib = new Library();
        lib.set(CustomRecipes.load(DIR.resolve("v1.17.3").toFile()).entries);
        for (String[] l : lines("favourites")) {
            List<Integer> f = Favorites.decode(l[1], lib);
            assertEquals(5, f.size(), "all but the one whose card is out");
            assertEquals(l[1], Favorites.encode(f, lib, l[1]), "kept as it was, for an older app too");
        }
    }

    // ------------------------------------------------------------ what a newer app left
    /** a folder a newer app wrote to, used by this one: its files are said to be newer, and nothing touches them */
    @Test void filesOfANewerAppAreLeftAloneWhateverTheAppDoes(@TempDir File tmp) throws Exception {
        File store = new File(tmp, "store"), card = new File(tmp, "RECIPES");
        assertTrue(store.mkdir() && card.mkdir());
        String newer = "format: " + (RecipeFormats.current().version() + 1) + "\nname: \"Mixer Look\"\nstyle: standard\nlayers: 3\n";
        for (File d : new File[] { store, card }) Files.write(new File(d, "MIXERLOO.YML").toPath(), newer.getBytes(StandardCharsets.UTF_8));
        Recipes.Recipe r = CustomRecipes.renamed(named("v1.17.3", "N8&BC&9"), "Mixer Look");

        CustomRecipes.Synced s = CustomRecipes.sync(store, card);
        assertTrue(s.store.entries.isEmpty() && s.restored.isEmpty() && s.imported.isEmpty());
        assertTrue(s.cardSkipped.get(0).endsWith("update the app"), s.cardSkipped.get(0));
        CustomRecipes.Entry e = CustomRecipes.keep(store, card, r, null, null);          // the same name, so the same 8.3 file name
        assertEquals("MIXERLO2.YML", e.file);
        e = CustomRecipes.keep(store, card, CustomRecipes.renamed(r, "Other"), null, e.file);
        CustomRecipes.sync(store, card);
        CustomRecipes.writeLinks(card, CustomRecipes.load(store).entries);
        CustomRecipes.forget(store, card, e.file);
        CustomRecipes.sync(store, card);
        CustomRecipes.writeLinks(card, CustomRecipes.load(store).entries);
        for (File d : new File[] { store, card }) assertEquals(Collections.singletonMap("MIXERLOO.YML", newer), folder(d), d.getName());
    }

    @Test void aLinkOfTheNextVersionIsNewer() {
        int[] b = RecipeShare.unBase64Url(RecipeShare.encode(named("v1.17.3", "N15B'&")).substring(RecipeShare.PREFIX.length()));
        byte[] next = new byte[b.length];
        for (int i = 0; i < b.length; i++) next[i] = (byte) b[i];
        next[0] = (byte) (RecipeShare.VERSION_LUT + 1);
        String link = RecipeShare.PREFIX + RecipeShare.base64Url(next);
        assertNull(RecipeShare.decode(link));
        assertEquals(QrScan.NEWER, QrScan.kind(link));
    }
}
