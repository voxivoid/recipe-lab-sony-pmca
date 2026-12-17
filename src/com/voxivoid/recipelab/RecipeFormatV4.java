package com.voxivoid.recipelab;

import java.util.Map;

import static com.voxivoid.recipelab.CustomRecipes.bad;
import static com.voxivoid.recipelab.CustomRecipes.integer;

/**
 * Format 4 of the custom recipe file: format 3's keys, plus the colour mixer and tone points ({@link LutMix}), which the
 * camera writes into its 3D LUT. Only a recipe with a mixer is written in it ({@link RecipeFormats#writerFor}): one without
 * stays a format 2 or 3 file, so apps and Recipe Lab Studio versions that do not know the mixer keep reading it. A format 4
 * file is skipped by them as made by a newer version, rather than read without its mixer: a different look.
 *
 * The keys, all optional, an entry left out is 0 and a file writes only the ones that are not:
 * {@code mixer-<band>-hue}, {@code mixer-<band>-saturation} and {@code mixer-<band>-luminance} for each band of
 * {@link LutMix#BAND} (lower case), and {@code tone-blacks}, {@code tone-shadows}, {@code tone-midtones},
 * {@code tone-highlights}, {@code tone-whites}. Ranges and what a step is worth: {@link LutMix}.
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
        StringBuilder s = new StringBuilder(v3.substring(0, at)).append("\nformat: 4\n").append(v3.substring(at + from.length()));
        if (r.mix == null) return s.toString();
        s.append("# colour mixer and tone, each entry 0 when left out\n");
        for (int i = 0; i < LutMix.COUNT; i++) {
            if (r.mix[i] == 0) continue;
            String k = LutMix.key(i);
            s.append(k).append(": ").append(r.mix[i] > 0 ? "+" + r.mix[i] : String.valueOf(r.mix[i]));
            s.append(" # -").append(LutMix.max(i)).append(" .. +").append(LutMix.max(i)).append('\n');
        }
        return s.toString();
    }

    public CustomRecipes.Parsed read(Map<String, String> kv, String fileName) {
        CustomRecipes.Parsed p = V3.read(kv, fileName);
        if (p.recipe == null) return p;
        int[] mix = new int[LutMix.COUNT];
        for (int i = 0; i < LutMix.COUNT; i++) {
            String v = kv.get(LutMix.key(i));
            if (v == null) continue;
            Integer x = integer(v);
            if (x == null || Math.abs(x) > LutMix.max(i)) return CustomRecipes.Parsed.fail(bad(LutMix.key(i), v));
            mix[i] = x;
        }
        Recipes.Recipe r = p.recipe;
        return CustomRecipes.Parsed.ok(new Recipes.Recipe(r.group, r.name, r.style, r.sat, r.con, r.sharp, r.wbMode, r.kelvin, r.ab, r.gm, r.pe, r.ev, r.dro, r.sub, r.look, mix));
    }
}
