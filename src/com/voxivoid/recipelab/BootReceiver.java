package com.voxivoid.recipelab;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Environment;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;

/**
 * Applies the stored picture profile at boot, so it survives a power cycle. ScalarA's
 * {@code DAConnectionManagerService} sends its own boot-completed event to receivers that register for it, in place of
 * Android's standard {@code BOOT_COMPLETED}. The app keeps the profile as a {@code look.txt} tag on the SD card
 * ({@link #dir}): SharedPreferences live on a ramdisk and are lost at power-off.
 *
 * <p>The receiver starts {@link IspProfiles#bootCommand}: apply, then reapply every 2 s for about 2 minutes, which
 * catches the camera's ISP init rewriting gamma 30–60 s after boot. The same loop runs when the app is left
 * ({@link #startLoop}). While it runs the OSAL shell is busy, so opening the app drops an {@code app} file that ends it.
 *
 * <p>ScalarA sends the event again each time the app opens, after {@code onResume}; {@link #appOpened} marks that, so
 * the receiver does not start a second loop (which would delete the {@code app} file and hold the shell).
 */
public class BootReceiver extends BroadcastReceiver {

    private static volatile boolean appSeen;

    /** the profile directory on the SD card: persistent across boots, readable without SharedPreferences */
    static File dir() {
        File root = Environment.getExternalStorageDirectory();
        return root == null ? null : new File(new File(root, CardLog.DIR), "ISP");
    }

    /** the app is in front: no loop from the receiver in this process, and a running one ends at its next check */
    static void appOpened() {
        appSeen = true;
        File d = dir();
        if (d == null) return;
        try { d.mkdirs(); new FileOutputStream(new File(d, "app")).close(); } catch (Throwable ignored) {}
    }

    @Override
    public void onReceive(Context c, Intent i) {
        File dir = dir();
        if (dir == null) return;
        if (appSeen) { logBoot(dir, "app open, skipping"); return; }
        appSeen = true;
        try {
            String lookText = readSmall(new File(dir, "look.txt"));
            if (lookText == null) { logBoot(dir, "no look.txt"); profile(c, dir, null); return; }
            if (Params.retiredLook(lookText.trim())) { new File(dir, "look.txt").delete(); logBoot(dir, "retired profile, removed"); profile(c, dir, null); return; }
            String model = KeyProbe.prop("model.name"), fw = KeyProbe.firmware();
            if (!IspBodies.bootAllowed(model, fw)) { logBoot(dir, "not on this body: " + IspBodies.bodyFile(model, fw).trim().replace('\n', ' ')); profile(c, dir, null); return; }
            IspProfiles.Look look = Params.lookFrom(lookText.trim());
            if (look == null) { logBoot(dir, "look parse failed: " + lookText.trim()); profile(c, dir, null); return; }
            boolean sent = startLoop(c, look);
            logBoot(dir, sent ? "sent: " + look : "not sent: " + look);
            profile(c, dir, sent ? look : null);
        } catch (Throwable t) {
            logBoot(dir, "onReceive crashed: " + t);
        }
    }

    /** writes {@code look} for the helper and starts the keep-alive loop; false when it could not, or not on this body */
    static boolean startLoop(Context c, IspProfiles.Look look) {
        File dir = dir();
        if (dir == null) return false;
        String model = KeyProbe.prop("model.name"), fw = KeyProbe.firmware();
        if (!IspBodies.bootAllowed(model, fw)) return false;
        try {
            String cmd = IspProfiles.bootCommand(c.getApplicationInfo().nativeLibraryDir + "/librlisp.so", dir.getPath());
            if (cmd == null) return false;
            dir.mkdirs();
            FileOutputStream bo = new FileOutputStream(new File(dir, "body"));
            try { bo.write(IspBodies.bodyFile(model, fw).getBytes("US-ASCII")); } finally { bo.close(); }
            FileOutputStream o = new FileOutputStream(new File(dir, "profile.bin"));
            try { o.write(IspProfiles.encode(look)); } finally { o.close(); }
            new File(dir, "stop").delete();
            new File(dir, "app").delete();
            new File(dir, "log").delete();
            NativeShell.exec(cmd);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** what photos taken from power-on get, for Recipe Lab Studio ({@link ProfileLog}) */
    private static void profile(Context c, File dir, IspProfiles.Look l) {
        String lut = lut(c, true);
        logBoot(dir, "lut on: " + (lut == null ? "not known" : lut));
        ProfileLog.record(Environment.getExternalStorageDirectory(), l, lut);
    }

    /** the look in the camera's 3D LUT ({@link LutOn#now}); null when it cannot be told, never throws */
    static String lut(Context c, boolean poweredOn) {
        try {
            File d = new File(dir().getParentFile(), "LUT");
            byte[] unit = null;
            try { unit = NativeBackup.read(LutOn.UNIT); } catch (Throwable t) {}
            SharedPreferences on = c.getSharedPreferences(LutOn.PREFS, Context.MODE_PRIVATE);
            String confirmed = on.getString(LutOn.KEY, null);
            if (poweredOn && unit != null && LutOn.UNSURE.equals(confirmed)) on.edit().remove(LutOn.KEY).commit();   // the saved copy tells from here on
            boolean test = new File(d, LUT_TEST_MARK).exists() || new File(d, LutChart.MARK).exists();
            return LutOn.now(confirmed, poweredOn, unit, readSmall(new File(d, LutLook.FILE)), test);
        } catch (Throwable t) { return null; }
    }

    /** in the LUT folder while the mixer test's photo mix may be in the camera */
    static final String LUT_TEST_MARK = "testmix";

    /** one line to boot.log in the profile dir, and to LOG.TXT on the card */
    private static void logBoot(File dir, String msg) {
        String line = CardLog.line("BOOT", msg);
        try {
            FileOutputStream o = new FileOutputStream(new File(dir, "boot.log"), true);
            try { o.write(line.getBytes()); } finally { o.close(); }
        } catch (Throwable t) {}
        try { CardLog.append(CardLog.dir(Environment.getExternalStorageDirectory()), CardLog.LOG, line); } catch (Throwable t) {}
    }

    private static String readSmall(File f) {
        if (!f.exists()) return null;
        try {
            byte[] b = new byte[(int) Math.min(f.length(), CustomRecipes.MAX_BYTES)];   // a look.txt with a cube is over 2 KB
            FileInputStream in = new FileInputStream(f);
            try { int n = in.read(b); return n > 0 ? new String(b, 0, n, "UTF-8") : null; }
            finally { in.close(); }
        } catch (Throwable t) { return null; }
    }
}
