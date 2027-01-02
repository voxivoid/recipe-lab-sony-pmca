package com.voxivoid.recipelab;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

class LutOnTest {

    static final LutLook MIX = LutLook.ofMix(LutLookGoldenTest.MIX), GRADE = new LutLook(null, LutLookGoldenTest.GRADE, null, 100);
    static final LutLook CUBE = new LutLook(null, null, new LutLook.Cube(LutLookGoldenTest.film(), "Film"), 80);

    /** the camera's saved copy: the table, then the unit's padding */
    private static byte[] unit(LutLook l) { return Arrays.copyOf(LutOn.table(l), 1280); }

    private static LutLook fixture(Path p) throws Exception {
        return RecipeFormats.parse(new String(Files.readAllBytes(p), StandardCharsets.UTF_8), "x").recipe.lut;
    }

    @Test void theStockTableIsTheHelpers() throws Exception {
        String h = new String(Files.readAllBytes(Paths.get("jni/rlisp/lutstock.h")), StandardCharsets.US_ASCII);
        h = h.substring(h.indexOf("LUT_ILCE[1215] = {"));
        Matcher m = Pattern.compile("0x([0-9a-f]{2})").matcher(h.substring(0, h.indexOf('}')));
        byte[] stock = new byte[LutModel.BYTES];
        int n = 0;
        while (m.find()) stock[n++] = (byte) Integer.parseInt(m.group(1), 16);
        assertEquals(stock.length, n);
        assertArrayEquals(stock, LutOn.table(LutLook.NONE));
    }

    @Test void aTableIsTheStockPlusTheLookWithinTheCamerasRange() {
        int[] top = new int[LutMix.COUNT];
        for (int i = 0; i < top.length; i++) top[i] = LutMix.max(i);
        for (int sign = -1; sign <= 1; sign += 2) {
            int[] m = top.clone();
            for (int i = 0; i < m.length; i++) m[i] *= sign;
            LutLook l = LutLook.ofMix(m);
            byte[] stock = LutOn.table(LutLook.NONE), d = l.delta(), t = LutOn.table(l);
            boolean clamped = false;
            for (int i = 0; i < t.length; i++) {
                int sum = stock[i] + d[i];
                clamped |= sum < -64 || sum > 63;
                assertEquals(Math.max(-64, Math.min(63, sum)), t[i]);
            }
            assertTrue(clamped, "a case past the range");
        }
    }

    /** the same values are in Studio's test/profile_log_test.dart, from the same files */
    @Test void aFingerprintIsTheSameInStudio() throws Exception {
        assertEquals("dfa8eed248a6c844", LutOn.fingerprint(fixture(LutRecipeTest.MIXED)));
        assertEquals("3737c288a3c9c6b1", LutOn.fingerprint(fixture(LutRecipeTest.LARGEST)));
    }

    @Test void aFingerprintTellsLooksApartAndOnlyLooks() {
        assertEquals("off", LutOn.fingerprint(LutLook.NONE));
        assertTrue(LutOn.fingerprint(MIX).matches("[0-9a-f]{16}"));
        byte[] film = LutLookGoldenTest.film();
        String cube = LutOn.fingerprint(CUBE);
        assertEquals(cube, LutOn.fingerprint(new LutLook(null, null, new LutLook.Cube(film, "Another name"), 80)));
        assertEquals(cube, LutOn.fingerprint(new LutLook(null, null, new LutLook.Cube(RecipeShareV3.rounded(film), "Film"), 80)), "as a share link brings it");
        String[] all = { cube, LutOn.fingerprint(MIX), LutOn.fingerprint(GRADE), LutOn.fingerprint(new LutLook(null, null, CUBE.cube, 81)),
                LutOn.fingerprint(new LutLook(LutLookGoldenTest.MIX, LutLookGoldenTest.GRADE, null, 100)), LutOn.fingerprint(LutLook.ofMix(LutLookGoldenTest.TONE)), "off" };
        assertEquals(all.length, new java.util.HashSet<String>(Arrays.asList(all)).size());
    }

    @Test void onlyAConfirmedWriteIsKnown() {
        String mix = LutOn.fingerprint(MIX);
        assertEquals(mix, LutOn.after("RLISP 2 lutmix\nRESULT OK\n", MIX, "off"));
        assertEquals("off", LutOn.after("RLISP 2 lutmix\nRESULT OK\n", LutLook.NONE, mix));
        assertEquals("?", LutOn.after("RLISP 2 lutmix\nRESULT LUT NOTRIGGER\n", MIX, "off"), "not in the pictures yet");
        assertEquals("?", LutOn.after("RESULT ERR write\n", MIX, "off"));
        assertEquals("?", LutOn.after(null, MIX, "off"), "no answer");
        assertEquals("off", LutOn.after("RESULT LUT REFUSE owner\n", MIX, "off"), "nothing was written");
        assertNull(LutOn.after("RESULT LUT REFUSE owner\n", MIX, null));
    }

    @Test void whatWasConfirmedWinsOverTheCard() {
        String mix = LutOn.fingerprint(MIX);
        assertEquals(mix, LutOn.now(mix, false, unit(LutLook.NONE), null, false), "the saved copy is from the last power-off");
        assertEquals(mix, LutOn.now(mix, true, null, GRADE.fileText(), true), "another card");
        assertEquals("off", LutOn.now("off", false, unit(MIX), MIX.fileText(), false));
    }

    @Test void anUnsureWriteIsNotKnownUntilTheCameraSavedItsTable() {
        assertNull(LutOn.now("?", false, unit(MIX), MIX.fileText(), false));
        assertEquals(LutOn.fingerprint(MIX), LutOn.now("?", true, unit(MIX), MIX.fileText(), false));
        assertNull(LutOn.now("?", true, null, MIX.fileText(), false), "and could not be read");
    }

    @Test void theSavedTableIsComparedWithTheCardsLook() {
        for (LutLook l : new LutLook[] { MIX, GRADE, CUBE }) assertEquals(LutOn.fingerprint(l), LutOn.now(null, false, unit(l), l.fileText(), false));
        assertEquals("off", LutOn.now(null, false, unit(LutLook.NONE), null, false));
        assertEquals("off", LutOn.now(null, false, unit(LutLook.NONE), LutLook.NONE.fileText(), false));
        assertEquals("off", LutOn.now(null, false, unit(LutLook.NONE), MIX.fileText(), false), "a card from a camera with a look, in one without");
        assertNull(LutOn.now(null, false, unit(MIX), GRADE.fileText(), false), "another card's look");
        assertNull(LutOn.now(null, false, unit(MIX), null, false), "a new card");
        assertNull(LutOn.now(null, false, new byte[1280], null, false), "a body with its own table");
        assertNull(LutOn.now(null, false, new byte[10], null, false));
        assertNull(LutOn.now(null, false, unit(MIX), "format: 2\n" + MIX.lines(), false), "a newer app's file");
        // a cube at strength 0 changes nothing in the table, yet it is that recipe's look
        LutLook none = new LutLook(null, null, CUBE.cube, 0);
        assertEquals(LutOn.fingerprint(none), LutOn.now(null, false, unit(LutLook.NONE), none.fileText(), false));
    }

    @Test void withNoSavedTableTheCardIsTrustedUnlessATestMayBeOn() {
        assertEquals(LutOn.fingerprint(MIX), LutOn.now(null, false, null, MIX.fileText(), false));
        assertEquals("off", LutOn.now(null, true, null, LutLook.NONE.fileText(), false));
        assertNull(LutOn.now(null, false, null, MIX.fileText(), true));
        assertNull(LutOn.now(null, false, null, null, false));
        assertNull(LutOn.now(null, false, null, "format: 1\n" + LutMix.key(0) + ": 900\n", false));
    }
}
