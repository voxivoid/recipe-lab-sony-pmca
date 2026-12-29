package com.voxivoid.recipelab;

import java.util.Map;

import static com.voxivoid.recipelab.CustomRecipes.bad;

/**
 * Format 4 of the custom recipe file: format 3's keys, plus what the camera writes into its 3D LUT ({@link LutLook}): the
 * colour mixer, the tone points, the grading wheels and a .cube look. Only a recipe with one of them is written in it
 * ({@link RecipeFormats#writerFor}): one without stays a format 2 or 3 file, so apps and Recipe Lab Studio versions that do
 * not know them keep reading it. A format 4 file is skipped by them as made by a newer version, rather than read without
 * them: a different look.
 *
 * The keys, all optional: {@code mixer-*} and {@code tone-*} ({@link LutMix#key}), {@code grade-*} ({@link LutGrade#key}),
 * {@code lut-name}, {@code lut-strength} and {@code lut}. A file writes only the ones that are not at their default;
 * {@link LutLook} writes and reads them.
 *
 * Once released, this class does not change. No android.* import may appear here (tools/test.sh).
 */
final class RecipeFormatV4 implements RecipeFormat {
    private static final RecipeFormatV3 V3 = new RecipeFormatV3();

    public int version() { return 4; }

    public String write(Recipes.Recipe r, String madeOn) {
        String v3 = V3.write(r, madeOn), from = "\nformat: 3\n";
        int at = v3.indexOf(from);
        if (at < 0) throw new IllegalStateException("format 3 wrote no format line");
        return v3.substring(0, at) + "\nformat: 4\n" + v3.substring(at + from.length()) + (r.lut == null ? "" : r.lut.lines());
    }

    public CustomRecipes.Parsed read(Map<String, String> kv, String fileName) {
        CustomRecipes.Parsed p = V3.read(kv, fileName);
        if (p.recipe == null) return p;
        LutLook lut;
        try { lut = LutLook.read(kv); } catch (LutLook.BadValue e) { return CustomRecipes.Parsed.fail(bad(e.key, e.value)); }
        Recipes.Recipe r = p.recipe;
        return CustomRecipes.Parsed.ok(new Recipes.Recipe(r.group, r.name, r.style, r.sat, r.con, r.sharp, r.wbMode, r.kelvin, r.ab, r.gm, r.pe, r.ev, r.dro, r.sub, r.look, lut));
    }
}
