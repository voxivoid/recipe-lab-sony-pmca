package com.voxivoid.recipelab;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * {@link #NAME} on the card: which picture profile the camera held from which photo on. The profile lives in the image
 * processor, not in the camera's settings, so a photo's maker notes never record it; Recipe Lab Studio reads this file
 * on import and gives each photo the last line whose {@code after} photo it was taken after.
 *
 * <pre>
 * # Recipe Lab: the picture profile on after each photo ...
 * format: 1
 * 2026-11-26 14:03:27  after=100-8117 clip=0004 avchd=00002 gamma=s-log3 color-mode=s-gamut3-cine black-level=0 ... s-curve=0
 * 2026-11-26 15:10:00  after=100-8125 clip=0006 avchd=none gamma=off
 * </pre>
 *
 * {@code after} is the newest photo on the card when the line was written ({@link Dcf#newest}: folder, then file number;
 * {@code none} for an empty card): the camera numbers each later shot above it. MP4-mode movies
 * ({@code MP_ROOT/100ANV01/MAH08276.MP4}) take their numbers from the same counter, so they count as photos here and
 * Studio places them as it does photos. It is what places a photo, not the time:
 * the time {@link CardLog#now} gives is not always the one the camera writes into a photo (an A6000 set to summer time
 * logged an hour ahead of its Exif), so it is only for a person reading the file. {@code clip} is the same for movies:
 * the newest XAVC S clip ({@code PRIVATE/M4ROOT/CLIP/C0004.MP4}, numbered apart from the photos; {@code none} for none),
 * so Studio gives a clip numbered above it this line's profile. {@code avchd} is the same for AVCHD clips
 * ({@code PRIVATE/AVCHD/BDMV/STREAM/00002.MTS}, numbered apart from both). Both were added to format 1 as keys older
 * readers pass over (Studio before them reads a line's keys it knows). A clock set back (an A6000 that lost its date) makes
 * file times useless for this; the numbers never go back. A line from before {@code clip} places no clip, and a file
 * whose last line has none gets a new line, so the clips from then on are placed. {@code lut}, last on a line and added the
 * same way, is the look in the camera's 3D LUT (colour mixer, tone points, grading, .cube) as {@link LutOn} tells it:
 * {@code off}, its fingerprint ({@code lut=3f9a0c5d1e77b204}), or left out when it is not known. The rest of a line is the keys and
 * values of {@link RecipeFormatV3} (format 3 recipe files), so a newer curve or colour mode needs no change here. A line is added only when the profile changes, or the card's numbers start over (then the file starts again): on leaving the app (the stored one, or off
 * where this body cannot run one) and at power-on ({@link BootReceiver}). Each is appended and closed on its own; past
 * {@link #MAX_BYTES} the file is rewritten with its last {@link #KEEP} lines. A file in a newer format is left alone.
 *
 * <p>No android.* import may appear here (tools/test.sh).
 */
final class ProfileLog {
    private ProfileLog() {}

    static final String NAME = "PROFILES.TXT";
    static final int FORMAT = 1;
    static final int MAX_BYTES = 16 * 1024, KEEP = 100;
    static final String HEAD = "# Recipe Lab: the picture profile on after each photo and clip (after=folder-file, clip=number, avchd=number).\n"
            + "# Recipe Lab Studio reads it to know which profile a photo or clip was taken with. Written by the camera app; do\n"
            + "# not edit.\n"
            + "format: " + FORMAT + "\n";

    /** where the file is, under a card root; null without a card */
    static File file(File cardRoot) { return cardRoot == null ? null : new File(new File(cardRoot, CardLog.DIR), NAME); }

    /** the look as a line's keys: {@code gamma=off} for none */
    static String entry(IspProfiles.Look l) {
        String[][] kv = RecipeFormatV3.profileValues(l);
        StringBuilder s = new StringBuilder();
        for (String[] p : kv) s.append(s.length() == 0 ? "" : " ").append(p[0]).append('=').append(p[1]);
        return s.toString();
    }

    /** {@link #entry(IspProfiles.Look)}, then {@code lut=}; without it when null */
    static String entry(IspProfiles.Look l, String lut) { return entry(l) + (lut == null ? "" : " lut=" + lut); }

    /** a photo's {@link Dcf#numbers} as a line's {@code after}: {@code 100-8117}; {@code none} for no photo */
    static String after(int[] n) { return n == null ? "none" : String.format(Locale.US, "%03d-%04d", n[0], n[1]); }

    /** a clip's number as a line's {@code clip}: {@code 0004}; {@code none} for no clip (a negative number) */
    static String clip(int n) { return n < 0 ? "none" : String.format(Locale.US, "%04d", n); }

    /** an AVCHD clip's number as a line's {@code avchd}: {@code 00002}; {@code none} for no clip (a negative number) */
    static String avchd(int n) { return n < 0 ? "none" : String.format(Locale.US, "%05d", n); }

    /** {@code when}, two spaces, {@code after=}, the entry; a line without {@code clip}, as builds before it wrote */
    static String line(String when, String after, IspProfiles.Look l) { return line(when, after, null, null, l); }

    /** {@code when}, two spaces, {@code after=}, {@code clip=} (left out when null), the entry: a line without {@code avchd} */
    static String line(String when, String after, String clip, IspProfiles.Look l) { return line(when, after, clip, null, l); }

    /** {@code when}, two spaces, {@code after=}, {@code clip=} and {@code avchd=} (each left out when null), the entry: a line without {@code lut} */
    static String line(String when, String after, String clip, String avchd, IspProfiles.Look l) { return line(when, after, clip, avchd, l, null); }

    /** the same with {@code lut=} at its end ({@link LutOn}; left out when null, not known) */
    static String line(String when, String after, String clip, String avchd, IspProfiles.Look l, String lut) {
        return when + "  after=" + after + (clip == null ? "" : " clip=" + clip) + (avchd == null ? "" : " avchd=" + avchd)
                + " " + entry(l, lut) + "\n";
    }

    /** the number of the newest clip in {@code PRIVATE/M4ROOT/CLIP} under a card root ({@code C0004.MP4}: 4); -1 for none */
    static int newestClip(File cardRoot) {
        String[] names = cardRoot == null ? null : new File(cardRoot, CLIPS).list();
        int best = -1;
        if (names == null) return best;
        for (String n : names) {
            if (n.length() != 9 || (n.charAt(0) != 'C' && n.charAt(0) != 'c') || !n.substring(5).equalsIgnoreCase(".MP4")) continue;
            String d = n.substring(1, 5);
            if (d.matches("[0-9]{4}")) best = Math.max(best, Integer.parseInt(d));
        }
        return best;
    }

    /** where the camera files its XAVC S clips, from the card's root */
    static final String CLIPS = "PRIVATE/M4ROOT/CLIP";

    /** the number of the newest AVCHD clip in {@link #STREAMS} under a card root ({@code 00002.MTS}: 2); -1 for none */
    static int newestAvchd(File cardRoot) {
        String[] names = cardRoot == null ? null : new File(cardRoot, STREAMS).list();
        int best = -1;
        if (names == null) return best;
        for (String n : names) {
            if (n.length() != 9 || !n.substring(5).equalsIgnoreCase(".MTS")) continue;
            String d = n.substring(0, 5);
            if (d.matches("[0-9]{5}")) best = Math.max(best, Integer.parseInt(d));
        }
        return best;
    }

    /** where the camera files its AVCHD clips, from the card's root */
    static final String STREAMS = "PRIVATE/AVCHD/BDMV/STREAM";

    /** where the camera files its MP4-mode movies, from the card's root: DCF folders, numbered with the photos */
    static final String MOVIES = "MP_ROOT";

    /** the newest photo or MP4-mode movie on the card ({@link Dcf#numbers}); null for none */
    static int[] newest(File cardRoot) {
        int[] photo = Dcf.newest(new File(cardRoot, "DCIM")), movie = Dcf.newest(new File(cardRoot, MOVIES));
        if (photo == null) return movie;
        return movie != null && Dcf.compare(movie, photo) > 0 ? movie : photo;
    }

    /** the file's format, 0 when it has no format line */
    static int format(String text) {
        for (String l : text.split("\n")) {
            if (!l.startsWith("format:")) continue;
            try { return Integer.parseInt(l.substring("format:".length()).trim()); } catch (NumberFormatException e) { return -1; }
        }
        return 0;
    }

    /** the time-stamped lines, in order */
    static List<String> entries(String text) {
        List<String> out = new ArrayList<String>();
        if (text == null) return out;
        for (String l : text.split("\n")) if (l.length() > 21 && Character.isDigit(l.charAt(0))) out.add(l);
        return out;
    }

    /**
     * the profile of the last line, and its {@code lut}, without its time, {@code after}, {@code clip} and {@code avchd}; null for none, or a
     * last line without {@code after} (from a build before it: Studio cannot place it, so it covers no photo and a new
     * line is due)
     */
    static String last(String text) {
        List<String> e = entries(text);
        if (e.isEmpty()) return null;
        String rest = e.get(e.size() - 1).substring(21);
        if (!rest.startsWith("after=")) return null;
        int sp = rest.indexOf(' ');
        if (sp < 0) return "";
        rest = rest.substring(sp + 1);
        for (String key : new String[] { "clip=", "avchd=" }) {
            if (!rest.startsWith(key)) continue;
            sp = rest.indexOf(' ');
            if (sp < 0) return "";
            rest = rest.substring(sp + 1);
        }
        return rest;
    }

    /** the last line's {@code avchd} ({@code 00002}, {@code none}); null without a last line that has one */
    static String lastAvchd(String text) {
        List<String> e = entries(text);
        if (e.isEmpty()) return null;
        java.util.regex.Matcher m = AVCHD.matcher(e.get(e.size() - 1).substring(21));
        return m.lookingAt() ? m.group(1) : null;
    }

    private static final java.util.regex.Pattern AVCHD = java.util.regex.Pattern.compile(
            "after=(?:none|[0-9]{3}-[0-9]{4}) clip=(?:none|[0-9]{4}) avchd=(none|[0-9]{5})(?: |$)");

    /** the last line's {@code clip} ({@code 0004}, {@code none}); null without a last line that has one */
    static String lastClip(String text) {
        List<String> e = entries(text);
        if (e.isEmpty()) return null;
        java.util.regex.Matcher m = CLIP.matcher(e.get(e.size() - 1).substring(21));
        return m.lookingAt() ? m.group(1) : null;
    }

    private static final java.util.regex.Pattern CLIP =
            java.util.regex.Pattern.compile("after=(?:none|[0-9]{3}-[0-9]{4}) clip=(none|[0-9]{4})(?: |$)");

    /** the last line's {@code after} ({@code 100-8117}, {@code none}); null without a last line that has one */
    static String lastAfter(String text) {
        List<String> e = entries(text);
        if (e.isEmpty()) return null;
        java.util.regex.Matcher m = AFTER.matcher(e.get(e.size() - 1).substring(21));
        return m.lookingAt() ? m.group(1) : null;
    }

    /** {@link #after}'s form: fixed width, so two compare as strings in the camera's order */
    private static final java.util.regex.Pattern AFTER = java.util.regex.Pattern.compile("after=(none|[0-9]{3}-[0-9]{4})(?: |$)");

    /**
     * What to do to a file holding {@code old} (null: none yet) so its last line is {@code l} after photo {@code after}
     * (at {@code when}): null when nothing needs writing (the last line already has this profile, so it covers what
     * comes next, or a file from a newer app); else {@code [mode, text]}, mode "a" to append text, "w" to replace the
     * file with it. A photo numbered below the last line's (the card's numbers started over: File Number Reset, its
     * photos deleted) starts the file again, even for the same profile: the old lines would claim the new photos.
     */
    static String[] update(String old, String when, String after, IspProfiles.Look l) { return update(old, when, after, null, null, l); }

    /** {@link #update(String, String, String, String, String, IspProfiles.Look)} without the AVCHD clips */
    static String[] update(String old, String when, String after, String clip, IspProfiles.Look l) { return update(old, when, after, clip, null, l); }

    /**
     * {@link #update(String, String, String, IspProfiles.Look)} with the newest XAVC S clip {@code clip} and AVCHD clip
     * {@code avchd} (each null: not known, a line without it). Clips that start over (numbered below the last line's) or
     * a last line without the key get a new line even for the same profile: Studio places a clip only by a line with
     * its number below it.
     */
    static String[] update(String old, String when, String after, String clip, String avchd, IspProfiles.Look l) { return update(old, when, after, clip, avchd, l, null); }

    /**
     * The same with the 3D LUT's look {@code lut}. Any difference from the last line's is a new line, to or from not
     * known too: the last line would go on claiming its look for the photos to come.
     */
    static String[] update(String old, String when, String after, String clip, String avchd, IspProfiles.Look l, String lut) {
        String line = line(when, after, clip, avchd, l, lut);
        if (old == null || old.isEmpty()) return new String[] { "w", HEAD + line };
        int f = format(old);
        if (f != FORMAT) return f > FORMAT || f < 0 ? null : new String[] { "w", HEAD + line };   // no format line: not ours
        String was = lastAfter(old);
        if (was != null && !was.equals("none") && (after.equals("none") || after.compareTo(was) < 0)) {
            return new String[] { "w", HEAD + line };   // the numbers started over: the lines before would misplace photos
        }
        String wasClip = lastClip(old);
        boolean clipDue = due(clip, wasClip) || due(avchd, lastAvchd(old));
        if (!clipDue && entry(l, lut).equals(last(old))) return null;
        if (old.length() + line.length() <= MAX_BYTES) return new String[] { "a", old.endsWith("\n") ? line : "\n" + line };
        List<String> e = entries(old);
        StringBuilder s = new StringBuilder(HEAD);
        for (String k : e.subList(Math.max(0, e.size() - (KEEP - 1)), e.size())) s.append(k).append('\n');
        return new String[] { "w", s.append(line).toString() };
    }

    /** whether a clip number {@code now} needs a new line after a last line that said {@code was} (null: did not say) */
    private static boolean due(String now, String was) {
        return now != null && (was == null || (!was.equals("none") && (now.equals("none") || now.compareTo(was) < 0)));
    }

    static void record(File cardRoot, IspProfiles.Look l) { record(cardRoot, l, null); }

    /** brings the card's file to {@code l} and {@code lut} for the photos after the newest one now; best-effort, never throws */
    static void record(File cardRoot, IspProfiles.Look l, String lut) {
        try {
            if (cardRoot == null) return;
            record(cardRoot, CardLog.now(), after(newest(cardRoot)), clip(newestClip(cardRoot)), avchd(newestAvchd(cardRoot)), l, lut);
        } catch (Throwable ignored) {}
    }

    static void record(File cardRoot, String when, String after, IspProfiles.Look l) { record(cardRoot, when, after, null, null, l, null); }

    static void record(File cardRoot, String when, String after, String clip, String avchd, IspProfiles.Look l, String lut) {
        try {
            File f = file(cardRoot);
            if (f == null) return;
            String[] u = update(read(f), when, after, clip, avchd, l, lut);
            if (u == null) return;
            f.getParentFile().mkdirs();
            FileOutputStream o = new FileOutputStream(f, u[0].equals("a"));
            try { o.write(u[1].getBytes("UTF-8")); } finally { o.close(); }
        } catch (Throwable ignored) {}
    }

    private static String read(File f) throws IOException {
        if (!f.exists()) return null;
        byte[] b = new byte[(int) Math.min(f.length(), 4L * MAX_BYTES)];
        FileInputStream in = new FileInputStream(f);
        try {
            int n = 0, r;
            while (n < b.length && (r = in.read(b, n, b.length - n)) > 0) n += r;
            return new String(b, 0, n, "UTF-8");
        } finally { in.close(); }
    }
}
