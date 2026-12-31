package com.voxivoid.recipelab;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Fujifilm-style dual vertical film-roll browser model: 7 disjoint category rolls on the outer right strip
 * (controlled by Top Dial / Left-Right) and individual recipes on the inner right roll
 * (controlled by Rear Control Wheel / Up-Down), rendered translucent over live view.
 *
 * <p>Camera-free (no {@code android.*} imports) so {@code tools/test.sh} verifies full recipe coverage and badges.
 */
final class FujiRoll {
    private FujiRoll() {}

    static final int CAT_FAV = 0, CAT_CUSTOM = 1, CAT_FUJI = 2, CAT_FILM = 3, CAT_BRAND = 4, CAT_BW = 5, CAT_SONY = 6, CATS = 7;

    private static final String[] SHORT_NAMES = { "FAV", "CUST", "FUJI", "FILM", "BRND", "B&W", "SONY" };
    private static final String[] FULL_NAMES = { "FAVORITES", "CUSTOM RECIPES", "FUJI SIM", "FILM STOCKS", "CAMERA BRANDS", "BLACK & WHITE", "SONY & PROFILES" };

    /** Precomputed built-in recipe indices per category (for CAT_FUJI..CAT_SONY). */
    private static final int[][] BUILTIN = new int[CATS][];

    static {
        @SuppressWarnings("unchecked")
        List<Integer>[] buckets = new List[CATS];
        for (int c = 0; c < CATS; c++) buckets[c] = new ArrayList<Integer>();
        for (int i = 0; i < Recipes.ALL.length; i++) buckets[builtInCategory(Recipes.ALL[i])].add(i);
        for (int c = 0; c < CATS; c++) {
            List<Integer> b = buckets[c];
            BUILTIN[c] = new int[b.size()];
            for (int k = 0; k < b.size(); k++) BUILTIN[c][k] = b.get(k);
        }
    }

    /** Exact disjoint partition of built-in recipes into the 5 built-in rolls (FUJI, FILM, BRND, B&W, SONY). */
    static int builtInCategory(Recipes.Recipe r) {
        if (r.style == Recipes.MONO || r.pe == Recipes.PE_HCMONO || r.group == 11) return CAT_BW;
        switch (r.group) {
            case 1: return CAT_FUJI;
            case 2: case 3: case 4: case 10: return CAT_FILM;
            case 5: case 6: case 7: case 8: case 9: return CAT_BRAND;
            default: return CAT_SONY;
        }
    }

    static String shortName(int cat) { return cat >= 0 && cat < CATS ? SHORT_NAMES[cat] : "?"; }
    static String fullName(int cat) { return cat >= 0 && cat < CATS ? FULL_NAMES[cat] : "?"; }

    static int nextCategory(int cat, int dir) { return (cat + CATS + dir) % CATS; }

    static int count(int cat, List<Integer> favs, Library lib) {
        if (cat == CAT_FAV) return favs.size();
        if (cat == CAT_CUSTOM) return lib.customCount();
        return cat >= 0 && cat < CATS ? BUILTIN[cat].length : 0;
    }

    static int recipeAt(int cat, int pos, List<Integer> favs, Library lib) {
        if (cat == CAT_FAV) return favs.get(pos);
        if (cat == CAT_CUSTOM) return Library.BASE + pos;
        return BUILTIN[cat][pos];
    }

    static int positionIn(int cat, int recipe, List<Integer> favs, Library lib) {
        if (cat == CAT_FAV) return favs.indexOf(recipe);
        if (cat == CAT_CUSTOM) return lib.isCustom(recipe) ? recipe - Library.BASE : -1;
        if (cat < 0 || cat >= CATS) return -1;
        int[] arr = BUILTIN[cat];
        for (int i = 0; i < arr.length; i++) if (arr[i] == recipe) return i;
        return -1;
    }

    static int landing(int cat, List<Integer> favs, Library lib) {
        return count(cat, favs, lib) > 0 ? recipeAt(cat, 0, favs, lib) : -1;
    }

    static int nextIn(int cat, int recipe, int dir, List<Integer> favs, Library lib) {
        int n = count(cat, favs, lib);
        if (n == 0) return -1;
        int pos = positionIn(cat, recipe, favs, lib);
        if (pos < 0) return recipeAt(cat, 0, favs, lib);
        return recipeAt(cat, (pos + n + dir) % n, favs, lib);
    }

    /** Category to open on for the current recipe: stay in {@code currentCat} if it holds it, else its natural roll. */
    static int openingCategory(List<Integer> favs, int recipe, Library lib, int currentCat) {
        if (currentCat >= 0 && currentCat < CATS && positionIn(currentCat, recipe, favs, lib) >= 0) return currentCat;
        if (lib.isCustom(recipe)) return CAT_CUSTOM;
        if (recipe >= 0 && recipe < Recipes.ALL.length) return builtInCategory(Recipes.ALL[recipe]);
        return CAT_FUJI;
    }

    /** Short 1..4 character canister badge code for a recipe on the right-edge roll. */
    static String badgeCode(Recipes.Recipe r) {
        if (r == null) return "?";
        if (r.look != null) {
            switch (r.look.curve) {
                case IspProfiles.SLOG2: return "SL2";
                case IspProfiles.SLOG3: return "SL3";
                case IspProfiles.ITU709: return "709";
                case IspProfiles.HLG: return "HLG";
                case IspProfiles.CINE1: return "CN1";
                case IspProfiles.CINE2: return "CN2";
                case IspProfiles.CINE3: return "CN3";
                case IspProfiles.CINE4: return "CN4";
                default: break;
            }
        }
        String n = r.name == null ? "" : r.name;
        String lo = n.toLowerCase(Locale.US);
        if (lo.startsWith("factory")) return "ST";
        if (lo.startsWith("sony ")) {
            int sp = n.indexOf(' ', 5);
            String tok = sp > 5 ? n.substring(5, sp) : n.substring(5);
            return tok.length() <= 4 ? tok.toUpperCase(Locale.US) : tok.substring(0, 3).toUpperCase(Locale.US);
        }
        if (lo.equals("provia")) return "STD";
        if (lo.equals("velvia")) return "V";
        if (lo.equals("astia")) return "S";
        if (lo.equals("classic chrome")) return "CC";
        if (lo.equals("classic negative")) return "NC";
        if (lo.equals("nostalgic neg")) return "NN";
        if (lo.equals("reala ace")) return "RA";
        if (lo.equals("pro neg std")) return "NS";
        if (lo.equals("pro neg hi")) return "NH";
        if (lo.equals("eterna")) return "E";
        if (lo.contains("bleach bypass") && r.group == 1) return "EB";
        if (lo.equals("acros")) return "A";
        if (lo.startsWith("acros +ye")) return "AYe";
        if (lo.startsWith("acros +r")) return "AR";
        if (lo.startsWith("acros +g")) return "AG";
        if (lo.equals("sepia")) return "SEP";
        if (lo.contains("pro 400h")) return "400H";
        if (lo.contains("fortia 50")) return "F50";
        if (lo.contains("superia 400")) return "S400";
        if (lo.contains("fuji c200")) return "C200";
        if (lo.contains("natura 1600")) return "N16";
        if (lo.contains("portra 160")) return "P160";
        if (lo.contains("portra 400")) return "P400";
        if (lo.contains("portra 800")) return "P800";
        if (lo.contains("gold 200")) return "G200";
        if (lo.contains("ultramax") || lo.contains("ultra max")) return "U400";
        if (lo.contains("colorplus") || lo.contains("color plus")) return "CP2";
        if (lo.contains("ektar 100")) return "E100";
        if (lo.contains("ektachrome")) return "EKT";
        if (lo.contains("kodachrome 64")) return "K64";
        if (lo.contains("vision3 500t")) return "500T";
        if (lo.contains("vision 200t")) return "200T";
        if (lo.contains("hncs")) return "HNCS";
        if (lo.contains("tri-x 400")) return "TX4";
        if (lo.contains("tri-x 1600")) return "TX16";
        if (lo.contains("t-max")) return "TMX";
        if (lo.contains("cinestill 50")) return "50D";
        if (lo.contains("cinestill 800")) return "800T";
        if (lo.contains("hp5")) return "HP5";
        if (lo.contains("fp4")) return "FP4";
        if (lo.contains("delta 100")) return "D100";
        if (lo.contains("delta 3200")) return "D32";
        if (lo.contains("pan f")) return "PF50";
        if (lo.contains("monochrom")) return "MONO";
        if (lo.contains("hi-contrast")) return "GRHC";
        if (lo.contains("hard monotone")) return "GRHM";
        if (lo.contains("soft monotone")) return "GRSM";
        StringBuilder sb = new StringBuilder(4);
        for (int i = 0; i < n.length() && sb.length() < 4; i++) {
            char ch = n.charAt(i);
            if ((ch >= 'A' && ch <= 'Z') || (ch >= 'a' && ch <= 'z') || (ch >= '0' && ch <= '9'))
                sb.append(Character.toUpperCase(ch));
        }
        return sb.length() > 0 ? sb.toString() : "REC";
    }

    /** Film canister accent stripe color (ARGB) for quick visual recognition on the right-edge roll. */
    static int stripeColor(Recipes.Recipe r) {
        if (r == null) return 0xFFF2B85C;
        if (r.isCustom()) return 0xFFF25C2A;
        if (r.style == Recipes.MONO || r.pe == Recipes.PE_HCMONO || r.group == 11) return 0xFFB8C0CC;
        switch (r.group) {
            case 1: return 0xFF56AAB6;
            case 2: return 0xFF6EC49E;
            case 3: return 0xFFEBBA48;
            case 4: return 0xFF4AB8C4;
            case 5: return 0xFFC8964A;
            case 6: return 0xFFD23737;
            case 7: return 0xFFF0732D;
            default: return 0xFF7FA6D6;
        }
    }
}
