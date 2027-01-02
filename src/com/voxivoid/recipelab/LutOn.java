package com.voxivoid.recipelab;

import java.util.Arrays;

/**
 * Which look the camera's 3D LUT holds, for {@link ProfileLog}: nothing in a photo says it, and the camera keeps the table
 * in its own memory while LUT/look.txt is on a card that may have been swapped. An answer is {@link #OFF} (the camera's
 * own table), a look's {@link #fingerprint}, or null when it cannot be told: a photo is then not named, never misnamed.
 *
 * Two things can tell. What the helper confirmed since the camera last started ({@link #after}), kept in the app's
 * preferences with that start's id. Without that, the camera's own saved copy of the table ({@link #UNIT}), read with no
 * root, compared with the look on the card ({@link #now}).
 *
 * Camera-free (tools/test.sh): no android.* import may appear here.
 */
final class LutOn {
    private LutOn() {}

    static final String OFF = "off";
    /** written but not confirmed: what the camera holds is not known */
    static final String UNSURE = "?";
    /** the preferences file and key of what was last confirmed */
    static final String PREFS = "lut", KEY = "on";
    /** the Backup unit the camera saves the table to at power-off and loads it from: {@link LutModel#BYTES} bytes, then padding */
    static final int UNIT = 0x00030004;

    /**
     * A look in 16 hex digits, the same on the camera and in Recipe Lab Studio (Recipe.lutFingerprint): the start of the
     * SHA-256 of its values. The cube goes in as a share link holds it, so a recipe that came by QR code and the same one
     * that was synced are one look; its name is left out. Changing this text would orphan every photo already logged.
     */
    static String fingerprint(LutLook l) {
        if (l.neutral()) return OFF;
        String s = "mix=" + LutMix.text(l.mix()) + ";grade=" + LutMix.text(l.grade())
                + ";cube=" + (l.cube == null ? "none" : l.strength + ":" + LutLook.base64(RecipeShareV3.rounded(l.cube.table())));
        try {
            byte[] h = java.security.MessageDigest.getInstance("SHA-256").digest(s.getBytes("US-ASCII"));
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < 8; i++) out.append(Character.forDigit(h[i] >> 4 & 15, 16)).append(Character.forDigit(h[i] & 15, 16));
            return out.toString();
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    /**
     * What is known once the helper answered {@code log} to a write of {@code want}, {@code before} being what was known
     * until then. NOTRIGGER is unsure: the table is written, but the camera has not taken it into its pictures yet.
     */
    static String after(String log, LutLook want, String before) {
        if (IspProfiles.result(log) == IspProfiles.R_OK) return fingerprint(want);
        String line = IspProfiles.resultLine(log);
        return line != null && line.startsWith("LUT REFUSE") ? before : UNSURE;   // refused before anything was written
    }

    /** a confirmed value as the preferences keep it: with the boot it was confirmed in */
    static String kept(String boot, String on) { return boot + " " + on; }

    /** the kept value, null when it is from another boot: a battery pull brings older preferences back, and an older table */
    static String confirmed(String kept, String boot) {
        return kept == null || boot.length() == 0 || !kept.startsWith(boot + " ") ? null : kept.substring(boot.length() + 1);
    }

    /**
     * What the camera holds now. {@code confirmed}: what was in this boot, null for nothing. {@code unit}: the camera's saved
     * copy, null when it could not be read. {@code file}: LUT/look.txt, null for none; never trusted alone, as it outlives
     * a battery pull that took the look from the camera.
     */
    static String now(String confirmed, byte[] unit, String file) {
        if (confirmed != null) return confirmed.equals(UNSURE) ? null : confirmed;
        if (unit == null) return null;
        LutLook l = LutLook.fromFile(file);
        if (l != null && holds(unit, l)) return fingerprint(l);
        return holds(unit, LutLook.NONE) ? OFF : null;           // another card's look, a test's, or a body with its own table
    }

    /** whether {@code unit} is the camera's table with {@code l} added, as the helper's lutmix writes it */
    static boolean holds(byte[] unit, LutLook l) {
        return Arrays.equals(Arrays.copyOf(unit, LutModel.BYTES), table(l));
    }

    /** the table lutmix writes for {@code l} */
    static byte[] table(LutLook l) {
        byte[] t = LutLook.unBase64(STOCK), d = l.delta();
        for (int i = 0; i < t.length; i++) t[i] = (byte) Math.max(LutModel.LO, Math.min(LutModel.HI, t[i] + d[i]));
        return t;
    }

    /** the table every ILCE body ships: LUT_ILCE of jni/rlisp/lutstock.h ({@code LutOnTest} compares them) */
    private static final String STOCK =
            "AAAAAAAAAAEQAAAAAAAAAAcSAAAAAAAAAAADAAAAAAAAAAAGAQAAAAAAAAAIAQAAAAAAAAAKAQEAAAAAAAALAwIAAAAAAAIKBgP+/v7+/gQK"
          + "AAAAAAAAAAEQAAAAAAAAAAcSAAAAAAAAAAADAAAAAAAAAAAGAQAAAAAAAAAIAQAAAAAAAAAKAQEAAAAAAAALAwIAAAAAAAIKBgP+/v7+/gQK"
          + "AAAAAAAAAAADAAAAAAAAAAD4AAAAAAAAAAD3AAAAAAAAAAD3AAAAAAAAAAD3AAAAAAAAAAD3AAAAAAAAAAD4AQAAAAAAAAD6/vr39fX19fX1"
          + "AAAAAAAAAAD1AAAAAAAAAPzjAAAAAAAAAPXeAAAAAAAAAPTeAAAAAAAAAPTeAAAAAAAAAPXfAAAAAAAAAPjj/vz59fT09PTs+PLt6unp6ejp"
          + "AAAAAAAAAP/tAAAAAAAAAPPTAAAAAAAA+d/KAAAAAAD97NzKAAAAAAD47NzK/wAA/vv78d7L//779vPz8+nT/Pjx7Onp6enh9Ozl4d/f39/g"
          + "AAAAAAAAAAEKAAAAAAAAAAUNAAAAAAAAAAADAQEBAQEBAQEDAAAAAAAAAAAAAAAAAAAAAAD8/wAAAAAAAAD5/v8AAAAAAP75/Pz9/fz8/Pn1"
          + "AAAAAAAAAAEKAAAAAAAAAAUNAAAAAAAAAAADAQEBAQEBAQEDAAAAAAAAAAAAAAAAAAAAAAD8/wAAAAAAAAD5/v8AAAAAAP75/Pz9/fz8/Pn1"
          + "AAAAAAAAAAAHAAAAAAAAAAAHAAAAAAAAAAAHAQEBAQEBAQEFAAAAAAAAAAAAAAAAAAAAAAD8AAAAAAAAAAD6AAAAAAAAAAD7/fr49/b29vb2"
          + "AAAAAAAAAAAJAAAAAAAAAAMUAAAAAAAAAAcTAQEBAQEBAQUMAAAAAAAAAAAAAAAAAAAAAPz1AAAAAAAAAPvx//37+fj4+Pjz+/fz8fDw8PDw"
          + "AAAAAAAAAAIPAAAAAAAAAQwlAAAAAAABCRskAQEBAQEGEBIUAAAAAAAAAAAA/////fn59fDt//779vPz8+7k/fr08O7u7u7p+PLt6ujo6Ojo"
          + "AAAAAQAAAP/2AAAAAQAAAPvyAAAAAQAAAAD9AAAAAQAAAAD7AQAAAQAAAAD5AQAAAQAAAAD4AQEAAQAAAAD3AgIAAQAAAP74BQQDAgD+/fr1"
          + "AAAAAQAAAP/2AAAAAQAAAPvyAAAAAQAAAAD9AAAAAQAAAAD7AQAAAQAAAAD5AQAAAQAAAAD4AQEAAQAAAAD3AgIAAQAAAP74BQQDAgD+/fr1"
          + "AAAAAQAAAAD5AAAAAQAAAAD4AAAAAQAAAAD3AAAAAQAAAAD3AAAAAQAAAAD3AAAAAQAAAAD3AAAAAQAAAAD5AQAAAQAAAAD6BAUGBQD7+ff2"
          + "AAAAAQAAAAD3AAAAAQAAAP3qAAAAAQAAAPjlAAAAAQAAAPflAAAAAQAAAPflAAAAAQAAAPjlAAAAAQAAAPrqAQMFBAD8+fjxBgkKBwD59fLw"
          + "AAAAAQAAAP/xAAAAAQAA//TVAAAAAQAA993JAAAAAQD75djJAQEBAQDx5djJAQECAwD57dzKAgIFBwD48+rVBAcKCAD38e7mCA0OCgD28Ovo";
}
