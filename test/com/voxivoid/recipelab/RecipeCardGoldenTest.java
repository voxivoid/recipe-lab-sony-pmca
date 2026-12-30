package com.voxivoid.recipelab;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.junit.jupiter.api.Test;

/**
 * test/fixtures/card-golden.txt: what this app's recipe card (Share) says and where it puts it, so Recipe Lab Studio's
 * card is the same picture. Studio keeps the same file (test/fixtures/card-golden.txt) and checks its card against it.
 * The file is written from this class: after a change to the card, run the tests with RECIPELAB_WRITE_GOLDEN=1 and copy
 * the file to Studio.
 */
class RecipeCardGoldenTest {

    static final Path FILE = Paths.get("test/fixtures/card-golden.txt");
    static final String HEAD =
            "# Recipe Lab (camera) recipe card, in English: what it says and where; the same file is in Recipe Lab Studio.\n"
          + "# Written by RecipeCardGoldenTest (RECIPELAB_WRITE_GOLDEN=1 tools/test.sh RecipeCardGolden), never by hand.\n"
          + "# words|heading|pitch|line under the code\n"
          + "# layout|shape|headerTop,nameSize,pitchSize,scanSize|name|pitch|stripes|code|tile|line under the code\n"
          + "#   each rectangle left,top,right,bottom\n";

    static String num(float f) { return f == (long) f ? String.valueOf((long) f) : String.valueOf(f); }

    static String rect(float[] r) { return num(r[0]) + "," + num(r[1]) + "," + num(r[2]) + "," + num(r[3]); }

    static String file() {
        StringBuilder s = new StringBuilder(HEAD);
        s.append("words|").append(Lang.t("card_heading")).append('|').append(RecipeCardLayout.pitchLine()).append('|').append(RecipeCardLayout.scanLine()).append('\n');
        for (int shape = 0; shape < RecipeCardLayout.SHAPES; shape++) {
            RecipeCardLayout l = RecipeCardLayout.of(shape);
            s.append("layout|").append(RecipeCardLayout.LABEL[shape])
             .append('|').append(num(l.headerTop)).append(',').append(num(l.nameSize)).append(',').append(num(l.pitchSize)).append(',').append(num(l.scanSize));
            for (float[] r : new float[][] { l.name, l.pitch, l.band, l.qr, l.tile(), l.scan }) s.append('|').append(rect(r));
            s.append('\n');
        }
        return s.toString();
    }

    @Test void theFileIsWhatThisAppDraws() throws Exception {
        String want = file();
        if ("1".equals(System.getenv("RECIPELAB_WRITE_GOLDEN"))) Files.write(FILE, want.getBytes(StandardCharsets.UTF_8));
        assertEquals(want, new String(Files.readAllBytes(FILE), StandardCharsets.UTF_8),
                "run RECIPELAB_WRITE_GOLDEN=1 tools/test.sh RecipeCardGolden, then copy the file to Studio");
    }
}
