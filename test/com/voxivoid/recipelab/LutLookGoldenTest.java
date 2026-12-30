package com.voxivoid.recipelab;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * test/fixtures/lutlook-golden.txt: the tables this app composes for a set of looks. Recipe Lab Studio keeps the same file
 * (rust/tests/fixtures/) and checks its own composition against it, so its preview shows what the camera shoots. Written
 * from here: after a change to LutModel, LutMix, LutGrade or LutLook run RECIPELAB_WRITE_GOLDEN=1 and copy it to Studio.
 */
class LutLookGoldenTest {
    static final Path FILE = Paths.get("test/fixtures/lutlook-golden.txt");
    static final String HEAD =
            "# The camera's 3D LUT as Recipe Lab composes it (LutLook.delta); the same file is in Recipe Lab Studio.\n"
          + "# Written by LutLookGoldenTest (RECIPELAB_WRITE_GOLDEN=1 tools/test.sh LutLookGolden), never by hand.\n"
          + "# Per case, one line each:\n"
          + "# case <name>\n"
          + "# mix <29 values: hue, saturation, luminance of red orange yellow green aqua blue purple magenta, then tone blacks shadows midtones highlights whites>\n"
          + "# grade <14 values: hue, saturation, luminance of shadows midtones highlights global, then blending, balance>\n"
          + "# strength <the cube's, 0..100>\n"
          + "# cube <base64 of its table, or - for none>\n"
          + "# delta <base64 of the composed table>\n"
          + "# A table is 1215 int8: dY, then dCb, then dCr, 405 each; node = y*81 + cb*9 + cr, Y 0..256 step 64, Cb and Cr -128/0.765..128/0.765 in eight steps.\n";

    static final int[] MIX = { 12, -5, 3, -30, 7, -8, 5, 20, 0, 0, -14, 6, 9, 9, 9, -17, -20, 11, 25, 4, -20, -3, 1, 2, 0, 0, 0, 0, 0 };
    static final int[] TONE = { 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 6, -4, 3, -9, -12 };
    static final int[] GRADE = { 215, 45, -10, 95, 12, 8, 38, 60, 15, 300, 10, -5, 65, -30 };

    private static int[] with(int[] g, int i, int v) { int[] c = g.clone(); c[i] = v; return c; }
    private static int[] plus(int[] a, int[] b) { int[] c = a.clone(); for (int i = 0; i < c.length; i++) c[i] += b[i]; return c; }
    private static int[] ends(boolean max) { int[] m = new int[LutMix.COUNT]; for (int i = 0; i < m.length; i++) m[i] = max ? LutMix.max(i) : -LutMix.max(i); return m; }
    private static int[] gradeEnds(boolean max) { int[] g = new int[LutGrade.COUNT]; for (int i = 0; i < g.length; i++) g[i] = max || LutGrade.isHue(i) || i % 3 == LutGrade.SAT ? LutGrade.max(i) : LutGrade.min(i); return g; }

    /** a look someone might load: warm highlights, teal shadows, less green; smooth, unlike LutLookTest.table */
    static byte[] film() {
        byte[] t = new byte[LutModel.BYTES];
        for (int n = 0; n < LutModel.PLANE; n++) {
            int y = n / 81 - 2, cb = n / 9 % 9 - 4, cr = n % 9 - 4;
            t[n] = (byte) (8 - 3 * y * y + cr - cb);
            t[LutModel.PLANE + n] = (byte) (-3 * y - 2 * cb + cr);
            t[2 * LutModel.PLANE + n] = (byte) (4 * y - 3 * cr - cb);
        }
        return t;
    }

    private static void add(StringBuilder s, String name, int[] mix, int[] grade, byte[] cube, int strength) {
        LutLook l = new LutLook(mix, grade, cube == null ? null : new LutLook.Cube(cube, "LUT"), strength);
        assertNull(l.problem(), name);
        s.append("case ").append(name).append("\nmix ").append(LutMix.text(l.mix())).append("\ngrade ").append(LutMix.text(l.grade()))
         .append("\nstrength ").append(l.strength).append("\ncube ").append(cube == null ? "-" : LutLook.base64(cube))
         .append("\ndelta ").append(LutLook.base64(l.delta())).append('\n');
    }

    static String file() {
        StringBuilder s = new StringBuilder(HEAD);
        byte[] rough = LutLookTest.table(3), film = film();
        add(s, "neutral", null, null, null, 100);
        add(s, "mixer", MIX, null, null, 100);
        add(s, "tone", TONE, null, null, 100);
        add(s, "mixer max", ends(true), null, null, 100);
        add(s, "mixer min", ends(false), null, null, 100);
        for (int r = 0; r < LutGrade.RANGES; r++) add(s, "grade " + LutGrade.RANGE[r].toLowerCase(java.util.Locale.US), null, LutLookTest.grade(r, 37 + 85 * r, 70, r % 2 == 0 ? 25 : -25), null, 100);
        add(s, "grade all", null, GRADE, null, 100);
        add(s, "blending 0", null, with(GRADE, LutGrade.BLENDING, 0), null, 100);
        add(s, "blending 100", null, with(GRADE, LutGrade.BLENDING, 100), null, 100);
        add(s, "balance -100", null, with(GRADE, LutGrade.BALANCE, -100), null, 100);
        add(s, "balance 100", null, with(GRADE, LutGrade.BALANCE, 100), null, 100);
        add(s, "extremes max", ends(true), gradeEnds(true), rough, 100);
        add(s, "extremes min", ends(false), gradeEnds(false), rough, 100);
        add(s, "cube 100", null, null, film, 100);
        add(s, "cube 50", null, null, film, 50);
        add(s, "cube 0", null, null, film, 0);
        add(s, "cube rough 33", null, null, rough, 33);
        add(s, "cube and mixer", MIX, null, film, 80);
        add(s, "cube rough and mixer", MIX, null, rough, 100);
        add(s, "cube, mixer, tone and grade", plus(MIX, TONE), GRADE, film, 100);
        add(s, "cube rough, mixer, tone and grade", plus(MIX, TONE), GRADE, rough, 65);
        return s.toString();
    }

    @Test void theFileIsWhatThisAppWrites() throws Exception {
        String want = file();
        if ("1".equals(System.getenv("RECIPELAB_WRITE_GOLDEN"))) Files.write(FILE, want.getBytes(StandardCharsets.UTF_8));
        assertEquals(want, new String(Files.readAllBytes(FILE), StandardCharsets.UTF_8),
                "run RECIPELAB_WRITE_GOLDEN=1 tools/test.sh LutLookGolden, then copy the file to Studio");
    }

    private static int[] ints(String s) { String[] p = s.split(","); int[] v = new int[p.length]; for (int i = 0; i < v.length; i++) v[i] = Integer.parseInt(p[i]); return v; }

    /** the file says enough to compose every case again from its text alone, as Studio does */
    @Test void everyCaseComposesFromTheFileItself() throws Exception {
        List<String> lines = Files.readAllLines(FILE, StandardCharsets.UTF_8);
        int cases = 0;
        for (int i = 0; i < lines.size(); i++) {
            if (!lines.get(i).startsWith("case ")) continue;
            String cube = lines.get(i + 4).substring("cube ".length());
            LutLook l = new LutLook(ints(lines.get(i + 1).substring("mix ".length())), ints(lines.get(i + 2).substring("grade ".length())),
                    cube.equals("-") ? null : new LutLook.Cube(LutLook.unBase64(cube), "LUT"), Integer.parseInt(lines.get(i + 3).substring("strength ".length())));
            assertArrayEquals(LutLook.unBase64(lines.get(i + 5).substring("delta ".length())), l.delta(), lines.get(i));
            cases++;
        }
        assertEquals(24, cases);
    }
}
