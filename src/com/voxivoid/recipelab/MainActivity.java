package com.voxivoid.recipelab;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.hardware.Camera;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.voxivoid.recipelab.transfer.ArwPreview;
import com.voxivoid.recipelab.transfer.Logger;
import com.voxivoid.recipelab.transfer.TransferMode;

import java.io.BufferedReader;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import io.nayuki.qrcodegen.QrCode;
import static com.voxivoid.recipelab.Keys.*;
import static com.voxivoid.recipelab.Params.*;

/**
 * Recipe Lab — film recipes with LIVE PREVIEW, then persistent write (photo + video, survives power-cycle).
 *
 * Preview = runtime camera parameters. ENTER picks the recipe: writes its bytes + sync → power-cycle applies it everywhere.
 *
 * Keys (issue #18 — every function on keys every body has; Fn is a shortcut where it exists, see {@link Keys}):
 *       wheel / dial / LEFT / RIGHT recipe, tab or value · UP / DOWN line · ENTER pick · hold ENTER favorite
 *       TRASH overlay: full → pill → hidden · hold TRASH reset (asks first) · hold MENU app menu (browse, panel,
 *       transfer to phone, language, reset, about, developer) · SHUTTER photo · MENU exit · Fn brand browser
 *       hold MENU on a custom recipe in the brand list: its options (rename, delete); a short MENU still closes the list
 *
 * Custom recipes ({@link CustomRecipes}) live on the memory card; {@link Library} gives them indexes after the table's.
 * Finishing an edit of a built-in recipe offers to keep it as a new custom recipe; an edit of a custom one is saved in
 * place. Names are typed on the name editor ({@link NameEntry}, {@link KeyboardView}).
 *
 * Transfer to phone (app menu) serves the memory card over Wi-Fi for Recipe Lab Studio on a phone: a page of the menu
 * drives {@link TransferMode}, which stops when the page or the app is left.
 *
 * This class holds the state and talks to the camera, the store and the views. What a value means, how the store
 * encodes it, what the preview sets and where a key press lands is decided in {@link Params}, {@link Keys} and
 * {@link DevTools}, which have no Android in them and are covered by tools/test.sh. Every word on screen comes from
 * {@link Lang}, in the language the app menu picked; this class only applies it and its font ({@link UiFont}).
 */
public class MainActivity extends Activity implements SurfaceHolder.Callback {
    private static final int ACCENT = 0xFFF2B85C, INK = 0xFF1A1208, WHITE = 0xFFFFFFFF, DIM = 0x99FFFFFF;

    private View panel;
    private PickerView picker;
    private boolean swallowMenuUp = false;
    private TextView name, nameOriginal, badge, editedBadge, tag, count, meta, mini, toast;
    private StarView fav;
    private PromptView prompt;
    private int promptSel = 0, promptKind = P_QUALITY; private boolean promptOpen = false;
    /**
     * the questions the prompt asks: quality change, reset, discard a recipe's edits, a custom recipe's options, delete it
     */
    private static final int P_QUALITY = 0, P_RESET = 1, P_DISCARD = 2, P_OPTIONS = 3, P_DELETE = 4, P_PP = 5, P_ADD = 6, P_LUT = 7, P_CHART = 8, P_SELF = 9;
    private Runnable afterDiscard;                               // what the discard question goes on to do when answered Discard
    // the name editor, and what its OK does: keep a recipe's edits as a copy and store it, keep the camera's settings, rename
    private KeyboardView keyboard;
    private NameEntry nameEntry;
    private boolean nameOpen = false;
    private int nameFor = NAME_COPY;
    private static final int NAME_COPY = 0, NAME_NEW = 1, NAME_RENAME = 2;
    // custom recipes: the card's folder (null without a card), the files a load skipped, and whether they were reported
    private final Library library = new Library();
    private File cardDir;
    private List<String> skipped = new ArrayList<String>();
    private boolean skippedShown = false;
    /** the body keeps contrast, saturation and sharpness per style, in slots of their own (issue #174) */
    private final boolean perStyle = Params.perStyleAdjust(KeyProbe.prop("model.name"));
    private SharedPreferences prefs;
    private MenuView menu;
    private boolean menuOpen = false;
    // recipe QR codes: a custom recipe's (Share) or the scanner (Read Recipe QR Code), full screen while qrOpen
    private QrView qr;
    private boolean qrOpen = false, scanning = false;           // scanning: the scanner, not a recipe's code
    private boolean scanShutter = false;                       // no live view frames came: the shutter reads a photo instead
    private volatile boolean scanBusy = false;                 // a frame or a photo is being read; others are dropped meanwhile
    private int scanFrames = 0;                                // frames the live view handed in since the scanner opened
    private long notRecipeAt = 0;                              // when "not a recipe" was last said
    private int scanPolls = 0;
    private long scanShotAt;                                   // when the shutter went, for the log's timings
    private static final int SCAN_POLL_MS = 200, SCAN_POLLS = 100;   // looked for every 200 ms, for 20 s
    private java.util.Set<String> scanBefore;                  // the pictures on the card before the shutter: the new one is not among them
    private File scanPhoto; private long scanPhotoLength = -1; // the new picture, and its size when last looked at (still being written?)
    private Recipes.Recipe scanFound;                          // the recipe read, while the prompt asks to add it
    private String scanName;                                   // the name it would be added under
    // Share: the card screen (shape, Save image, Show QR code), the code full screen, and the save to playback
    private boolean shareCard = false, shareQr = false, saving = false, resumed = false;
    private int shareRow = SHARE_SAVE, cardShape = RecipeCardLayout.PORTRAIT;
    private static final int SHARE_SHAPE = 0, SHARE_SAVE = 1, SHARE_QR = 2, SHARE_ROWS = 3;
    private Recipes.Recipe shareRecipe;
    private boolean[] shareModules;
    private int shareSize;
    private final CardPainter cardPainter = new CardPainter();      // the screen's; a save draws with its own
    private final Runnable scanNoFrames = new Runnable() { public void run() { scanFallBack(); } };
    private final Runnable scanPollPhoto = new Runnable() { public void run() { scanFindPhoto(); } };
    private int menuLevel = DevTools.LEVEL_APP, menuPage = PAGE_ROWS;   // which menu, and whether it shows rows or a read-only page
    private int menuSel = 0, settleIdx = DevTools.SETTLE_DEFAULT;   // menu: highlighted row · developer menu: chosen settle delay
    private int langSel = 0;                                        // the language page: highlighted place in Lang.CHOICES
    private int langChoice = Lang.AUTO;                         // the Language row: Lang.AUTO or a language
    // the picture profile (IspProfiles): the staged rows' look goes to the image processor through the root helper
    private boolean ispClear;                                   // a retired profile was saved: the helper must run "off" once
    private IspProfiles.Look ispStored;                         // the look of the recipe last stored: the profile rows' "cur", applied again on every start
    private IspProfiles.Look ispLive;                           // what the image processor holds, as far as the app knows
    private boolean ispKnown, ispRunning, ispQueued;            // ispLive is known · the helper is running · the rows changed meanwhile
    private boolean ispFailed;                                  // the last run of the helper did not do what it was asked
    private IspProfiles.Look ispRunningLook;                    // the look the running helper applies
    private int ispPolls, ispResends;
    private String ispCmd;                                      // the running helper's command line, sent again when the shell dropped it
    private final Runnable ispApplySoon = new Runnable() { public void run() { ispSync(true); } };
    /** the live look a moment after the wheel stops: a spin sends the camera only the recipe it stopped on */
    private final Runnable previewSoon = new Runnable() { public void run() { applyPreview(); render(); } };
    private static final int PREVIEW_SETTLE_MS = 150;
    private boolean previewPending;                            // previewSoon posted and not yet run
    // the colour mixer (LutMix): the staged rows go to the camera's 3D LUT through the root helper, a moment after the last step
    private LutLook lutLive;                                    // what the LUT holds, as far as the app knows; null: untouched
    private LutLook lutStored;                                  // the look last written (LUT/look.txt): what leaving the app puts back
    private boolean lutFileNewer;                               // look.txt is a newer app's: never written over
    private boolean lutRunning, lutQueued, lutForce;                     // the helper is running · the rows changed meanwhile
    private LutLook lutRunningLook, lutBefore;                  // the look the running helper applies · what the LUT held before it
    private int lutPolls, lutResends;
    private String lutCmd;                                      // the running helper's command line, sent again when the shell dropped it
    private static final int LUT_SETTLE_MS = 300;
    private final Runnable lutApplySoon = new Runnable() { public void run() { lutSync(true); } };
    /** the colour mixer test (developer menu) while it runs, else null; the mixer's own syncing waits for it */
    private LutTest lutTest;
    private boolean lutTestBusy, lutTestReported;
    private int lutTestPolls, lutTestResends;
    private String lutTestCmd;
    private final Runnable lutTestPoll = new Runnable() { public void run() { lutTestCheck(); } };
    private final Runnable lutTestRetry = new Runnable() { public void run() { lutTestRun(); } };
    private final Runnable lutPoll = new Runnable() { public void run() { lutCheck(); } };
    /** the colour chart shots (developer menu) while they run, else null: they own the LUT meanwhile */
    private LutChart chart;
    /** a test table that may still be in the camera, there from before the first load until a lutmix has answered OK */
    private final LutChart.Leftover chartLeft = new LutChart.Leftover();
    private boolean chartBusy;                                  // its helper command is running
    private int chartPolls, chartResends, chartPhotoPolls;
    private String chartCmd, chartMsg;                          // the running command · the run's last word, said once the colours are back
    private int[] chartEdit; private LutLook.Cube chartCube;    // the staged look the run covers, back when it ends
    private java.util.Set<String> chartBefore; private long chartPhotoLength;
    private String chartFlat;                                   // the camera's parameters at the last shot, for the list
    private final Runnable chartNext = new Runnable() { public void run() { chartStep(); } };
    private final Runnable chartPoll = new Runnable() { public void run() { chartCheck(); } };
    private final Runnable chartFire = new Runnable() { public void run() { chartShoot(); } };
    private final Runnable chartPhoto = new Runnable() { public void run() { chartFindPhoto(); } };
    private final Runnable chartUndo = new Runnable() { public void run() { if (chartLeft.there && chart == null) { resumePreview(); lutForce = true; lutSync(true); } } };
    // the tabs of the recipe's settings; the page keeps its place while the app is open. Only its tabs show in the panel, all of it in pageView
    private final EditPage page = new EditPage();
    private EditPageView pageView, tabsView;
    private boolean lutUnseen;                                  // the last change did not reach live view (LUT NOTRIGGER): Mixer and Grading say so
    // the live-preview parameters last given to this camera object: a step that leaves them as they are (a profile value)
    // costs no camera round trip. Null after the camera is opened again or the store is written
    private Map<String, String> previewSent;
    private final Runnable ispPoll = new Runnable() { public void run() { ispCheck(); } };
    private String ispModel, ispFw;                             // this camera, as IspBodies and the helper's body file know it
    private int probePolls, probeResends;
    private String probeCmd;
    private final Runnable probePoll = new Runnable() { public void run() { probeCheck(); } };
    private static final int PAGE_ROWS = 0, PAGE_ABOUT = 1, PAGE_TRANSFER = 2, PAGE_LANGUAGE = 3;
    private TransferMode transfer;                              // Transfer to phone, while its page is open (null otherwise)
    private boolean transferSync;                               // the page was opened as Sync recipes: same link, its own words
    private Keys.Caps caps = Keys.Caps.UNKNOWN;                 // the shortcut keys this body reports (KeyProbe)
    private HintBar hints;
    private SponsorLine sponsor;
    private final Handler handler = new Handler();
    private final Runnable hideToast = new Runnable() { public void run() { toast.setVisibility(View.GONE); } };
    // press / hold of the three keys that have both: centre (pick / favorite), MENU (exit / app menu), trash (hide / factory)
    private final Keys.Hold enter = new Keys.Hold(), menuKeyHold = new Keys.Hold(), trash = new Keys.Hold();
    private final Runnable enterHold = new Runnable() { public void run() { if (enter.fire() == Keys.Hold.HOLD) toggleFavorite(); } };
    private final Runnable menuHold = new Runnable() { public void run() { menuHoldFired(); } };
    private final Runnable trashHold = new Runnable() { public void run() { trashHoldFired(); } };
    private int trashScan = K_DELETE;                           // which of trash / SK2 the held press came from
    // the key logger (developer menu): every key event on screen and into keys.txt, until MENU is held
    private boolean logging = false;
    private final List<String[]> logLines = new ArrayList<String[]>();
    private List<Integer> favs = new ArrayList<Integer>();      // marked recipes, in marking order (Favorites decides, this holds)
    private String favStored = "";                              // the same as stored, with the marks of custom recipes not loaded

    // the sample run (developer menu): one frame per recipe, driven by the handler — stage, settle, shutter, next
    private boolean running = false;
    private int runFrame = 0, runReturnTo = 0;                  // frames shot so far = the next recipe index · the recipe to come back to
    private StringBuilder runLog;                               // manifest lines, written when the run ends
    private final Runnable runStage = new Runnable() { public void run() { sampleStage(); } };
    private final Runnable runShoot = new Runnable() { public void run() { sampleShoot(); } };
    private final Runnable runNext = new Runnable() { public void run() { cancelCapture(); resumePreview(); sampleStage(); } };

    private SurfaceHolder holder;
    private Object cameraEx; private Camera camera; private String origFlat;
    private int line = LINE_RECIPE;                       // the panel's line the cursor is on (Params.LINE_*); on the tabs, page says where
    private int recipe = 0, overlay = OV_FULL;   // Params.OV_*: the full panel, the pill, nothing, the browser, the panel without keys
    private int panelBefore = OV_FULL;                    // the overlay the browser was opened from
    private int actionSel = 0;                            // which of the edit buttons
    private LinearLayout actionsRow;
    private final TextView[] actionBtn = new TextView[4];
    private int browserCol = COL_RECIPES;                 // browser: Params.COL_GROUPS or COL_RECIPES
    private int browserGroup = 0;                     // browser: the group the brand column is on — Favorites.ALL, .GROUP, .CUSTOM or a brand
    private int wheelGroup = Favorites.ALL;          // the group the wheel loops through: where the last recipe was picked (issue #155)
    private final int[] cur = new int[N], edit = new int[N];
    private LutLook.Cube curCube, editCube;                     // the .cube look beside cur / edit (null: none): set wherever the rows of the 3D LUT are
    private boolean previewOk = false;
    private String previewErr = "";
    // the shareable log on the card (CardLog): the last preview line written, so a failure repeated per key press is logged once
    private String lastPreviewLog = "";
    private String lastMode;                                   // the mode dial as last logged: a turn with the app open is logged once

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.main);
        CardGuard.open(cardRoot());                              // before anything can write to the card (issue #130)
        prefs = getPreferences(MODE_PRIVATE);
        recipe = Library.restoredIndex(prefs.getInt("recipe", 0));
        favStored = prefs.getString(Favorites.PREF, "");
        favs = Favorites.decode(favStored, library);
        wheelGroup = Favorites.wheelGroup(prefs.getString("wheelGroup", null));
        settleIdx = DevTools.clampSettle(prefs.getInt("settle", DevTools.SETTLE_DEFAULT));
        overlay = DevTools.restoredPanel(prefs.getInt("panel", OV_FULL));
        langChoice = Lang.parseChoice(prefs.getString("language", null));
        String savedLook = prefs.getString("ispLook", null);
        ispStored = Params.lookFrom(savedLook);
        if (Params.retiredLook(savedLook)) {                     // updated with it on: forget it, and take it out of the ISP on resume
            ispClear = true;
            prefs.edit().putString("ispLook", Params.lookText(null)).commit();
            persistLook(null);
        }
        ispModel = KeyProbe.prop("model.name"); ispFw = KeyProbe.firmware();
        panel = findViewById(R.id.panel);
        picker = (PickerView) findViewById(R.id.picker);
        name = (TextView) findViewById(R.id.name);
        nameOriginal = (TextView) findViewById(R.id.name_original);
        badge = (TextView) findViewById(R.id.badge);
        editedBadge = (TextView) findViewById(R.id.edited);
        tag = (TextView) findViewById(R.id.tag);
        fav = (StarView) findViewById(R.id.fav);
        count = (TextView) findViewById(R.id.count);
        meta = (TextView) findViewById(R.id.meta);
        hints = (HintBar) findViewById(R.id.hints);
        sponsor = (SponsorLine) findViewById(R.id.sponsor);
        mini = (TextView) findViewById(R.id.mini);
        toast = (TextView) findViewById(R.id.toast);
        prompt = (PromptView) findViewById(R.id.prompt);
        menu = (MenuView) findViewById(R.id.menu);
        keyboard = (KeyboardView) findViewById(R.id.keyboard);
        qr = (QrView) findViewById(R.id.qr);
        pageView = (EditPageView) findViewById(R.id.editpage);
        tabsView = (EditPageView) findViewById(R.id.tabs);
        actionsRow = (LinearLayout) findViewById(R.id.actions);
        buildActions();
        applyLanguage();
        caps = KeyProbe.caps();
        hints.setCaps(caps); picker.setCaps(caps); pageView.setCaps(caps);
        SurfaceView sv = (SurfaceView) findViewById(R.id.surface);
        holder = sv.getHolder();
        holder.setType(SurfaceHolder.SURFACE_TYPE_PUSH_BUFFERS);
        final Thread.UncaughtExceptionHandler was = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            public void uncaughtException(Thread th, Throwable t) {
                flushHeld();                                     // the lines still held, then the crash: nothing waits now
                log(CardLog.CRASH, CardLog.stack(t));            // written and closed before the app goes
                if (was != null) was.uncaughtException(th, t);
            }
        });
    }

    // ------------------------------------------------------------ the shareable log on the card (RECIPLAB/LOGS)
    /** the card's root; null when no card is in or the camera will not say */
    private static File cardRoot() {
        try { return Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState()) ? Environment.getExternalStorageDirectory() : null; }
        catch (Throwable t) { return null; }
    }

    /**
     * A NEX-5R restarts the camera when the app creates a file on the card before Sony's framework knows the app is in
     * front (issue #130). So each opening tells it, and nothing is written to the card until the framework has handled
     * that: the log lines, PARAMS.TXT and the recipes' links file wait in memory until then. If no answer comes, the
     * card opens after {@link #CARD_FALLBACK_MS} anyway, and the log says so.
     */
    private static final int CARD_FALLBACK_MS = 3000;
    private static final StringBuilder held = new StringBuilder();
    private static boolean cardOpen;
    private String heldParams;                                   // PARAMS.TXT, waiting with the lines
    private int heldParamsHash;
    private List<CustomRecipes.Entry> heldLinks;                 // the recipes whose links file waits for the card
    private boolean cardBlockShown;                              // said once per run of the app
    private int cardOpening;                                     // an answer for an opening already left is ignored

    /** one line of LOG.TXT; a log that cannot be written must never take the app down with it */
    private static void log(String kind, String msg) {
        String line;
        try { line = CardLog.line(kind, msg); } catch (Throwable t) { return; }
        synchronized (held) { if (!cardOpen) { held.append(line); return; } }
        try { CardLog.append(CardLog.dir(cardRoot()), CardLog.LOG, line); } catch (Throwable t) {}
    }

    /** the card may be written from now on: the lines held so far go first */
    private static void flushHeld() {
        String text;
        synchronized (held) { cardOpen = true; text = held.toString(); held.setLength(0); }
        if (text.length() > 0) try { CardLog.append(CardLog.dir(cardRoot()), CardLog.LOG, text); } catch (Throwable t) {}
    }

    private static boolean isCardOpen() { synchronized (held) { return cardOpen; } }

    /** the card may be written from now on: what waited goes first */
    private void openCard() {
        flushHeld();
        if (heldLinks != null) { List<CustomRecipes.Entry> l = heldLinks; heldLinks = null; writeLinks(l); }
        if (heldParams == null) return;
        String text = heldParams; heldParams = null;
        try {
            CardLog.replace(CardLog.dir(cardRoot()), CardLog.PARAMS, text);
            prefs.edit().putInt("paramsHash", heldParamsHash).commit();
        } catch (Throwable t) {}
    }

    /** each opening: tell the framework the app is in front, and open the card once it has handled that */
    private void askCardOpen() {
        final int opening = ++cardOpening;
        TransferMode.notifyAppInfo(this, new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) {   // called after every receiver has had it
                if (opening != cardOpening) return;
                handler.removeCallbacks(cardFallback);
                openCard();
            }
        }, handler);
        handler.postDelayed(cardFallback, CARD_FALLBACK_MS);
    }

    private final Runnable cardFallback = new Runnable() {
        public void run() {
            cardOpening++;                                       // a late answer must not open it twice
            openCard();
            log(CardLog.INFO, "card: no answer from the camera to the app-open notice in " + CARD_FALLBACK_MS + " ms, opened anyway");
        }
    };

    /**
     * Each opening: the body, the build and the mode dial; what the store holds, when it changed since it was last
     * logged; and every camera parameter in PARAMS.TXT, rewritten only when they changed. All of it comes from what
     * onResume has already read (load, the camera's parameters), so an opening costs one short line most of the time.
     */
    private static String androidVersion() {
        return CardLog.android(Build.VERSION.RELEASE, Build.VERSION.SDK_INT);
    }

    private void logOpen() {
        lastMode = CardLog.param(origFlat, CardLog.MODE_KEY);
        String head = CardLog.header(KeyProbe.prop("model.name"), KeyProbe.firmware(), KeyProbe.prop("version.platform"), androidVersion(), versionName(), keysFound(), lastMode);
        log(CardLog.OPEN, head);
        String state = CardLog.state(cur, curCube);
        if (!state.equals(prefs.getString("loggedState", null))) {
            log(CardLog.STATE, state);
            prefs.edit().putString("loggedState", state).commit();
        }
        File dir = CardLog.dir(cardRoot());
        if (origFlat == null || dir == null) return;
        int hash = origFlat.hashCode();
        if (hash == prefs.getInt("paramsHash", 0) && new File(dir, CardLog.PARAMS).exists()) return;
        try { heldParams = CardLog.paramsFile(CardLog.now() + "  " + head, origFlat); heldParamsHash = hash; }   // written by openCard
        catch (Throwable t) {}
    }

    /**
     * Hold MENU → Save report: one file, RECIPLAB/REPORT.TXT, with everything a bug report needs — the camera as it is
     * now and the end of every log — so a user attaches one thing. Replaced on every save.
     */
    private void saveReport() {
        if (cardRoot() == null) { showToast(Lang.t("report_need_card"), 4000); return; }
        if (!startProbe()) writeReport();                       // with a probe, writeReport follows its answer
    }

    private void writeReport() {
        File root = cardRoot();
        if (root == null) { showToast(Lang.t("report_need_card"), 4000); return; }
        File probe = probeDir();
        String flat = null;
        try { if (camera != null) flat = camera.getParameters().flatten(); } catch (Throwable t) {}
        String head = CardLog.header(KeyProbe.prop("model.name"), KeyProbe.firmware(), KeyProbe.prop("version.platform"), androidVersion(), versionName(),
                keysFound(), CardLog.param(flat, CardLog.MODE_KEY));
        try {
            CardLog.replace(CardLog.reportDir(root), CardLog.REPORT,
                    CardLog.report(CardLog.dir(root), CardLog.now(), head,
                            CardLog.app(Recipes.displayName(library.get(recipe)), !dirty(), edited(), Lang.choiceCode(langChoice)
                                    + (langChoice == Lang.AUTO ? " (" + Lang.CODES[Lang.current()] + ")" : ""),
                                    library.customNames().size(), skipped, favs.size()),
                            CardLog.state(cur, curCube), flat, probe == null ? null : new File(probe, "log"), ispReport(root),
                            new File(ispDir(), "log"), BootReceiver.dir() == null ? null : new File(BootReceiver.dir(), "log"),
                            BootReceiver.dir() == null ? null : new File(BootReceiver.dir(), "boot.log")));
            showToast(Lang.t("report_saved", CardLog.DIR + "/" + CardLog.REPORT), 8000);   // long enough to read the path
        } catch (Throwable t) { showToast(Lang.t("report_failed", String.valueOf(t.getMessage())), 0); }
    }

    /**
     * The report's ISP lines: free space where the app and the helper write (app data is a ramdisk; a full one fails
     * every profile with "No space left on device") and the files the app keeps there, biggest first
     */
    private String ispReport(File card) {
        StringBuilder sb = new StringBuilder();
        File app = getFilesDir().getParentFile();
        String[][] where = { { "app", getFilesDir().getPath() }, { "data", Environment.getDataDirectory().getPath() },
                             { "card", card.getPath() } };
        for (String[] w : where) {
            try {
                android.os.StatFs s = new android.os.StatFs(w[1]);
                long block = s.getBlockSize();
                sb.append(CardLog.storage(w[0], block * s.getAvailableBlocks(), block * s.getBlockCount())).append('\n');
            } catch (Throwable t) { sb.append(w[0]).append(" storage unreadable: ").append(t).append('\n'); }
        }
        try { sb.append("app files ").append(CardLog.biggest(app, 8)).append('\n'); } catch (Throwable t) {}
        return sb.toString();
    }

    /** a preview line, once per change: the same failure on every key press would bury the rest */
    private void logPreview(String msg) {
        if (msg.equals(lastPreviewLog)) return;
        lastPreviewLog = msg;
        log(CardLog.PREVIEW, msg);
    }

    /**
     * Appends a developer tool's output to its file in the card's logs folder, where a report can attach it; without a
     * card, to {@code fallback} in the app's own storage. Returns where it went, as the toast names it.
     */
    private String debugFile(String name, String fallback, String text) throws java.io.IOException {
        try { CardLog.append(CardLog.dir(cardRoot()), name, text); return CardLog.path(name); }
        catch (java.io.IOException t) {
            java.io.FileWriter w = new java.io.FileWriter(new File(getFilesDir(), fallback), true);
            try { w.write(text); } finally { w.close(); }
            return fallback;
        }
    }

    private int dp(float v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }

    /** the edit buttons under the tabs (Save, Apply, Save as new, Discard — CustomRecipes.editActions), one box each */
    private void buildActions() {
        for (int i = 0; i < actionBtn.length; i++) {
            TextView b = new TextView(this);
            b.setTextSize(12); b.setTypeface(Typeface.DEFAULT_BOLD); b.setSingleLine(true);
            b.setPadding(dp(12), dp(4), dp(12), dp(4));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(6);
            b.setLayoutParams(lp);
            actionsRow.addView(b);
            actionBtn[i] = b;
        }
    }

    /** the language the Language row resolves to on this camera, in every view, with its font */
    private void applyLanguage() {
        java.util.Locale l = getResources().getConfiguration().locale;
        Lang.use(Lang.resolve(langChoice, l == null ? null : l.getLanguage(), l == null ? null : l.getCountry()));
        Typeface tf = UiFont.of(this, Lang.current());
        UiFont.apply(findViewById(android.R.id.content), tf);
        picker.setTypeface(tf); prompt.setTypeface(tf); menu.setTypeface(tf); qr.setTypeface(tf); hints.setTypeface(tf); keyboard.setTypeface(tf); sponsor.setTypeface(tf); pageView.setTypeface(tf); tabsView.setTypeface(tf);
    }

    @Override
    protected void onResume() {
        super.onResume();
        CardGuard.open(cardRoot());                              // the card may have been swapped
        if (CardGuard.blocked() && !cardBlockShown) { cardBlockShown = true; showToast(Lang.t("card_no_files"), 6000); }
        askCardOpen();                                           // nothing written to the card before its answer (issue #130)
        load();
        reloadCustoms();                                         // the card may have been edited over USB, or swapped
        int last = library.indexOfCustom(prefs.getString("customRecipe", null));
        if (last >= 0) recipe = last;
        lastPreviewLog = ""; origFlat = null;
        resumed = true;
        // the image processor is RAM only: a power cycle since the app last ran has made it stock. Without a stored
        // profile it is stock either way (leaving the app puts the stored one back), so nothing needs running
        ispKnown = ispStored == null && !ispClear; ispLive = null; ispClear = false;
        BootReceiver.appOpened();                                // the keep-alive loop lets go of the root shell
        pullState();
        try {
            openCamera();
            origFlat = camera.getParameters().flatten();
            holder.addCallback(this);
            previewOk = true;
        } catch (Throwable t) { previewOk = false; previewErr = String.valueOf(t); logPreview("camera did not open: " + previewErr); }
        logOpen();
        findChartMark();
        showRecipe();                                          // with the edits last applied, when the camera still holds them
        applyPreview(); render();
        if (!prefs.getBoolean("keysNoticeSeen", false)) {               // the keys moved in this build (issue #18): say so once
            showToast(Keys.notice(), 8000);
            prefs.edit().putBoolean("keysNoticeSeen", true).commit();
        }
        if (Params.asksPictureProfileOff(cur)) openPrompt(P_PP, Params.PP_DEFAULT);   // every time: no recipe shows while it runs (#90)
        if (chartLeft.there) lutSync(true);                      // also with no camera to preview on: the table is in its memory either way
        resumeLutTest();                                         // a colour mixer test waiting for a cold start picks up here
        if (lutTest == null) resumeSelf();
    }

    /** Sony's camera, and the plain Android one inside it the app drives */
    private void openCamera() throws Exception {
        Class<?> cx = Class.forName("com.sony.scalar.hardware.CameraEx");
        Method open = cx.getMethod("open", int.class, Class.forName("com.sony.scalar.hardware.CameraEx$OpenOptions"));
        cameraEx = open.invoke(null, 0, null);
        camera = (Camera) cx.getMethod("getNormalCamera").invoke(cameraEx);
        previewSent = null;
    }

    /** lets go of the camera: its decoder refuses every photo while the app holds it (Playback) */
    private void releaseCamera() {
        try { if (camera != null) camera.stopPreview(); } catch (Throwable t) {}
        try { if (cameraEx != null) cameraEx.getClass().getMethod("release").invoke(cameraEx); } catch (Throwable t) {}
        cameraEx = null; camera = null;
    }

    /** the camera back after {@link #releaseCamera}, its live view on the screen the app already has, the look applied */
    private void reopenCamera() {
        try {
            openCamera();
            camera.setPreviewDisplay(holder);
        } catch (Throwable t) { previewOk = false; previewErr = String.valueOf(t); logPreview("camera did not reopen: " + previewErr); return; }
        previewOk = true;
        try { applyPreview(); } catch (Throwable t) { logPreview("look not applied after reopening: " + t); }
        // just reopened, the A6000 refuses startPreview ("startPreview failed") and the screen stays dark: asked again
        // until it takes
        restartTries = 0;
        handler.removeCallbacks(restartPreview);
        restartPreview.run();
    }

    private static final int RESTART_TRIES = 24, RESTART_MS = 250;
    private int restartTries;
    private final Runnable restartPreview = new Runnable() {
        public void run() {
            if (camera == null || !resumed) return;
            try {
                camera.startPreview();
                if (restartTries > 0) logPreview("live view back after " + restartTries * RESTART_MS + " ms");
                try { applyPreview(); } catch (Throwable t) { logPreview("look not applied after reopening: " + t); }
            } catch (Throwable t) {
                if (++restartTries < RESTART_TRIES) { handler.postDelayed(this, RESTART_MS); return; }
                logPreview("live view did not come back in " + RESTART_TRIES * RESTART_MS + " ms: " + t);
            }
        }
    };

    @Override
    protected void onPause() {
        super.onPause();
        resumed = false;
        handler.removeCallbacks(cardFallback);                   // what is held waits for the next opening's answer
        cardOpening++;
        synchronized (held) { cardOpen = false; }
        pauseSelf();
        stopRun(false);                                          // a run cannot outlive the camera it shoots with
        stopTransfer();                                          // leaving the app stops Transfer to phone: hotspot off, auto power-off back
        closeMenu();
        closeName();
        page.home();
        closeQr();
        if (promptOpen && promptKind >= P_DISCARD) { closePrompt(); afterDiscard = null; }   // about this recipe: the card is read again on the way back
        stopLogger();
        handler.removeCallbacks(restartPreview); handler.removeCallbacks(previewSoon); previewPending = false;
        handler.removeCallbacks(hideToast); toast.setVisibility(View.GONE);   // gone with its timer, or it stays on coming back
        handler.removeCallbacks(enterHold); handler.removeCallbacks(menuHold); handler.removeCallbacks(trashHold);
        enter.reset(); menuKeyHold.reset(); trash.reset();
        holder.removeCallback(this);
        // leave the live parameters equal to what is STORED (not to the launch snapshot): the camera writes some live
        // values (exposure bias, WB fine-tune) straight back into the settings store, which would undo a fresh store
        try { if (camera != null) { load(); editFromCur(); applyPreview(); } } catch (Throwable t) {}
        try {                                                    // the stored profile, not one being tried
            editFromCur();
            leaveLutTestProfile();
            lutRestore();                                        // the stored mix, not one browsed to; before the profile loop takes the shell
            handler.removeCallbacks(ispApplySoon); handler.removeCallbacks(ispPoll);
            if (probeCmd != null) { handler.removeCallbacks(probePoll); probeCmd = null; writeReport(); }   // a report asked for is not lost
            // a loop, not one apply: the camera rewrites gamma at its own times (ISP init, after boot) with the app gone
            if (ispStored != null && BootReceiver.startLoop(this, ispStored)) { ispRunning = false; ispQueued = false; }
            else { ispRunning = false; ispSync(true); }
        } catch (Throwable t) {}
        logLook();
        try { if (camera != null) camera.stopPreview(); } catch (Throwable t) {}
        try { if (cameraEx != null) cameraEx.getClass().getMethod("release").invoke(cameraEx); } catch (Throwable t) {}
        cameraEx = null; camera = null;
        deleteScanPhotos();                                      // with the camera let go, as the camera's delete needs
    }

    /** what photos taken from here on get: the stored profile, or none where this body cannot run one, and the LUT's look (Studio reads it) */
    private void logLook() {
        ProfileLog.record(cardRoot(), IspBodies.refusal(ispModel, ispFw) == null ? ispStored : null, BootReceiver.lut(this));
    }

    @Override
    protected void onDestroy() {
        stopTransfer();                                          // onPause has normally done it; never leave Wi-Fi on behind the app
        super.onDestroy();
    }

    public void surfaceCreated(SurfaceHolder h) {
        try { camera.setPreviewDisplay(h); camera.startPreview(); }
        catch (Throwable t) { previewOk = false; previewErr = String.valueOf(t); logPreview("preview did not start: " + previewErr); render(); }
    }
    public void surfaceChanged(SurfaceHolder h, int f, int w, int hh) {}
    public void surfaceDestroyed(SurfaceHolder h) {}

    // ------------------------------------------------------------ stored settings
    /** a slot's byte as an unsigned index */
    private int rdu(int id) throws NativeException { return NativeBackup.readByte(id) & 0xff; }

    private void load() {
        try {
            for (int i = 1; i < N; i++) {
                int id = ROW_ID[i];
                if (id == SUB_SLOT) { int sid = Recipes.subId(cur[R_PE]); cur[i] = edit[i] = sid == 0 ? 0 : rdu(sid); continue; }
                if (id == QUALITY_SLOTS) { cur[i] = edit[i] = readQuality(); continue; }
                if (id == ISP || id == NO_SLOT) continue;       // the profile rows: below; LOOK has no slot
                cur[i] = edit[i] = Params.fromStore(id, NativeBackup.readByte(id));
            }
            for (int i = 1; i < N; i++) {                       // a NEX-5R/5T/6 shows the style's own adjustments (issue #174)
                int adj = perStyle ? Params.styleAdjSlot(i, cur[R_STYLE]) : 0;
                if (adj != 0) cur[i] = edit[i] = Params.fromStore(adj, NativeBackup.readByte(adj));
            }
        } catch (Throwable t) { showToast(Lang.t("status_read_failed", String.valueOf(t.getMessage())), 0); log(CardLog.FAIL, "read: " + t); }
        Params.putLook(ispStored, cur); Params.putLook(ispStored, edit);   // the store has no profile: the app keeps the stored one
        if (lutStored == null) {                                 // the stored look, kept on the card: the LUT holds it across power-off
            String s = null;
            try { s = readSmall(new File(lutDir(), LutLook.FILE)); } catch (Throwable t) {}
            LutLook l = LutLook.fromFile(s);
            lutFileNewer = LutLook.newerFile(s);
            lutStored = l != null ? l : LutLook.NONE;
            if (!lutStored.neutral() && LutOn.OFF.equals(BootReceiver.lut(this))) {   // the card says a look the camera does not have
                lutLive = LutLook.NONE;                          // a crash while another was browsed to: put back below
                if (lutConfirmed() == null) lutStored = LutLook.NONE;   // or a battery pull took it, with the other settings of its recipe, or the card is another camera's
            }
            if (lutLive == null && l != null) lutLive = l;
            if (lutFileNewer) { log(CardLog.FAIL, LutLook.FILE + ": from a newer app, left alone"); showToast(Lang.t("lut_look_newer"), 6000); }
            else if ((l == null && (s != null || oldMixFile().exists())) || lutTestMark().exists()) lutForce = true;   // damaged, or a test build's: what the LUT holds is not known
        }
        curCube = Params.putLut(lutStored, cur); editCube = Params.putLut(lutStored, edit);
    }

    /** the staged rows, and the cube beside them, are the stored ones again */
    private void editFromCur() { System.arraycopy(cur, 0, edit, 0, N); editCube = curCube; }

    private void stageRecipe() {
        Recipes.Recipe r = library.get(recipe);
        editCube = Params.stage(r, edit);
        edit[R_QUAL] = recipeQuality(r);
    }

    /** quality from the two stored bytes; falls back to the runtime value when the slots are not known yet */
    private int readQuality() {
        try {
            int q = Params.qualityFromStore(rdu(ID_QFMT), rdu(ID_QJPG));
            if (q >= 0) return q;
            if (camera != null) {
                Camera.Parameters p = camera.getParameters();
                return Params.qualityFromRuntime(p.get("storage-fmt"), p.get("jpeg-quality"));
            }
        } catch (Throwable t) {}
        return Q_FINE;
    }

    /** the Factory recipe's quality: the camera's current one until the user changes it in the app, then remembered */
    private int baseQuality() { return Params.baseQuality(prefs.getInt("baseQuality", -1), cur[R_QUAL]); }
    private int recipeQuality(Recipes.Recipe r) { return Params.recipeQuality(r, baseQuality()); }
    /** user changed quality on the current recipe: CS recipes and JPEG choices on PE recipes redefine the Factory quality */
    private void qualityChanged() {
        if (Params.redefinesBaseQuality(library.get(recipe), edit[R_QUAL])) prefs.edit().putInt("baseQuality", edit[R_QUAL]).commit();
    }
    private boolean qualityPersistent() { return ID_QFMT != 0; }

    /** stored value of the SUB slot for the staged effect (the slot changes with the effect) */
    private int storedSub() { int sid = Recipes.subId(edit[R_PE]); if (sid == 0) return edit[R_SUB]; try { return rdu(sid); } catch (Throwable t) { return edit[R_SUB]; } }

    private boolean qualityChanges() { return edit[R_QUAL] != cur[R_QUAL]; }

    private boolean dirty() { return Params.dirtyRows(cur, curCube, edit, editCube, storedSub()) > 0; }

    private void writeAll() { writeAll(false); }

    /** the attribute of every slot a pending write touches; -1 where the camera would not answer */
    private int[] attrsOf(List<Params.Write> ws) {
        int[] attrs = new int[ws.size()];
        for (int i = 0; i < attrs.length; i++) {
            try { attrs[i] = NativeBackup.attr(ws.get(i).id); } catch (Throwable t) { attrs[i] = -1; }
        }
        return attrs;
    }

    private void writeAll(boolean confirmed) {
        if (!confirmed && qualityChanges()) { openPrompt(P_QUALITY, 0); return; }
        if (!dirty()) { showToast(Lang.t("status_already_picked"), 2500); return; }
        previewSent = null;                                      // the store write may move the camera's parameters
        int storedSub = storedSub();
        int n = Params.dirtyRows(cur, curCube, edit, editCube, storedSub);
        List<Params.Write> ws = Params.writes(cur, edit, storedSub, perStyle);
        int[] attrs = attrsOf(ws);
        List<Integer> locked = Params.lockedFrom(ws, attrs);   // the slots backup protection would refuse (issue #19)
        ws = Params.supportedFrom(ws, attrs);                  // drop companion copies absent on older bodies (issue #84)
        String what = Recipes.displayName(library.get(recipe));
        if (!locked.isEmpty()) { log(CardLog.FAIL, what + ": read-only " + CardLog.ids(locked)); showToast(Params.lockedMessage(locked), 0); return; }   // nothing written, so nothing half-applied

        String msg = null;
        int written = 0;
        for (Params.Write w : ws) {
            try { NativeBackup.writeByte(w.id, w.value); written++; }
            catch (Throwable t) {
                msg = Params.writeFailedMessage(w.id, String.valueOf(t.getMessage()), written);
                log(CardLog.FAIL, what + ": " + CardLog.writeFailed(w.id, w.value, String.valueOf(t.getMessage()), written, ws.size()));
                break;
            }
        }
        if (written > 0) NativeBackup.sync();                    // Backup_sync_all is void: nothing to catch, nothing to report
        boolean ok = msg == null;
        if (ok) log(CardLog.WRITE, CardLog.written(what, ws));
        if (ok) storeLook();
        if (ok) msg = Lang.t(n == 1 ? "status_picked_one" : "status_picked_many", n);
        // what was written is now the look: keep it on the tabs — re-staging the recipe would drop edits just applied
        // to a built-in one ("Apply only"); after a refusal, the recipe is staged again, ready to retry
        load();
        if (!ok) stageRecipe(); else { rememberReopen(); rememberAppliedEdit(); }
        showToast(msg, ok ? 5000 : 0); render();
    }

    /** "Turn off" on the Picture Profile question: writes that one byte, and leaves the staged recipe as it is */
    private void turnPictureProfileOff() {
        List<Params.Write> ws = Params.pictureProfileOff();
        String what = "Picture Profile off";
        List<Integer> locked = Params.lockedFrom(ws, attrsOf(ws));
        if (!locked.isEmpty()) { log(CardLog.FAIL, what + ": read-only " + CardLog.ids(locked)); showToast(Params.lockedMessage(locked), 0); return; }
        Params.Write w = ws.get(0);
        try { NativeBackup.writeByte(w.id, w.value); }
        catch (Throwable t) {
            log(CardLog.FAIL, what + ": " + CardLog.writeFailed(w.id, w.value, String.valueOf(t.getMessage()), 0, ws.size()));
            showToast(Params.writeFailedMessage(w.id, String.valueOf(t.getMessage()), 0), 0);
            return;
        }
        NativeBackup.sync();
        log(CardLog.WRITE, CardLog.written(what, ws));
        cur[R_PP] = 0; edit[R_PP] = 0;                           // not load(): that would put the stored look over the staged recipe
        applyPreview();
        showToast(Lang.t("status_pp_off"), 3000); render();
    }

    /**
     * The recipe the app reopens on: the last one selected (centre in the brand list) or applied (any write, New recipe),
     * whichever came last — never just the last one the wheel scrolled past. A custom one is kept by name, as its index
     * moves; the table's index stays as the fallback when its card is out.
     */
    private void rememberReopen() {
        Recipes.Recipe r = library.get(recipe);
        if (r.isCustom()) prefs.edit().putString("customRecipe", r.name).commit();
        else prefs.edit().putInt("recipe", recipe).remove("customRecipe").commit();
    }

    /**
     * After a write: when what the camera now holds is the recipe with edits (Apply), keep which recipe and which values,
     * so reopening the app can show them as they are — ACTIVE EDITED — rather than stage the recipe's own values over
     * them. Anything else written forgets it.
     */
    private void rememberAppliedEdit() {
        if (edited()) prefs.edit().putString("appliedRecipe", Favorites.key(recipe, library)).putString("appliedRows", Params.rowsText(cur))
                .putString("appliedCube", curCube == null ? "" : curCube.text()).commit();
        else prefs.edit().remove("appliedRecipe").remove("appliedRows").remove("appliedCube").commit();
    }

    /**
     * When the recipe shown is the one whose edits were last applied, and the camera still holds exactly those values,
     * they replace the staged recipe — same look, so ACTIVE, and not the recipe's own, so EDITED. On opening the app and
     * on coming back to it with the wheel or the brand list; a camera changed since shows the recipe as before.
     */
    private void restoreAppliedEdit() {
        if (Params.showsAppliedEdit(prefs.getString("appliedRecipe", null), Params.rowsFrom(prefs.getString("appliedRows", null)), LutLook.Cube.from(prefs.getString("appliedCube", null)),
                Favorites.key(recipe, library), cur, curCube)) editFromCur();
    }

    /** a recipe to look at — the wheel, the brand list, a neighbour: staged, with its applied edits when the camera holds them */
    private void showRecipe() { stageRecipe(); restoreAppliedEdit(); }

    /** selecting another recipe in the brand list lets go of the applied edits: coming back shows the recipe's own values */
    private void forgetAppliedEdit() { prefs.edit().remove("appliedRecipe").remove("appliedRows").remove("appliedCube").commit(); }

    // ------------------------------------------------------------ the questions: quality, reset, and the custom recipe ones
    private void openPrompt(int kind, int sel) { promptOpen = true; promptKind = kind; promptSel = sel; renderPrompt(); }

    /** hold trash, or Reset settings in the app menu: ask before the factory look replaces the current one */
    private void askReset() { openPrompt(P_RESET, DevTools.RESET_DEFAULT); }

    private void renderPrompt() {
        Recipes.Recipe r = library.get(recipe);
        placePrompt(promptKind == P_LUT || promptKind == P_CHART || promptKind == P_SELF);
        switch (promptKind) {
            case P_RESET: prompt.set(DevTools.resetTitle(), DevTools.resetBody(), DevTools.resetOptions(), promptSel, null); break;
            case P_DISCARD: prompt.set(CustomRecipes.discardTitle(Recipes.displayName(r)), CustomRecipes.discardBody(), CustomRecipes.discardOptions(), promptSel, null); break;
            case P_OPTIONS: prompt.set(r.name, CustomRecipes.optionsBody(library.entry(recipe).file), CustomRecipes.options(), promptSel, null); break;
            case P_DELETE: prompt.set(CustomRecipes.deleteTitle(r.name), CustomRecipes.deleteBody(library.entry(recipe).file), CustomRecipes.deleteOptions(), promptSel, null); break;
            case P_PP: { String[] q = Params.pictureProfilePrompt(); prompt.set(q[0], q[1], Params.pictureProfileOptions(), promptSel, null); break; }
            case P_ADD: prompt.set(Lang.t("qr_add_title", scanName), scanFound.summary(), CustomRecipes.addOptions(), promptSel, null); break;
            case P_CHART: prompt.set(LutChart.title(), LutChart.body(), LutChart.options(), promptSel, null); break;
            case P_SELF: if (self != null) prompt.set(SelfTest.title(), self.body(), self.options(), promptSel, null); break;
            case P_LUT: if (lutTest != null) prompt.set(LutTest.title(), lutTest.body(CardLog.DIR + "/" + CardLog.REPORT), lutTest.options(), promptSel, null); break;
            default: {
                String[] q = Params.qualityPrompt(cur, edit);
                String[] opts = { Lang.t("button_accept"), Lang.t("button_cancel") };
                prompt.set(q[0], q[1], opts, promptSel, qualityPersistent() ? null : Lang.t("quality_slot_note"));
            }
        }
        prompt.setVisibility(View.VISIBLE);
    }

    /** the colour mixer test's questions sit small at the bottom, over the recipe name and settings, so the blue stays in view */
    private void placePrompt(boolean compact) {
        android.widget.FrameLayout.LayoutParams lp = (android.widget.FrameLayout.LayoutParams) prompt.getLayoutParams();
        int g = compact ? android.view.Gravity.BOTTOM | android.view.Gravity.CENTER_HORIZONTAL : android.view.Gravity.CENTER;
        if (lp.gravity != g) { lp.gravity = g; prompt.setLayoutParams(lp); }
        prompt.setCompact(compact);
    }

    private void closePrompt() { prompt.setVisibility(View.GONE); promptOpen = false; }

    private int promptOptions() {
        switch (promptKind) {
            case P_OPTIONS: return CustomRecipes.options().length;
            case P_SELF: return self == null ? 1 : self.options().length;
            case P_LUT: return lutTest == null ? 1 : Math.max(1, lutTest.options().length);
            default: return 2;
        }
    }

    private boolean promptKey(int sc) {
        int dir = sc == K_LEFT ? -1 : sc == K_RIGHT ? +1 : turn(sc);
        if (dir != 0) { promptSel = (promptSel + promptOptions() + dir) % promptOptions(); renderPrompt(); return true; }
        switch (sc) {
            case K_ENTER: closePrompt(); promptAnswered(); render(); return true;
            case K_MENU: case K_SK1:
                swallowMenuUp = true; closePrompt();
                if (promptKind == P_DISCARD) afterDiscard = null;
                if (promptKind == P_ADD) closeQr();
                if (promptKind == P_LUT) { lutTestMenu(); return true; }
                if (promptKind == P_SELF) { if (self != null) selfAnswered(-1); return true; }
                render(); return true;
        }
        return true;
    }

    /** the centre button on a highlighted answer */
    private void promptAnswered() {
        switch (promptKind) {
            case P_RESET: if (promptSel == 0) storeFactory(); else showToast(Lang.t("status_not_reset"), 2000); return;
            case P_DISCARD: {
                Runnable then = afterDiscard; afterDiscard = null;
                if (promptSel == CustomRecipes.DISCARD && then != null) then.run();
                return;
            }
            case P_ADD: if (promptSel == CustomRecipes.ADD) addScanned(); closeQr(); return;
            case P_OPTIONS:
                if (promptSel == CustomRecipes.OPT_SHARE) openShare();
                else if (promptSel == CustomRecipes.OPT_RENAME) openName(NAME_RENAME);
                else if (promptSel == CustomRecipes.OPT_DELETE) openPrompt(P_DELETE, CustomRecipes.DELETE_DEFAULT);
                return;
            case P_DELETE: if (promptSel == 0) deleteCustom(); return;
            case P_LUT: lutTestAnswer(promptSel); return;
            case P_CHART: if (promptSel == 0) runChart(); return;
            case P_SELF: if (self != null) selfAnswered(promptSel); return;
            case P_PP: if (promptSel == Params.PP_OFF) turnPictureProfileOff(); else showToast(Lang.t("status_pp_kept"), 3000); return;
            default: if (promptSel == 0) writeAll(true); else showToast(Lang.t("status_not_picked"), 2000);   // cancel: recipe stays previewed only
        }
    }

    private void cycleQuality() {
        Params.step(edit, R_QUAL, +1, baseQuality()); qualityChanged(); applyPreview(); render();
        showToast(Lang.t(qualityPersistent() ? "status_quality_pick" : "status_quality_live", qualityLabel(edit[R_QUAL])), 2500);
    }

    // ------------------------------------------------------------ snapshot / diff of the whole settings store (developer menu)
    private File snapFile() { return new File(getFilesDir(), "snapshot.bin"); }

    private List<int[]> idList() {
        List<int[]> ids = new ArrayList<int[]>();
        try {
            BufferedReader br = new BufferedReader(new InputStreamReader(getResources().openRawResource(R.raw.ids)));
            try { Params.parseIds(br, ids); } finally { br.close(); }
        } catch (Throwable t) {}
        return ids;
    }

    private void snapshotOrDiff() {
        List<int[]> ids = idList();
        File f = snapFile();
        try {
            if (!f.exists()) {
                OutputStream o = new BufferedOutputStream(new FileOutputStream(f));
                Params.writeSnapshotHeader(o);
                for (int[] e : ids) { byte[] v; try { v = NativeBackup.read(e[0]); } catch (Throwable t) { v = new byte[0]; } Params.writeSnapshotValue(o, v); }
                o.close();
                showToast(Lang.t("status_snapshot_taken", ids.size()), 6000);
                return;
            }
            FileInputStream in = new FileInputStream(f);
            Params.Snapshot snapshot = new Params.Snapshot(in);
            if (snapshot.format > Params.SNAPSHOT_FORMAT) { in.close(); showToast(Lang.t("status_snapshot_newer"), 0); return; }
            StringBuilder sb = new StringBuilder(), all = new StringBuilder(); int changed = 0;
            for (int[] e : ids) {
                byte[] old = snapshot.next();
                byte[] now; try { now = NativeBackup.read(e[0]); } catch (Throwable t) { now = new byte[0]; }
                if (!java.util.Arrays.equals(old, now)) {
                    changed++;
                    if (changed <= 14) sb.append(Params.diffEntry(e[0], old, now));
                    all.append(Params.diffEntry(e[0], old, now));   // the file takes every change, the screen the first 14
                }
            }
            in.close(); f.delete();
            String line = CardLog.line(CardLog.INFO, changed + " changed  " + all);
            String where = debugFile(CardLog.DIFF, "diff.txt", line);
            showToast(Lang.t("status_diff_changed", changed, sb.toString()) + "  ·  " + where, 0);
        } catch (Throwable t) { showToast(Lang.t("status_snapshot_error", String.valueOf(t)), 0); }
    }

    // ------------------------------------------------------------ read-only check of the slots a recipe writes
    /**
     * Whether this body holds any slot a recipe writes read-only — the question the PROTECTED badge used to ask
     * of one unrelated slot (issue #19). Every slot of {@link Params#allSlots()} is listed with its attribute in
     * LOCKS.TXT on the card, so a compatibility report can attach it.
     */
    private void lockCheck() {
        List<Integer> ids = Params.allSlots();
        int[] attrs = new int[ids.size()];
        for (int i = 0; i < attrs.length; i++) {
            try { attrs[i] = NativeBackup.attr(ids.get(i)); } catch (Throwable t) { attrs[i] = -1; }
        }
        String text = Params.lockReport(ids, attrs), file;
        int was = Lang.use(Lang.EN);                              // the file is quoted in compatibility reports: English
        try { file = Params.lockReport(ids, attrs); } finally { Lang.use(was); }
        try {
            text += "  ·  " + debugFile(CardLog.LOCKS, "locks.txt", file + "\n" + Params.lockLines(ids, attrs));
        } catch (Throwable t) { text += "  ·  " + Lang.t("status_file_failed", CardLog.LOCKS, String.valueOf(t)); }
        showToast(text, 0);
    }

    // ------------------------------------------------------------ app menu (MENU hold), developer menu under it, and the sample run
    private void openMenu(int level) {
        if (running) return;
        menuOpen = true; menuLevel = level; menuPage = PAGE_ROWS; menuSel = 0; renderMenu();
    }

    private void renderMenu() {
        if (menuPage == PAGE_ABOUT) menu.setPage(DevTools.aboutTitle(), DevTools.about(versionName(), KeyProbe.prop("model.name"),
                KeyProbe.firmware(), KeyProbe.prop("version.platform")), DevTools.aboutFooter(), Keys.hints(Keys.H_PAGE, caps));
        else if (menuPage == PAGE_TRANSFER && transfer != null) menu.setTransfer(transferSync ? DevTools.syncTitle() : DevTools.transferTitle(),
                DevTools.transferPage(transfer.state(), transfer.stats(), transfer.rate(), transferSync), Keys.hints(Keys.H_TRANSFER, caps));
        else if (menuPage == PAGE_LANGUAGE) renderLanguages();
        else {
            int n = DevTools.rows(menuLevel);
            boolean app = menuLevel == DevTools.LEVEL_APP, snapshotTaken = !app && snapFile().exists();
            String[] labels = new String[n], details = new String[n], values = new String[n];
            Typeface[] faces = new Typeface[n];
            for (int i = 0; i < n; i++) {
                labels[i] = app ? DevTools.appLabel(i) : DevTools.rowLabel(i, snapshotTaken, settleIdx);
                details[i] = app ? DevTools.appDetail(i) : DevTools.rowDetail(i, snapshotTaken);
                values[i] = app ? DevTools.appValue(i, overlay, langChoice) : DevTools.rowValue(i, settleIdx);
            }
            if (app) faces[DevTools.APP_LANG] = UiFont.of(this, Lang.choiceScript(langChoice));   // 简体中文 in its own font, whatever the menu's
            boolean value = values[menuSel] != null && !(app && menuSel == DevTools.APP_LANG);   // that row's value opens a page
            int legend = app ? (value ? Keys.H_MENU_TOP_VALUE : Keys.H_MENU_TOP) : (value ? Keys.H_MENU_SUB_VALUE : Keys.H_MENU_SUB);
            menu.set(app ? DevTools.APP_TITLE : DevTools.title(), labels, details, values, faces, DevTools.icons(menuLevel), menuSel,
                    app ? DevTools.APP_LANG : -1, Keys.hints(legend, caps));
        }
        menu.setVisibility(View.VISIBLE);
    }

    /** every language at once, each by its own name in its own font; the one in use is marked */
    private void renderLanguages() {
        int n = Lang.CHOICES.length;
        String[] names = new String[n];
        Typeface[] faces = new Typeface[n];
        for (int i = 0; i < n; i++) {
            names[i] = Lang.choiceLabel(Lang.CHOICES[i]);
            faces[i] = UiFont.of(this, Lang.choiceScript(Lang.CHOICES[i]));
        }
        menu.setGrid(Lang.t("menu_language"), names, faces, Lang.PAGE_LINES, langSel, Lang.indexOf(langChoice), Keys.hints(Keys.H_MENU_SUB, caps));
    }

    private void openLanguages() { menuPage = PAGE_LANGUAGE; langSel = Lang.indexOf(langChoice); renderMenu(); }

    /** the centre button on the language page: take that language and go back to the menu, which redraws in it */
    private void pickLanguage() {
        langChoice = Lang.CHOICES[langSel];
        prefs.edit().putString("language", Lang.choiceCode(langChoice)).commit();
        menuPage = PAGE_ROWS;
        applyLanguage();                                             // the panel under the menu too
        renderMenu(); render();
    }

    /** keys on the language page: up / down and the wheels walk the list, left / right change column, MENU goes back */
    private boolean languageKey(int sc) {
        int dir = sc == K_UP ? -1 : sc == K_DOWN ? +1 : turn(sc);
        if (dir != 0) langSel = Lang.nextIndex(langSel, dir);
        else if (sc == K_LEFT || sc == K_RIGHT) langSel = Lang.sideIndex(langSel, sc == K_LEFT ? -1 : +1);
        else if (sc == K_ENTER) { pickLanguage(); return true; }
        else if (isMenu(sc)) { swallowMenuUp = true; menuPage = PAGE_ROWS; }
        else return true;
        renderMenu();
        return true;
    }

    private void closeMenu() { menu.setVisibility(View.GONE); menuOpen = false; }

    /** the installed version, from the package — never a string in this file (tools/check-version.sh) */
    private String versionName() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Throwable t) { return null; }
    }

    /** what the key probe says about every key it is asked about, for the key logger */
    private String keysFound() {
        Boolean[] has = new Boolean[KeyProbe.REPORTED.length];
        for (int i = 0; i < has.length; i++) has[i] = KeyProbe.has(KeyProbe.REPORTED[i]);
        return DevTools.keysFound(KeyProbe.REPORTED, has);
    }

    /** the centre button on a menu row */
    private void pickMenuRow() {
        if (menuLevel == DevTools.LEVEL_APP) {
            switch (menuSel) {
                case DevTools.APP_BROWSE: closeMenu(); browse(); break;
                case DevTools.APP_NEW: closeMenu(); openName(NAME_NEW); break;   // the camera's current settings, kept as a recipe
                case DevTools.APP_READ_QR: closeMenu(); openScan(); break;
                case DevTools.APP_TRANSFER: openTransfer(false); break;
                case DevTools.APP_SYNC: openTransfer(true); break;
                case DevTools.APP_PANEL: stepMenuValue(+1); break;
                case DevTools.APP_LANG: openLanguages(); break;
                case DevTools.APP_RESET: closeMenu(); askReset(); break;
                case DevTools.APP_REPORT: closeMenu(); saveReport(); break;
                case DevTools.APP_ABOUT: menuPage = PAGE_ABOUT; renderMenu(); break;
                case DevTools.APP_DEV: menuLevel = DevTools.LEVEL_DEV; menuSel = 0; renderMenu(); break;
            }
            return;
        }
        // developer menu: the tools close the menu and run, the delay row stays open and cycles
        switch (menuSel) {
            case DevTools.ROW_SNAPSHOT: closeMenu(); snapshotOrDiff(); break;
            case DevTools.ROW_LOCKS: closeMenu(); lockCheck(); break;
            case DevTools.ROW_SAMPLES: closeMenu(); startRun(); break;
            case DevTools.ROW_SETTLE: stepMenuValue(+1); break;
            case DevTools.ROW_KEYS: closeMenu(); startLogger(); break;
            case DevTools.ROW_LUT_TEST: closeMenu(); startLutTest(); break;
            case DevTools.ROW_CHART: closeMenu(); startChart(); break;
            case DevTools.ROW_SELF: closeMenu(); startSelf(); break;
        }
    }

    /** left / right on a row that has a value: change it in place, the menu stays open; false when the row has none */
    private boolean stepMenuValue(int dir) {
        if (menuLevel == DevTools.LEVEL_APP && menuSel == DevTools.APP_PANEL) stepPanel(dir);
        else if (menuLevel == DevTools.LEVEL_DEV && menuSel == DevTools.ROW_SETTLE) {
            settleIdx = DevTools.nextSettle(settleIdx, dir);
            prefs.edit().putInt("settle", settleIdx).commit();
        } else return false;
        renderMenu(); render();
        return true;
    }

    /** keys while a menu is up: MENU goes back a level (a page back to its menu, the developer menu back to the app menu), then closes */
    private boolean menuKey(int sc) {
        if (menuPage == PAGE_LANGUAGE) return languageKey(sc);
        if (menuPage != PAGE_ROWS) {
            if (isMenu(sc)) swallowMenuUp = true;
            if (isMenu(sc) || sc == K_ENTER) { menuPage = PAGE_ROWS; renderMenu(); }
            return true;
        }
        int dir = sc == K_UP ? -1 : sc == K_DOWN ? +1 : turn(sc);      // any wheel or dial moves rows, as in the camera's menu
        if (dir != 0) { menuSel = DevTools.nextRow(menuLevel, menuSel, dir); renderMenu(); return true; }
        switch (sc) {
            case K_LEFT: stepMenuValue(-1); return true;                         // only rows with a value take left / right
            case K_RIGHT: stepMenuValue(+1); return true;
            case K_ENTER: pickMenuRow(); return true;
            case K_MENU: case K_SK1:
                swallowMenuUp = true;
                if (menuLevel == DevTools.LEVEL_DEV) { menuLevel = DevTools.LEVEL_APP; menuSel = DevTools.APP_DEV; renderMenu(); }
                else closeMenu();
                return true;
        }
        return true;
    }

    // ------------------------------------------------------------ Picture profile: the root helper writes the ISP
    private static final int ISP_SETTLE_MS = 1000, ISP_POLL_MS = 250;

    /** the folder the helper reads its profile from and writes its log and state into */
    private File ispDir() { return new File(getFilesDir(), "isp"); }

    /** a write went in: the staged profile is now the stored one, applied again on every start */
    private void storeLook() {
        IspProfiles.Look l = Params.look(edit);
        ispStored = l == null ? null : l.normal();
        prefs.edit().putString("ispLook", Params.lookText(ispStored)).commit();
        persistLook(ispStored);                                  // the SD card copy the boot receiver reads
        lutStored = Params.lut(edit, editCube);                  // the 3D LUT too: a look only browsed to is not kept
        if (lutFileNewer) return;
        try {
            File d = lutDir(); d.mkdirs();
            FileOutputStream o = new FileOutputStream(new File(d, LutLook.FILE));
            try { o.write(lutStored.fileText().getBytes("US-ASCII")); } finally { o.close(); }
            oldMixFile().delete();
        } catch (Throwable t) { log(CardLog.FAIL, LutLook.FILE + ": " + t); }
    }

    /**
     * Writes the look tag to the SD card so the boot receiver can apply it at power-on. SharedPreferences live on a
     * ramdisk and are lost; the card is persistent. When l is null, the file is removed (no profile to apply at boot).
     */
    private static void persistLook(IspProfiles.Look l) {
        try {
            File dir = BootReceiver.dir();
            if (dir == null) return;
            File f = new File(dir, "look.txt");
            if (l == null) { f.delete(); return; }
            dir.mkdirs();
            FileOutputStream o = new FileOutputStream(f);
            try { o.write(Params.lookText(l).getBytes()); } finally { o.close(); }
        } catch (Throwable t) {}                                 // best-effort: opening the app still restores the profile
    }

    private static boolean same(IspProfiles.Look a, IspProfiles.Look b) { return a == null ? b == null : a.equals(b); }

    /**
     * Brings the image processor to the staged rows' look, like the live preview does for the camera's parameters.
     * {@code now}: at once; otherwise once the rows have stopped changing for a moment, so stepping a value through its
     * values runs the helper only where it stops.
     */
    private void ispSync(boolean now) {
        handler.removeCallbacks(ispApplySoon);
        if (lutTest != null && lutTest.profile) return;          // its own profile is on: the end of the test syncs again
        IspProfiles.Look want = Params.look(edit);
        if (ispKnown && same(want, ispLive)) return;
        if (!now) { handler.postDelayed(ispApplySoon, ISP_SETTLE_MS); return; }
        if (ispRunning || lutRunning || probeCmd != null || chartBusy || selfBusy) { ispQueued = true; return; }   // the shell runs one command at a time
        ispApply(want);
    }

    /** tells the helper that the app's live view runs, on a body whose live view has registers of its own (rlisp.c, in_app) */
    private void markLiveView(File dir) throws java.io.IOException {
        new File(dir, "regtry").delete();
        File f = new File(dir, "liveview");
        if (IspBodies.liveViewApart(ispModel, ispFw) && previewOk && resumed) new FileOutputStream(f).close(); else f.delete();
    }

    /** runs the helper for {@code l} (null restores the camera's setters), then reads its log until it answers */
    private void ispApply(IspProfiles.Look l) {
        File dir = ispDir(), log = new File(dir, "log");
        String helper = getApplicationInfo().nativeLibraryDir + "/librlisp.so";
        String cmd = IspProfiles.command(helper, l == null ? "off" : "apply", dir.getPath());
        ispFailed = false;
        ispLive = l; ispKnown = true;                            // also when it fails: not tried again until the rows change
        String[] no = IspBodies.refusal(ispModel, ispFw);
        if (no != null) {                                        // this body or firmware has no row: the helper is not run
            if (l != null) showToast(Lang.t(no[0], no[1]), 5000);
            return;
        }
        try {
            if (cmd == null) throw new IllegalStateException("command too long");
            if (!dir.isDirectory() && !dir.mkdirs()) throw new IllegalStateException("cannot create " + dir);
            writeBody(dir);
            markLiveView(dir);
            if (l != null) {
                FileOutputStream o = new FileOutputStream(new File(dir, "profile.bin"));
                try { o.write(IspProfiles.encode(l)); } finally { o.close(); }
            } else {
                new File(dir, "state.bin").delete();
            }
            try {
                File sd = BootReceiver.dir();
                if (sd != null) {
                    sd.mkdirs();
                    writeBody(sd);
                    new File(sd, "regtry").delete();             // a power-on that hung may be tried again (rlisp.c, regtry)
                    if (l != null) {
                        new File(sd, "stop").delete();
                        FileOutputStream bo = new FileOutputStream(new File(sd, "profile.bin"));
                        try { bo.write(IspProfiles.encode(l)); } finally { bo.close(); }
                    } else {
                        new FileOutputStream(new File(sd, "stop")).close();
                        new File(sd, "state.bin").delete();          // stock is read fresh next time, not an old style's
                    }
                }
            } catch (Throwable ignored) {}
            log.delete();
            NativeShell.exec(cmd);
        } catch (Throwable t) {
            ispFailed = true;
            log(CardLog.FAIL, "isp: " + t);
            showToast(Lang.t("isp_error", String.valueOf(t.getMessage())), 0);
            return;
        }
        ispRunning = true; ispRunningLook = l; ispPolls = 0; ispResends = 0; ispCmd = cmd;
        handler.postDelayed(ispPoll, ISP_POLL_MS);
    }

    /** one look at the helper's log: its answer, or another look a little later, or no answer at all. Only a problem is said */
    private void ispCheck() {
        String text = null;
        try { text = readSmall(new File(ispDir(), "log")); } catch (Throwable t) {}
        int r = IspProfiles.result(text);
        ++ispPolls;
        if (IspProfiles.resend(text, ispPolls, ispResends)) {    // the keep-alive loop was still letting go of the shell
            ispResends++; ispPolls = 0;
            try { NativeShell.exec(ispCmd); } catch (Throwable t) {}
            handler.postDelayed(ispPoll, ISP_POLL_MS); return;
        }
        if (IspProfiles.keepWaiting(text, ispPolls)) { handler.postDelayed(ispPoll, ISP_POLL_MS); return; }
        ispRunning = false;
        ispFailed = r != IspProfiles.R_OK && r != IspProfiles.R_OFF;
        log(r == IspProfiles.R_OK || r == IspProfiles.R_OFF ? CardLog.INFO : CardLog.FAIL,
                "isp " + (ispRunningLook == null ? "off" : ispRunningLook.toString()) + ": " + (text == null ? "no log" : text.trim().replace('\n', ' ')));
        String msg = null;
        switch (r) {
            case IspProfiles.R_OK:
                syncState();
                break;
            case IspProfiles.R_OFF: break;
            case IspProfiles.R_REFUSED: { String[] no = IspBodies.refusal(IspProfiles.resultLine(text)); msg = Lang.t(no[0], no[1]); break; }
            case IspProfiles.R_MISMATCH: msg = Lang.t("isp_mismatch"); break;
            case IspProfiles.R_PENDING: msg = Lang.t("isp_no_root"); break;
            default: msg = Lang.t("isp_error", String.valueOf(IspProfiles.resultLine(text)));
        }
        if (msg != null) showToast(msg, 5000);
        if (ispQueued) { ispQueued = false; ispSync(true); }
        if (lutQueued) { lutQueued = false; lutSync(true); }
    }

    // ------------------------------------------------------------ the 3D LUT: the root helper writes the staged cube, mixer, tone and grade (LutLook)

    /** where the helper keeps the camera's own table (orig0.bin, which must survive a power cycle) and reads the table to add from */
    private File lutDir() {
        File isp = BootReceiver.dir();
        return isp != null ? new File(isp.getParentFile(), "LUT") : new File(getFilesDir(), "lut");
    }

    /** where test builds kept the mix before look.txt */
    private File oldMixFile() { return new File(lutDir(), "mix.txt"); }

    /** brings the LUT to the staged look, like ispSync does for the profile; {@code now} false waits for the steps to stop */
    private void lutSync(boolean now) {
        handler.removeCallbacks(lutApplySoon);
        if (lutTest != null || chart != null) return;            // they own the LUT until they end, which syncs again
        LutLook want = Params.lut(edit, editCube), have = lutLive != null ? lutLive : LutLook.NONE;
        if (!lutForce && want.equals(have)) { lutUnseen = false; return; }
        if (!now) { handler.postDelayed(lutApplySoon, LUT_SETTLE_MS); return; }
        if (lutRunning || ispRunning || probeCmd != null || lutTestBusy || chartBusy || selfBusy) { lutQueued = true; return; }   // the shell runs one command at a time
        lutApply(want);
    }

    private void lutApply(LutLook want) {
        lutForce = false;
        File dir = lutDir(), log = new File(dir, "log");
        String helper = getApplicationInfo().nativeLibraryDir + "/librlisp.so";
        String cmd = IspProfiles.command(helper, "lutmix", dir.getPath());
        try {
            if (cmd == null) throw new IllegalStateException("command too long");
            if (!dir.isDirectory() && !dir.mkdirs()) throw new IllegalStateException("cannot create " + dir);
            writeBody(dir);
            FileOutputStream o = new FileOutputStream(new File(dir, "lut.bin"));
            try { o.write(want.delta()); } finally { o.close(); }
            log.delete();
            lutUnsure();
            NativeShell.exec(cmd);
        } catch (Throwable t) {
            log(CardLog.FAIL, "lut: " + t);
            lutLive = want;                                      // not tried again until the rows change
            showToast(Lang.t("isp_error", String.valueOf(t.getMessage())), 0);
            return;
        }
        lutRunning = true; lutRunningLook = want; lutBefore = lutLive; lutLive = want; lutPolls = 0; lutResends = 0; lutCmd = cmd;
        handler.postDelayed(lutPoll, ISP_POLL_MS);
    }

    /** a write into the LUT is about to start: what it holds is not known until {@link #lutAnswered} */
    private void lutUnsure() {
        lutKnown = lutConfirmed();
        lutOn().edit().putString(LutOn.KEY, LutOn.kept(bootId(), LutOn.UNSURE)).commit();
    }

    /** the helper answered the write of {@code want}: for {@link ProfileLog}, which tells Studio the look photos have */
    private void lutAnswered(String log, LutLook want) {
        if (lutTest != null || chart != null) return;            // theirs is on the way in
        String on = LutOn.after(log, want, lutKnown);
        SharedPreferences.Editor e = lutOn().edit();
        if (on == null) e.remove(LutOn.KEY); else e.putString(LutOn.KEY, LutOn.kept(bootId(), on));
        e.commit();
    }

    /** what was confirmed since the camera last started; null for nothing */
    private String lutConfirmed() { return LutOn.confirmed(lutOn().getString(LutOn.KEY, null), bootId()); }
    private SharedPreferences lutOn() { return getSharedPreferences(LutOn.PREFS, MODE_PRIVATE); }
    private String lutKnown;                                    // what was known before the write now running

    private void lutCheck() {
        String text = null;
        try { text = readSmall(new File(lutDir(), "log")); } catch (Throwable t) {}
        int r = IspProfiles.result(text);
        ++lutPolls;
        if (IspProfiles.resend(text, lutPolls, lutResends)) {
            lutResends++; lutPolls = 0;
            try { NativeShell.exec(lutCmd); } catch (Throwable t) {}
            handler.postDelayed(lutPoll, ISP_POLL_MS); return;
        }
        if (IspProfiles.keepWaiting(text, lutPolls)) { handler.postDelayed(lutPoll, ISP_POLL_MS); return; }
        lutRunning = false;
        lutAnswered(text, lutRunningLook);
        String line = IspProfiles.resultLine(text);
        lutUnseen = "LUT NOTRIGGER".equals(line);
        if (r == IspProfiles.R_OK || lutUnseen) lutTestMark().delete();   // both: the table is written
        if (onPage()) render();
        log(r == IspProfiles.R_OK ? CardLog.INFO : CardLog.FAIL, "lut " + lutRunningLook + ": " + (text == null ? "no log" : text.trim().replace('\n', ' ')));
        if (chartLeft.there && chart == null) {
            lutLive = chartAnswered(chartLeft.answer(text)) ? lutRunningLook : lutBefore;
        } else if (r != IspProfiles.R_OK) {
            lutLive = lutBefore;                                 // the picture did not take it: tried again at the next step
            boolean adobe = LutTest.adobeRgb(line, colorSpace());
            // Reset on a body the mixer never touched: nothing to undo. In AdobeRGB a mix written in sRGB is still there
            if (lutRunningLook.neutral() && line != null && line.startsWith("LUT REFUSE")
                    && !(adobe && lutBefore != null && !lutBefore.neutral())) lutLive = lutRunningLook;
            else if (!"LUT NOTRIGGER".equals(line)) {             // that one: live view not running, or a body that shows it after a power cycle
                showToast(r == IspProfiles.R_PENDING ? Lang.t("isp_no_root") : adobe ? Lang.t("lut_adobergb")
                        : Lang.t("isp_error", String.valueOf(line)), adobe ? 8000 : 5000);
                lutLive = lutRunningLook;
            }
        }
        if (lutQueued) { lutQueued = false; lutSync(true); }
        if (ispQueued) { ispQueued = false; ispSync(true); }     // the profile waited for the shell
    }

    /**
     * Leaving the app: puts the LUT back to the stored look when a browsed recipe's is on it. Waited for here, as the
     * app's pollers stop with it and the shell runs one command at a time: first any apply still running, then ours.
     */
    private void lutRestore() {
        handler.removeCallbacks(lutApplySoon); handler.removeCallbacks(lutPoll); lutQueued = false;
        if (chartLeft.there) { chartRestore(); return; }
        if (lutTest != null) return;                             // the test's mix stays: a cold start may be its next step
        if (lutRunning) lutWait();
        lutRunning = false;
        LutLook want = lutStored != null ? lutStored : LutLook.NONE, have = lutLive != null ? lutLive : LutLook.NONE;
        if (want.equals(have)) return;
        lutApply(want);
        handler.removeCallbacks(lutPoll);
        if (lutRunning) lutWait();
        lutRunning = false;
    }

    /** waits up to 2 s for the running helper's answer, and logs it */
    private void lutWait() {
        String text = null;
        for (int i = 0; i < 20; i++) {
            try { text = readSmall(new File(lutDir(), "log")); } catch (Throwable t) {}
            if (IspProfiles.resultLine(text) != null) break;
            try { Thread.sleep(100); } catch (InterruptedException e) { break; }
        }
        lutAnswered(text, lutRunningLook);
        int r = IspProfiles.result(text);
        log(r == IspProfiles.R_OK ? CardLog.INFO : CardLog.FAIL, "lut on leaving " + lutRunningLook + ": " + (text == null ? "no log" : text.trim().replace('\n', ' ')));
        if (r != IspProfiles.R_OK && !"LUT NOTRIGGER".equals(IspProfiles.resultLine(text))) lutLive = lutBefore;
    }

    // ------------------------------------------------------------ colour mixer test (developer menu): LutTest decides, this runs it
    /** the kernel's id for this boot: another one at the next opening means the camera started cold (battery out) */
    static String bootId() {
        try { String s = readSmall(new File("/proc/sys/kernel/random/boot_id")); return s == null ? "" : s.trim(); } catch (Throwable t) { return ""; }
    }

    /** the camera's own two tables, kept by the helper's pptry until its ppback answers */
    private File ppOriginal() { return new File(ispDir(), "pporig.bin"); }

    /** on the card while the mixer test's photo mix may be in the camera: the LUT outlives the app and a power-off */
    private File lutTestMark() { return new File(lutDir(), "testmix"); }

    private File lutTestFile() { return new File(lutDir(), LutTest.FILE); }

    private void startLutTest() {
        if (lutTest != null) { lutTestStep(); return; }
        if (!previewOk) { showToast(Lang.t("lut_test_no_preview"), 5000); return; }
        // found out now, not after three minutes: no LUT in AdobeRGB, and Sony's own profile would hide the test's
        if (LutTest.adobeRgb("LUT REFUSE owner", colorSpace()) && !IspBodies.liveViewApart(ispModel, ispFw)) { showToast(Lang.t("lut_adobergb"), 8000); return; }
        if (Params.asksPictureProfileOff(cur)) { openPrompt(P_PP, Params.PP_DEFAULT); return; }
        lutTest = new LutTest(); lutTestReported = false;
        lutTest.profile = IspBodies.testsProfile(ispModel, ispFw);   // one sitting, one report for both
        lutTest.photoMixer = IspBodies.liveViewApart(ispModel, ispFw);
        new File(lutDir(), "trigger").delete();                 // found again: an old answer must not decide this one
        log(CardLog.LUTTEST, "start  ·  " + IspBodies.bodyFile(ispModel, ispFw).trim().replace('\n', ' '));
        lutTestStep();
    }

    /** an opening: a test waiting for a cold start goes on, one cut short by leaving the app shows its step again */
    private void resumeLutTest() {
        if (lutTest == null && ppOriginal().exists()) {           // the app was closed with the test's profile on
            lutTest = LutTest.undoProfile(); lutTestReported = false;
            log(CardLog.LUTTEST, "the test's profile may still be on: putting the camera's picture back");
        }
        if (lutTest == null) {
            File f = lutTestFile();
            String s = null;
            try { s = readSmall(f); } catch (Throwable t) {}
            if (s == null) return;
            if (LutTest.format(s) > LutTest.FORMAT) { showToast(Lang.t("lut_test_newer"), 6000); return; }   // left alone
            lutTest = LutTest.parse(s); lutTestReported = false;
            if (lutTest == null) { f.delete(); return; }
        }
        if (lutTest.kept()) log(CardLog.LUTTEST, lutTest.opened(bootId()));
        if (!lutTestBusy) lutTestStep();
    }

    /**
     * The app is left with the test's profile on: the camera's own picture goes back now, or every photo until the next
     * opening would be S-Log3. That opening makes sure of it once more ({@link #resumeLutTest}) and ends the test.
     */
    private void leaveLutTestProfile() {
        if (!ppOriginal().exists() && (lutTest == null || lutTest.step != LutTest.PP_TRY)) return;   // on its way in counts too
        handler.removeCallbacks(lutTestPoll); handler.removeCallbacks(lutTestRetry);
        lutTest = null; lutTestBusy = false;
        if (promptOpen && promptKind == P_LUT) closePrompt();
        try {
            String cmd = IspProfiles.command(getApplicationInfo().nativeLibraryDir + "/librlisp.so", "ppback", ispDir().getPath());
            if (cmd != null) NativeShell.exec(cmd);
            log(CardLog.LUTTEST, "left with the test's profile on: putting the camera's picture back");
        } catch (Throwable t) { log(CardLog.FAIL, "lut test: " + t); }
    }

    /** shows or runs the test's current step */
    private void lutTestStep() {
        LutTest t = lutTest;
        if (t == null) return;
        switch (t.todo()) {
            case LutTest.DO_RUN:
                if (promptOpen && promptKind == P_LUT) closePrompt();
                showToast(Lang.t("lut_test_working"), 0);
                lutTestRun();
                return;
            case LutTest.DO_SHOOT: lutTestShoot(); return;
            case LutTest.DO_FINISH: endLutTest(); return;
            case LutTest.DO_WAIT_POWER:
                t.boot = bootId();
                saveLutTest();
                break;
            default:
                if (t.step == LutTest.DONE && !lutTestReported) {
                    lutTestReported = true;
                    lutTestFile().delete();
                    log(CardLog.LUTTEST, "summary  ·  " + t.summary());
                    saveReport();                                // the owner's one file to send
                }
        }
        handler.removeCallbacks(hideToast); toast.setVisibility(View.GONE);
        if (menuOpen) closeMenu();
        openPrompt(P_LUT, 0);
    }

    private void saveLutTest() {
        try {
            File d = lutDir(); d.mkdirs();
            FileOutputStream o = new FileOutputStream(lutTestFile());
            try { o.write(lutTest.text().getBytes("US-ASCII")); } finally { o.close(); }
        } catch (Throwable t) { log(CardLog.FAIL, "lut test: " + t); }
    }

    private void lutTestAnswer(int opt) {
        LutTest t = lutTest;
        if (t == null) return;
        if (t.todo() == LutTest.DO_WAIT_POWER) { lutTestMenu(); return; }   // its one option: stop
        String line = t.answer(opt);
        if (line != null) log(CardLog.LUTTEST, line);
        if (t.found >= 0) writeTrigger(t.found); else new File(lutDir(), "trigger").delete();   // a candidate dropped at "is it back?" is no trigger
        lutTestStep();
    }

    /** MENU, or Stop: the camera's own table back, then out */
    private void lutTestMenu() {
        LutTest t = lutTest;
        if (t == null || lutTestBusy) return;                    // a command in flight: its answer belongs to its own step
        if (t.step == LutTest.DONE || t.step == LutTest.ASK_START) { t.step = LutTest.ENDED; lutTestStep(); return; }
        log(CardLog.LUTTEST, "stopped at " + LutTest.name(t.step));
        t.stop(); lutTestStep();
    }

    private void writeTrigger(int n) {
        try {
            FileOutputStream o = new FileOutputStream(new File(lutDir(), "trigger"));
            try { o.write(String.valueOf(n).getBytes("US-ASCII")); } finally { o.close(); }
        } catch (Throwable x) { log(CardLog.FAIL, "lut trigger: " + x); }
    }

    /** the time a photo gets to reach the card before the test goes on */
    private static final int PP_PHOTO_MS = 6000;

    /** a photo, plain or with the test's profile on: the owner sends both, since a photo may take another route than live view */
    private void lutTestShoot() {
        lutTestBusy = true;
        showToast(Lang.t("lut_test_working"), 0);
        if (lutTest.step == LutTest.MIX_SHOOT)                   // live view gets a few frames with the new table first
            handler.postDelayed(new Runnable() { @Override public void run() { lutTestShot(); } }, MIX_SETTLE_MS);
        else lutTestShot();
    }

    private static final int MIX_SETTLE_MS = 3000;

    private void lutTestShot() {
        if (lutTest == null || lutTest.todo() != LutTest.DO_SHOOT) { lutTestBusy = false; return; }
        boolean ok = true;
        try {
            shoot(lutTest.step == LutTest.PP_PLAIN ? "plain, before the picture profile test"
                    : lutTest.step == LutTest.MIX_SHOOT ? "colour mixer test" : "picture profile test");
        } catch (Throwable x) { ok = false; }
        final boolean taken = ok;
        handler.postDelayed(new Runnable() { @Override public void run() {
            cancelCapture(); resumePreview();
            lutTestBusy = false;
            if (lutTest == null || lutTest.todo() != LutTest.DO_SHOOT) return;
            log(CardLog.LUTTEST, lutTest.shot(taken));
            lutTestStep();
        } }, PP_PHOTO_MS);
    }

    private void lutTestRun() {
        LutTest t = lutTest;
        if (t == null) return;
        if (lutRunning || ispRunning || probeCmd != null) { handler.postDelayed(lutTestRetry, 300); return; }   // one command at a time
        File dir = lutTestDir(t), log = new File(dir, "log");
        String helper = getApplicationInfo().nativeLibraryDir + "/librlisp.so";
        String cmd = IspProfiles.command(helper, t.op(), dir.getPath());
        try {
            if (cmd == null) throw new IllegalStateException("command too long");
            if (t.arg() != null) cmd += " " + t.arg();
            if (!dir.isDirectory() && !dir.mkdirs()) throw new IllegalStateException("cannot create " + dir);
            writeBody(dir);
            if (t.onProfile()) markLiveView(dir);
            FileOutputStream o = new FileOutputStream(new File(dir, t.onProfile() ? "profile.bin" : "lut.bin"));
            try { o.write(t.onProfile() ? IspProfiles.encode(LutTest.look()) : LutMix.delta(t.mix())); } finally { o.close(); }
            if (t.step == LutTest.MIX_ON) {
                FileOutputStream m = new FileOutputStream(lutTestMark());
                try { m.write("format: 1\n".getBytes("US-ASCII")); } finally { m.close(); }
            }
            log.delete();
            if (!t.onProfile()) lutUnsure();
            NativeShell.exec(cmd);
        } catch (Throwable x) {
            log(CardLog.LUTTEST, t.result("ERR " + x));
            lutTestStep();
            return;
        }
        lutTestBusy = true; lutTestPolls = 0; lutTestResends = 0; lutTestCmd = cmd;
        handler.postDelayed(lutTestPoll, ISP_POLL_MS);
    }

    /** where the running step's helper reads and writes: the profile's folder, the mixer's, or one in the app's storage */
    private File lutTestDir(LutTest t) { return t.onProfile() ? ispDir() : t.offCard() ? new File(getFilesDir(), "luttest") : lutDir(); }

    private void lutTestCheck() {
        String text = null;
        try { text = readSmall(new File(lutTest == null ? lutDir() : lutTestDir(lutTest), "log")); } catch (Throwable x) {}
        ++lutTestPolls;
        if (IspProfiles.resend(text, lutTestPolls, lutTestResends, lutTest == null ? IspProfiles.RESENDS : lutTest.resends())) {
            lutTestResends++; lutTestPolls = 0;
            try { NativeShell.exec(lutTestCmd); } catch (Throwable x) {}
            handler.postDelayed(lutTestPoll, ISP_POLL_MS); return;
        }
        if (IspProfiles.keepWaiting(text, lutTestPolls)) { handler.postDelayed(lutTestPoll, ISP_POLL_MS); return; }
        lutTestBusy = false;
        if (lutTest == null) return;
        String line = IspProfiles.resultLine(text);
        if (lutTest.step == LutTest.PP_BACK && line != null) ppOriginal().delete();   // answered: not asked again at the next opening
        lutTest.adobeRgb = LutTest.adobeRgb(line, colorSpace());
        log(CardLog.LUTTEST, lutTest.result(line) + "  ·  " + (text == null ? "no log" : text.trim().replace('\n', ' ')));
        lutTestStep();
    }

    /** the test is over: the LUT goes back to the staged look (on a body with a trigger now, at once) */
    private void endLutTest() {
        boolean stopped = lutTest != null && lutTest.step == LutTest.ENDED && !lutTestReported;
        boolean profiled = lutTest != null && lutTest.profile;
        lutTest = null; lutTestBusy = false;
        handler.removeCallbacks(lutTestPoll); handler.removeCallbacks(lutTestRetry);
        lutTestFile().delete();
        if (promptOpen && promptKind == P_LUT) closePrompt();
        handler.removeCallbacks(hideToast); toast.setVisibility(View.GONE);
        if (stopped) showToast(Lang.t("lut_test_stopped"), 4000);
        lutLive = LutLook.NONE; lutForce = true; lutSync(true);
        if (profiled) { ispKnown = false; ispSync(true); }       // the test took the profile off: the recipe's goes back on
        render();
    }

    // ------------------------------------------------------------ colour chart shots (developer menu): LutChart decides, this runs it
    private File chartMarkFile() { return new File(lutDir(), LutChart.MARK); }

    /** an opening: a run that never got to put the look back (a crash, the battery out) left its mark on the card */
    private void findChartMark() {
        String s = null;
        handler.removeCallbacks(chartUndo);
        try { s = readSmall(chartMarkFile()); } catch (Throwable t) {}
        if (!LutChart.ours(s, ispModel)) return;
        log(CardLog.CHART, "a test table may still be in the camera: putting the look back");
        chartLeft.begin(); chartMsg = null;
        lutLive = LutLook.NONE; lutForce = true;                 // whatever is in there, the stored look goes over it
    }

    /** the camera menu's Color Space as its parameters give it: "standard" (sRGB) or "expanded" (AdobeRGB); null when not told */
    private String colorSpace() { try { return camera == null ? null : camera.getParameters().get("color-space"); } catch (Throwable t) { return null; } }
    private String flatParams() { try { return camera == null ? null : camera.getParameters().flatten(); } catch (Throwable t) { return null; } }

    /** what stops the run before it starts, said on screen; false when nothing does */
    private boolean chartRefused() {
        if (shotsRefused()) return true;
        String unfit = LutChart.unfit(flatParams());
        if (unfit != null) { showToast(Lang.t("chart_unfit", unfit), 0); return true; }
        return false;
    }

    /** the same, whatever the exposure is set to */
    private boolean shotsRefused() {
        if (chartLeft.there) { showToast(Lang.t("chart_restoring"), 0); chartLeft.tries = 0; lutForce = true; lutSync(true); return true; }   // the last run's table first
        String why = camera == null || !previewOk ? "no live view" : cardRoot() == null ? "no memory card" : CardGuard.blocked() ? "this card takes no new files"
                : Params.asksPictureProfileOff(cur) ? "a Picture Profile is on in the camera's menu" : null;
        if (why != null) { showToast(LutChart.failed(why, 0), 0); return true; }
        String old = null;
        try { old = readSmall(new File(CardLog.reportDir(cardRoot()), LutChart.FILE)); } catch (Throwable t) {}
        if (old != null && LutChart.format(old) > LutChart.FORMAT) { showToast(Lang.t("chart_newer", LutChart.FILE), 6000); return true; }   // left alone
        return false;
    }

    private void startChart() { if (!running && lutTest == null && !chartRefused()) openPrompt(P_CHART, 0); }

    private void runChart() {
        if (chartRefused()) return;                              // the dial may have moved under the question
        try {
            File f = chartMarkFile();
            f.getParentFile().mkdirs();
            CardGuard.ensure(f);
            FileOutputStream o = new FileOutputStream(f);
            try { o.write(LutChart.mark(ispModel).getBytes("US-ASCII")); o.getFD().sync(); } finally { o.close(); }
        } catch (Throwable t) { chartMarkFile().delete(); showToast(LutChart.failed(String.valueOf(t.getMessage()), 0), 0); return; }
        chart = new LutChart(); chartLeft.begin(); running = true;
        chartEdit = edit.clone(); chartCube = editCube; chartFlat = null;
        LutChart.neutral(edit); editCube = null;
        log(CardLog.CHART, "start  ·  " + IspBodies.bodyFile(ispModel, ispFw).trim().replace('\n', ' ') + "  ·  settle " + settleMs() + " ms");
        applyPreview(); render();
        if (!previewOk) chart.stop("the camera refused the settings: " + previewErr);
        else try {
            Map<String, String> wanted = Params.preview(edit), got = new java.util.HashMap<String, String>();
            Camera.Parameters p = camera.getParameters();
            for (String k : wanted.keySet()) got.put(k, p.get(k));
            String bad = LutChart.notKept(wanted, got);
            if (bad != null) chart.stop("the camera kept " + bad);
        } catch (Throwable t) { chart.stop(String.valueOf(t)); }
        ispSync(true);                                           // the picture profile out, now rather than in a moment
        chartStep();
    }

    /** the run's next move: a helper command, the shutter after the settle delay, or the end */
    private void chartStep() {
        handler.removeCallbacks(chartNext);
        if (chart == null) return;
        if (chart.step == LutChart.END) { endChart(false); return; }
        if (ispQueued && !ispRunning && !lutRunning && probeCmd == null) { ispQueued = false; ispSync(true); }
        if (ispRunning || lutRunning || probeCmd != null) { handler.postDelayed(chartNext, 300); return; }   // one command at a time
        if (ispFailed) { chart.stop("the picture profile did not go off"); endChart(false); return; }
        showToast(chart.progress(), 0);
        if (chart.step == LutChart.SHOOT) { handler.postDelayed(chartFire, settleMs()); return; }
        if (chart.tries > 0) resumePreview();
        File dir = lutDir(), log = new File(dir, "log");
        String cmd = IspProfiles.command(getApplicationInfo().nativeLibraryDir + "/librlisp.so", chart.op(), dir.getPath());
        try {
            if (cmd == null) throw new IllegalStateException("command too long");
            if (chart.arg() != null) cmd += " " + chart.arg();
            if (!chartMarkFile().exists()) throw new IllegalStateException("the card lost " + LutChart.MARK);   // no table without the way back
            writeBody(dir);
            boolean clear = chart.step == LutChart.CLEAR;
            File table = new File(dir, clear ? "lut.bin" : LutChart.TABLE_FILE);
            CardGuard.ensure(table);
            FileOutputStream o = new FileOutputStream(table);
            try { o.write(clear ? LutLook.NONE.delta() : LutChart.table(chart.shot)); } finally { o.close(); }
            log.delete();
            lutUnsure();
            NativeShell.exec(cmd);
        } catch (Throwable t) { chart.stop(String.valueOf(t.getMessage())); endChart(false); return; }
        chartBusy = true; chartPolls = 0; chartResends = 0; chartCmd = cmd;
        handler.postDelayed(chartPoll, ISP_POLL_MS);
    }

    /** the helper's log: its answer, another look a little later, or the command again when the shell dropped it */
    private void chartCheck() {
        String text = null;
        try { text = readSmall(new File(lutDir(), "log")); } catch (Throwable t) {}
        ++chartPolls;
        if (IspProfiles.resend(text, chartPolls, chartResends) && chart != null) {   // after a stop, never again
            chartResends++; chartPolls = 0;
            try { NativeShell.exec(chartCmd); } catch (Throwable t) {}
            handler.postDelayed(chartPoll, ISP_POLL_MS); return;
        }
        if (IspProfiles.keepWaiting(text, chartPolls)) { handler.postDelayed(chartPoll, ISP_POLL_MS); return; }
        chartBusy = false;
        if (chart == null) { lutQueued = false; lutForce = true; lutSync(true); return; }   // stopped meanwhile: the way back was waiting for the shell
        log(CardLog.CHART, (chart.step == LutChart.CLEAR ? "clear" : LutChart.SHOTS[chart.shot]) + ": " + (text == null ? "no log" : text.trim().replace('\n', ' ')));
        chart.answer(text);
        if (chart.step == LutChart.END) endChart(false);
        else handler.postDelayed(chartNext, chart.tries > 0 ? LutChart.RETRY_MS : 0);
    }

    private void chartShoot() {
        if (chart == null || chart.step != LutChart.SHOOT) return;
        chartFlat = flatParams();
        String unfit = LutChart.unfit(chartFlat);                // the dial still turns while the keys are held off
        if (unfit != null) { chart.stop(unfit); endChart(false); return; }
        try { TransferMode.autoPowerOff(this, false); } catch (Throwable t) {}   // nobody presses a key for minutes
        chartBefore = photos(new File(cardRoot(), "DCIM"));
        try { shoot("chart " + (chart.shot + 1) + ", " + LutChart.SHOTS[chart.shot]); }
        catch (Throwable t) { chart.stop("shutter: " + t.getMessage()); endChart(false); return; }
        chartPhotoPolls = 0; chartPhotoLength = -1;
        handler.postDelayed(chartPhoto, DevTools.SHUTTER_MS);
    }

    /** the photo the shutter took, once its file has stopped growing; then the next table */
    private void chartFindPhoto() {
        if (chart == null || chart.step != LutChart.SHOOT) return;
        if (chartPhotoPolls == 0) cancelCapture();               // the shutter key's release
        List<String> added = QrScan.added(chartBefore, photos(new File(cardRoot(), "DCIM")));
        long length = 0;
        for (String p : added) length += new File(p).length();
        if ((length <= 0 || length != chartPhotoLength) && ++chartPhotoPolls < SCAN_POLLS) {
            chartPhotoLength = length; handler.postDelayed(chartPhoto, SCAN_POLL_MS); return;
        }
        chart.photo(added, String.valueOf(cardRoot()));
        writeChart();
        if (chart.step == LutChart.END) { endChart(false); return; }
        resumePreview();
        handler.postDelayed(chartNext, LutChart.RETRY_MS);       // the camera rebuilds nothing right after a capture
    }

    /** CHART.TXT, after every photo: which file is which table's */
    private boolean writeChart() {
        try {
            CardLog.replace(CardLog.reportDir(cardRoot()), LutChart.FILE,
                    chart.manifest(CardLog.now(), versionName(), ispModel, ispFw, settleMs(), chartFlat));
            return true;
        } catch (Throwable t) { log(CardLog.FAIL, LutChart.FILE + ": " + t); chart.stop(LutChart.FILE + ": " + t.getMessage()); return false; }
    }

    /**
     * The only way out of a run, however it ends: the staged look back, and the LUT brought to it over the test table.
     * {@code leaving}: from onPause, whose lutRestore does the LUT and waits for it.
     */
    private void endChart(boolean leaving) {
        LutChart c = chart;
        boolean listed = c.shot == 0 || writeChart();
        chart = null; running = false;
        handler.removeCallbacks(chartNext); handler.removeCallbacks(chartFire); handler.removeCallbacks(chartPhoto);
        cancelCapture(); resumePreview();
        new File(lutDir(), LutChart.TABLE_FILE).delete();        // a load the shell gets to late finds nothing to load
        log(CardLog.CHART, "ended  ·  " + c.shot + " photos" + (c.error == null ? "" : "  ·  " + c.error));
        try { TransferMode.autoPowerOff(this, true); } catch (Throwable t) {}
        System.arraycopy(chartEdit, 0, edit, 0, N); editCube = chartCube;
        chartLeft.begin(); chartMsg = listed ? c.ending() : LutChart.failed(LutChart.FILE + " could not be written", c.shot);
        lutLive = LutLook.NONE; lutForce = true;
        applyPreview();
        if (leaving) return;
        showToast(Lang.t("chart_restoring"), 0);
        lutSync(true);
        render();
    }

    /** what an answer means for a leftover test table: gone (true), tried again in a moment, or said on screen that it stays */
    private boolean chartAnswered(int answer) {
        if (answer == LutChart.Leftover.GONE) {
            if (!chartMarkFile().delete() && chartMarkFile().exists()) log(CardLog.FAIL, LutChart.MARK + " could not be deleted");
            log(CardLog.CHART, "the look is back, no test table left");
            showToast(chartMsg != null ? chartMsg : Lang.t("chart_restored"), chartMsg != null ? 0 : 6000);
            chartMsg = null;
            return true;
        }
        lutForce = true;                                         // the next change tries too, and so does the next opening
        if (answer == LutChart.Leftover.AGAIN) handler.postDelayed(chartUndo, LutChart.RETRY_MS);
        else showToast(Lang.t("chart_not_restored"), 0);
        return false;
    }

    /** how long leaving the app waits for the look to be back over a test table: normally well under a second */
    private static final int CHART_LEAVE_MS = 6000;

    /** Leaving the app with a test table in the camera: the stored look over it, waited for here. Unconfirmed, the mark stays for the next opening */
    private void chartRestore() {
        handler.removeCallbacks(chartUndo); handler.removeCallbacks(chartPoll);
        long until = SystemClock.uptimeMillis() + CHART_LEAVE_MS;
        if (chartBusy || lutRunning) chartWait(null, until);     // the shell drops a command sent while another runs
        chartBusy = false; lutRunning = false;
        while (chartLeft.there && SystemClock.uptimeMillis() < until) {
            lutApply(lutStored != null ? lutStored : LutLook.NONE);
            handler.removeCallbacks(lutPoll);
            if (!lutRunning) break;
            String text = chartWait(lutCmd, until);
            lutRunning = false;
            lutAnswered(text, lutRunningLook);
            log(CardLog.CHART, "on leaving: " + (text == null ? "no log" : text.trim().replace('\n', ' ')));
            if (chartLeft.answer(text) != LutChart.Leftover.GONE) { lutLive = LutLook.NONE; continue; }
            if (!chartMarkFile().delete() && chartMarkFile().exists()) log(CardLog.FAIL, LutChart.MARK + " could not be deleted");
        }
        chartMsg = null;
    }

    /** the running helper's log once it has answered, or as it is at {@code until}; a command that never started ({@code cmd}, null: do not) is sent again each second */
    private String chartWait(String cmd, long until) {
        String text = null;
        for (int i = 1; SystemClock.uptimeMillis() < until; i++) {
            try { Thread.sleep(100); } catch (InterruptedException e) { break; }
            try { text = readSmall(new File(lutDir(), "log")); } catch (Throwable t) {}
            if (IspProfiles.resultLine(text) != null) break;
            if (text != null || i % 10 != 0) continue;
            if (cmd == null) break;                              // dropped by the shell, and not wanted any more
            try { NativeShell.exec(cmd); } catch (Throwable t) {}
        }
        return text;
    }

    /** the helper's body file in {@code dir}: which model and firmware this is, so it picks its row of bodies.h */
    private void writeBody(File dir) throws java.io.IOException {
        FileOutputStream o = new FileOutputStream(new File(dir, "body"));
        try { o.write(IspBodies.bodyFile(ispModel, ispFw).getBytes("US-ASCII")); } finally { o.close(); }
    }

    /** where the bug report's probe runs: its own folder, so its log never mixes with the loop's or the app's */
    private static File probeDir() {
        File d = BootReceiver.dir();
        return d == null ? null : new File(d, "PROBE");
    }

    /**
     * polls (of 250 ms) the probe gets (120 s): a body with no usable row scans all its RAM, and the 3D LUT census reads
     * av-cam's RAM through /dev/mem, which on an A6000 takes tens of seconds a pass
     */
    private static final int PROBE_POLLS = 480;

    /**
     * Starts the read-only probe the bug report carries (rlisp probe: which row this camera is, where av-cam sits, the
     * live tables); false when it cannot run now, and the report goes without a fresh one.
     */
    private boolean startProbe() {
        File dir = probeDir();
        if (dir == null || ispRunning || chartBusy) return false;   // the shell runs one command at a time
        String cmd = IspProfiles.command(getApplicationInfo().nativeLibraryDir + "/librlisp.so", "probe", dir.getPath());
        if (cmd == null) return false;
        try {
            dir.mkdirs();
            writeBody(dir);
            new File(dir, "log").delete();
            new File(dir, "lut").delete();                      // the census is the probe's, never an older one
            new File(dir, "lut.new").delete();
            // a token per request: a resent probe whose request was already answered exits without touching the files
            FileOutputStream req = new FileOutputStream(new File(dir, "req"));
            try { req.write(Long.toString(System.currentTimeMillis()).getBytes("US-ASCII")); } finally { req.close(); }
            NativeShell.exec(cmd);
        } catch (Throwable t) { log(CardLog.FAIL, "probe: " + t); return false; }
        probeCmd = cmd; probePolls = 0; probeResends = 0;
        showToast(Lang.t("report_probing"), 0);
        handler.postDelayed(probePoll, ISP_POLL_MS);
        return true;
    }

    private void probeCheck() {
        String text = null;
        try { text = readSmall(new File(probeDir(), "log")); } catch (Throwable t) {}
        ++probePolls;
        if (IspProfiles.resend(text, probePolls, probeResends)) {
            probeResends++; probePolls = 0;
            try { NativeShell.exec(probeCmd); } catch (Throwable t) {}
            handler.postDelayed(probePoll, ISP_POLL_MS); return;
        }
        if (IspProfiles.result(text) == IspProfiles.R_PENDING && probePolls < PROBE_POLLS) { handler.postDelayed(probePoll, ISP_POLL_MS); return; }
        probeCmd = null;
        writeReport();
        if (ispQueued) { ispQueued = false; ispSync(true); }
        if (lutQueued) { lutQueued = false; lutSync(true); }
    }

    /** state.bin (stock matrix + the matrix last written) to the card, for the boot / keep-alive loop */
    private void syncState() { copyState(ispDir(), BootReceiver.dir()); }

    /** the loop may have written the matrix since: its state.bin is the newest, or the app takes our matrix for stock */
    private void pullState() { copyState(BootReceiver.dir(), ispDir()); }

    private static void copyState(File from, File to) {
        try {
            if (from == null || to == null) return;
            File src = new File(from, "state.bin");
            if (!src.exists()) return;
            to.mkdirs();
            FileInputStream in = new FileInputStream(src);
            try {
                FileOutputStream out = new FileOutputStream(new File(to, "state.bin"));
                try { byte[] buf = new byte[512]; int n; while ((n = in.read(buf)) > 0) out.write(buf, 0, n); }
                finally { out.close(); }
            } finally { in.close(); }
        } catch (Throwable ignored) {}
    }

    /** a short text file the app may read, whole; null when it is not there */
    private static String readSmall(File f) throws java.io.IOException {
        if (!f.exists()) return null;
        FileInputStream in = new FileInputStream(f);
        try {
            byte[] b = new byte[CustomRecipes.MAX_BYTES]; int n = 0, r;
            while (n < b.length && (r = in.read(b, n, b.length - n)) > 0) n += r;
            return new String(b, 0, n, "UTF-8");
        } finally { in.close(); }
    }

    // ------------------------------------------------------------ Transfer to phone (app menu): a page that serves the card over Wi-Fi
    /**
     * the camera's hotspot and the server up, the page showing how it goes — refreshed by every event and once a second.
     * {@code sync} opens it as Sync recipes: the link is the same one, the page says where recipes go on the phone
     */
    private void openTransfer(boolean sync) {
        transferSync = sync;
        if (transfer == null) transfer = new TransferMode(this, transferModel(), new Logger() {
            public void info(String msg) { log(CardLog.TRANSFER, msg); }
            public void error(String msg, Throwable t) { log(CardLog.TRANSFER, msg + ": " + t); }
        }, new TransferMode.Listener() {
            public void changed() { if (menuOpen && menuPage == PAGE_TRANSFER) renderMenu(); }
        });
        menuPage = PAGE_TRANSFER;
        transfer.start();
        renderMenu();
    }

    /** server, hotspot and Wi-Fi off, auto power-off back on */
    private void stopTransfer() {
        if (transfer != null) transfer.stop();
        transfer = null;
    }

    /** the model the phone is told: Sony's model.name (ILCE-6000) — Build.MODEL is ScalarA on every body — else Build.MODEL */
    private static String transferModel() {
        String m = KeyProbe.prop("model.name");
        return m != null && !m.isEmpty() ? m : Build.MODEL;
    }

    /** keys on the Transfer to phone page: MENU stops and goes back; nothing else does anything there */
    private boolean transferKey(int sc, int repeat) {
        if (repeat > 0 || (sc != K_MENU && sc != K_SK1)) return true;
        swallowMenuUp = true; stopTransfer(); menuPage = PAGE_ROWS;
        reloadCustoms();                                         // the phone may have sent recipes
        renderMenu();
        return true;
    }

    // ------------------------------------------------------------ key logger (developer menu)
    private void startLogger() {
        logging = true; logLines.clear();
        appendKeyLog("# " + DevTools.logTitle(KeyProbe.prop("model.name"), KeyProbe.prop("version.platform")) + "  ·  " + keysFound());
        renderLogger();
    }

    private void stopLogger() {
        if (!logging) return;
        logging = false; logLines.clear();
        menu.setVisibility(View.GONE);
    }

    private void renderLogger() {
        String[][] lines = new String[logLines.size() + 1][];
        lines[0] = new String[] { "keys", keysFound() };
        for (int i = 0; i < logLines.size(); i++) lines[i + 1] = logLines.get(logLines.size() - 1 - i);   // newest first
        menu.setPage(DevTools.logTitle(KeyProbe.prop("model.name"), KeyProbe.prop("version.platform")), lines, Keys.hints(Keys.H_LOGGER, caps));
        menu.setVisibility(View.VISIBLE);
    }

    private void appendKeyLog(String line) {
        try { debugFile(CardLog.KEYS, DevTools.KEY_LOG, line + "\n"); } catch (Throwable t) {}
    }

    /** every key while the logger runs: shown and written, nothing else happens; a MENU hold leaves */
    private boolean logKey(KeyEvent e, boolean down) {
        int sc = e.getScanCode();
        String[] line = DevTools.logLine(down, sc, e.getRepeatCount(), down ? KeyProbe.logic(sc, 4) : null);
        logLines.add(line);
        while (logLines.size() > DevTools.LOG_LINES) logLines.remove(0);
        appendKeyLog(line[0] + "  " + line[1] + "  ·  keyCode " + e.getKeyCode());
        if (isMenu(sc)) {
            if (down) { if (menuKeyHold.down(e.getRepeatCount()) == Keys.Hold.ARM) handler.postDelayed(menuHold, HOLD_MS); }
            else { handler.removeCallbacks(menuHold); menuKeyHold.up(); swallowMenuUp = false; }
        }
        if (logging) renderLogger();
        return true;
    }

    /** every key is swallowed while the run walks the table, so nothing changes the recipe mid-run; MENU stops it */
    private boolean runKey(int sc) {
        if (sc == K_MENU || sc == K_SK1) { swallowMenuUp = true; stopRun(true); }
        return true;
    }

    private int settleMs() { return DevTools.SETTLE_MS[DevTools.clampSettle(settleIdx)]; }

    /** shoot one frame per recipe, in table order: the gallery of issue #17, and a preview-pipeline test */
    private void startRun() {
        if (camera == null || !previewOk) { showToast(DevTools.noPreview(), 5000); return; }
        running = true; runFrame = 0; runReturnTo = recipe;
        runLog = new StringBuilder(DevTools.manifestHeader(Recipes.ALL.length, settleMs())).append('\n');
        handler.post(runStage);
    }

    /** apply the next recipe and give the preview pipeline the settle delay before the shutter */
    private void sampleStage() {
        if (!running) return;
        if (runFrame >= Recipes.ALL.length) { endRun(DevTools.doneMessage(runFrame, Recipes.ALL.length)); return; }
        recipe = runFrame;
        stageRecipe();
        edit[R_QUAL] = Q_FINE;                                  // a sample is only a sample as a JPEG with the look in it, whatever the user shoots
        applyPreview(); render();
        showToast(DevTools.progress(runFrame + 1, Recipes.ALL.length, Recipes.displayName(Recipes.ALL[runFrame])), 0);
        handler.postDelayed(runShoot, settleMs());
    }

    /** fire the shutter, then let the capture finish before the next recipe is applied */
    private void sampleShoot() {
        if (!running) return;
        try { shoot("sample " + (runFrame + 1) + ", " + Recipes.displayName(Recipes.ALL[runFrame])); }
        catch (Throwable t) {
            String msg = DevTools.shootFailed(runFrame + 1, runFrame, String.valueOf(t.getMessage()));
            endRun(msg); return;
        }
        runLog.append(DevTools.manifestLine(runFrame + 1, runFrame)).append('\n');
        runFrame++;
        handler.postDelayed(runNext, DevTools.SHUTTER_MS);
    }

    /** MENU during the run, or the camera going away under it */
    private void stopRun(boolean tell) {
        if (!running) return;
        if (chart != null) { chart.stop("MENU"); endChart(!tell); return; }
        endRun(tell ? DevTools.stoppedMessage(runFrame, Recipes.ALL.length) : null);
    }

    private void endRun(String msg) {
        running = false;
        handler.removeCallbacks(runStage); handler.removeCallbacks(runShoot); handler.removeCallbacks(runNext);
        cancelCapture();
        String failed = writeManifest();
        recipe = runReturnTo; showRecipe(); applyPreview();
        if (msg != null) showToast(msg + failed, 0);
        render();
    }

    /** the frame list of the run: which recipe each frame was shot with, in order — the camera names the files */
    private String writeManifest() {
        if (runLog == null || runFrame == 0) return "";
        try {
            java.io.FileWriter w = new java.io.FileWriter(new File(getFilesDir(), DevTools.MANIFEST), true);
            try { w.write(runLog.toString()); } finally { w.close(); }
        } catch (Throwable t) { return "  ·  " + Lang.t("status_file_failed", DevTools.MANIFEST, String.valueOf(t)); }
        finally { runLog = null; }
        return "";
    }

    /**
     * The shutter. Its line is written before the call, not after: a body that reboots on the shutter (issue #100)
     * leaves nothing else behind, and the last line of the log is then the frame that took it down.
     */
    private void shoot(String what) {
        log(CardLog.SHOOT, what);
        try { camera.takePicture(null, null, null); }
        catch (RuntimeException t) { log(CardLog.FAIL, "shutter: " + t); throw t; }
    }

    /** the shutter key: a frame with the recipe on screen; a refusal is logged, as it was always swallowed */
    private void shootKey() {
        flushPreview();
        try { shoot(Recipes.displayName(library.get(recipe)) + (dirty() ? " (preview)" : "")); } catch (Throwable t) {}
    }

    /** the shutter key's release, as the run and the key handler both need it */
    private void cancelCapture() { try { if (cameraEx != null) cameraEx.getClass().getMethod("cancelTakePicture").invoke(cameraEx); } catch (Throwable t) {} }

    /**
     * Between two frames of a run: a capture leaves the preview stopped on a plain Android camera, and nothing is
     * applied to a stopped preview. Whether this body needs it is a question for the camera — on one that restarts
     * the preview itself the call is a no-op, and a HAL that objects to it throws in here rather than out there.
     */
    private void resumePreview() { try { if (camera != null) camera.startPreview(); } catch (Throwable t) {} }

    // ------------------------------------------------------------ self test (developer menu): SelfTest decides, this runs it
    private SelfTest self;                                      // non-null while it runs or asks
    private boolean selfKey, selfBusy;                          // a key of its own is going through · its read of the LUT waits or runs
    private String selfAnswer, selfCmd, selfShown;
    private int selfPolls, selfResends;
    private long selfPhotoLength;
    private java.util.Set<String> selfBefore;
    private final Runnable selfNext = new Runnable() { public void run() { selfTick(); } };
    private final Runnable selfOpened = new Runnable() { public void run() { if (self != null && resumed) { self.opened(selfApp); selfTick(); } } };
    private final Runnable selfPoll = new Runnable() { public void run() { selfRead(); } };
    private final Runnable selfRelease = new Runnable() { public void run() { cancelCapture(); } };
    private static final String[] SELF_PREFS = { "customRecipe", "appliedRecipe", "appliedRows", "appliedCube", "wheelGroup" }, SELF_INTS = { "recipe", "baseQuality" };

    private void startSelf() {
        if (running || lutTest != null || shotsRefused()) return;
        String old = null;
        try { old = readSmall(new File(CardLog.reportDir(cardRoot()), SelfTest.FILE)); } catch (Throwable t) {}
        if (old != null && SelfTest.format(old) > SelfTest.FORMAT) { showToast(SelfTest.FILE + " is from a newer app: left alone", 6000); return; }
        self = new SelfTest(); selfShown = null;
        selfTick();
    }

    /** an opening that finds a test under way: after a power cycle it goes on, else it puts the settings back */
    private void resumeSelf() {
        String s = null;
        try { s = readSmall(new File(lutDir(), SelfTest.STATE)); } catch (Throwable t) {}
        if (s == null || self != null) return;
        self = SelfTest.parse(s); selfShown = null;
        if (self == null) { showToast("Self test: its state file cannot be read, left alone", 6000); return; }
        try { TransferMode.autoPowerOff(this, false); } catch (Throwable t) {}
        handler.postDelayed(selfOpened, 3000);                   // live view comes up first, and the card is asked about (askCardOpen)
    }

    private void selfTick() {
        if (self == null || !resumed) return;
        int ms;
        try { ms = self.tick(selfApp); }
        catch (Throwable t) {
            log(CardLog.FAIL, "self test: " + t);
            if (!self.threw(selfApp, t)) { endSelf(); showToast("Self test: putting your settings back failed. Open the app again to retry", 0); return; }
            ms = SelfTest.POLL_MS;
        }
        if (ms == SelfTest.OVER) { endSelf(); return; }
        if (ms == SelfTest.WAIT) {
            handler.removeCallbacks(hideToast); toast.setVisibility(View.GONE);
            openPrompt(P_SELF, 0);
            return;
        }
        if (!self.step().equals(selfShown)) { selfShown = self.step(); showToast(self.progress(), 0); }
        handler.postDelayed(selfNext, ms);
    }

    /** the option picked at its question; -1: MENU */
    private void selfAnswered(int option) {
        boolean start = self.step().equals(SelfTest.START);
        if (start && (option == SelfTest.NAMES ? shotsRefused() : option != SelfTest.EVERYTHING || chartRefused())) { endSelf(); return; }   // the dial may have moved under the question
        if (start) {
            try { CardLog.replace(CardLog.reportDir(cardRoot()), SelfTest.FILE, SelfTest.header(versionName(), IspBodies.bodyFile(ispModel, ispFw).trim().replace('\n', ' '), CardLog.now())); }
            catch (Throwable t) { endSelf(); showToast(SelfTest.FILE + ": " + t.getMessage(), 0); return; }
            try { TransferMode.autoPowerOff(this, false); } catch (Throwable t) {}   // nobody presses a key for minutes
        } else if (self.waits()) swallowMenuUp = false;          // the release is held off with the other keys
        self.answered(selfApp, option);
        selfTick();
    }

    /** the only way out with the app open */
    private void endSelf() {
        self = null; selfBusy = false;
        handler.removeCallbacks(selfNext); handler.removeCallbacks(selfPoll);
        try { TransferMode.autoPowerOff(this, true); } catch (Throwable t) {}
        handler.removeCallbacks(hideToast); toast.setVisibility(View.GONE);
        render();
    }

    /** leaving the app: the state file says where the test was; what it is in the middle of ends here */
    private void pauseSelf() {
        if (self == null) return;
        handler.removeCallbacks(selfNext); handler.removeCallbacks(selfPoll); handler.removeCallbacks(selfRelease); handler.removeCallbacks(selfOpened);
        for (int i = 0; selfBusy && selfCmd != null && i < 20; i++) {   // the shell drops a command sent while another runs
            try { if (IspProfiles.resultLine(readSmall(new File(lutDir(), "log"))) != null) break; Thread.sleep(100); } catch (Throwable t) { break; }
        }
        cancelCapture();
        self.leaving(selfApp);
        self = null; selfBusy = false;
        try { TransferMode.autoPowerOff(this, true); } catch (Throwable t) {}
    }

    /** lutread: sent once the shell is free, then its log read until it answers */
    private void selfRead() {
        if (self == null) return;
        if (selfCmd == null) {
            if (lutRunning || ispRunning || probeCmd != null) { handler.postDelayed(selfPoll, ISP_POLL_MS); return; }
            selfCmd = IspProfiles.command(getApplicationInfo().nativeLibraryDir + "/librlisp.so", "lutread", lutDir().getPath());
            try {
                if (selfCmd == null) throw new IllegalStateException("command too long");
                writeBody(lutDir());
                FileOutputStream o = new FileOutputStream(new File(lutDir(), "lut.bin"));
                try { o.write(selfLook.delta()); } finally { o.close(); }
                new File(lutDir(), "log").delete();
                NativeShell.exec(selfCmd);
            } catch (Throwable t) { selfGot(String.valueOf(t)); return; }
            handler.postDelayed(selfPoll, ISP_POLL_MS);
            return;
        }
        String text = null;
        try { text = readSmall(new File(lutDir(), "log")); } catch (Throwable t) {}
        ++selfPolls;
        if (IspProfiles.resend(text, selfPolls, selfResends)) {
            selfResends++; selfPolls = 0;
            try { NativeShell.exec(selfCmd); } catch (Throwable t) {}
            handler.postDelayed(selfPoll, ISP_POLL_MS); return;
        }
        if (IspProfiles.keepWaiting(text, selfPolls)) { handler.postDelayed(selfPoll, ISP_POLL_MS); return; }
        String line = IspProfiles.resultLine(text);
        selfGot(line == null ? "no answer" : line);
    }

    private LutLook selfLook;
    private void selfGot(String answer) {
        selfAnswer = answer; selfBusy = false;
        if (lutQueued) { lutQueued = false; lutSync(true); }
        if (ispQueued) { ispQueued = false; ispSync(true); }
    }

    private final SelfTest.App selfApp = new SelfTest.App() {
        public void key(int scan) {
            long now = SystemClock.uptimeMillis();
            selfKey = true;
            try {
                dispatchKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, 0, 0, 0, 0, scan));
                dispatchKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, 0, 0, 0, 0, scan));
            } finally { selfKey = false; }
        }
        public void home() {
            if (promptOpen) closePrompt();
            afterDiscard = null;
            closeName(); closeMenu();
            overlay = OV_FULL; line = LINE_RECIPE; actionSel = 0; page.home();
            recipe = Recipes.FACTORY; stageRecipe();
            render();
        }
        public EditPage page() { return page; }
        public int line() { return line; }
        public int[] edit() { return edit; }
        public LutLook.Cube editCube() { return editCube; }
        public int[] stored() { return cur; }
        public LutLook.Cube storedCube() { return curCube; }
        public int[] actions() { return MainActivity.this.actions(); }
        public int action() { return actionSel; }
        public boolean edited() { return MainActivity.this.edited(); }
        public boolean asking() { return promptOpen; }
        public int answer() { return promptSel; }
        public boolean asksQuality() { return promptOpen && promptKind == P_QUALITY; }
        public String naming() { return nameOpen ? nameEntry.value() : null; }
        public Recipes.Recipe custom(String name) {
            reloadCustoms();
            int i = library.indexOfCustom(name);
            return i < 0 ? null : library.get(i);
        }
        public String keep(String name, int[] rows, LutLook.Cube cube) {
            try { CustomRecipes.keep(recipeStore(), cardDir, CustomRecipes.recipe(name, rows, cube), madeOn(), null); return null; }
            catch (Throwable t) { return String.valueOf(t); }
        }
        public String delete(String name) {
            int i = library.indexOfCustom(name);
            if (i < 0) return null;
            try { CustomRecipes.forget(recipeStore(), cardDir, library.entry(i).file); reloadCustoms(); return null; }
            catch (Throwable t) { return String.valueOf(t); }
        }
        public void stage(int[] rows, LutLook.Cube cube) {
            System.arraycopy(rows, 0, edit, 0, N); editCube = cube;
            applyPreview(); render();
        }
        public void apply() { writeAll(true); ispSync(true); lutSync(true); }
        public void askReset() { MainActivity.this.askReset(); }
        public boolean ready() { return resumed && camera != null && previewOk && cardRoot() != null && !CardGuard.blocked(); }
        public boolean busy() { return lutRunning || ispRunning || lutQueued || ispQueued || probeCmd != null || selfBusy; }
        public boolean lutTaken() { return !lutForce && !lutUnseen && Params.lut(edit, editCube).equals(lutLive != null ? lutLive : LutLook.NONE); }
        public void lutAgain() { lutForce = true; lutSync(true); }
        public void read(LutLook look) {
            selfLook = look; selfAnswer = null; selfCmd = null; selfPolls = 0; selfResends = 0; selfBusy = true;
            selfRead();
        }
        public String readAnswer() { return selfAnswer; }
        public String logged(boolean now) {
            if (now) logLook();
            String last = null;
            try { last = ProfileLog.last(readSmall(ProfileLog.file(cardRoot()))); } catch (Throwable t) { return "ERR " + t; }
            int at = last == null ? -1 : last.lastIndexOf(" lut=");
            return at < 0 ? "" : last.substring(at + 5);
        }
        public String saved(LutLook look) {
            try {
                byte[] unit = NativeBackup.read(LutOn.UNIT);
                return LutOn.holds(unit, look) ? null : LutOn.holds(unit, LutLook.NONE) ? "it is the camera's own" : "another table, " + unit.length + " bytes";
            } catch (Throwable t) { return "could not be read: " + t; }
        }
        public void shoot(String what) {
            selfBefore = photos(new File(cardRoot(), "DCIM")); selfPhotoLength = -1;
            MainActivity.this.shoot(what);
            handler.postDelayed(selfRelease, DevTools.SHUTTER_MS);   // the shutter key's release
        }
        public String photo() {
            long length = 0; String jpg = null;
            for (String p : QrScan.added(selfBefore, photos(new File(cardRoot(), "DCIM")))) {
                length += new File(p).length();
                if (p.toUpperCase(java.util.Locale.US).endsWith(".JPG")) jpg = p;
            }
            if (jpg == null || length <= 0 || length != selfPhotoLength) { selfPhotoLength = length; return null; }   // still being written
            handler.removeCallbacks(selfRelease); cancelCapture(); resumePreview();
            String root = String.valueOf(cardRoot());
            return jpg.startsWith(root + "/") ? jpg.substring(root.length() + 1) : jpg;
        }
        public String bootId() { return MainActivity.bootId(); }
        public void report(String line) {
            log(CardLog.INFO, "self test: " + line);
            try { CardLog.append(CardLog.reportDir(cardRoot()), SelfTest.FILE, line + "\n"); } catch (Throwable t) { log(CardLog.FAIL, SelfTest.FILE + ": " + t); }
        }
        public boolean save(String state) {
            File f = new File(lutDir(), SelfTest.STATE), to = new File(lutDir(), SelfTest.STATE_NEW);
            if (state == null) return f.delete() || !f.exists();
            try {
                lutDir().mkdirs();
                FileOutputStream o = new FileOutputStream(to);
                try { o.write(state.getBytes("UTF-8")); o.getFD().sync(); } finally { o.close(); }
                return to.renameTo(f) || (f.delete() && to.renameTo(f));   // FAT may refuse to replace
            } catch (Throwable t) { log(CardLog.FAIL, "self test state: " + t); return false; }
        }
        public Map<String, String> memory() {
            Map<String, String> m = new java.util.LinkedHashMap<String, String>();
            for (String k : SELF_PREFS) if (prefs.getString(k, null) != null) m.put(k, prefs.getString(k, null));
            for (String k : SELF_INTS) if (prefs.contains(k)) m.put(k, String.valueOf(prefs.getInt(k, 0)));
            return m;
        }
        public void remember(Map<String, String> m) {
            SharedPreferences.Editor e = prefs.edit();
            for (String k : SELF_PREFS) if (m.containsKey(k)) e.putString(k, m.get(k)); else e.remove(k);
            for (String k : SELF_INTS) if (m.containsKey(k)) e.putInt(k, Integer.parseInt(m.get(k))); else e.remove(k);
            e.commit();
            wheelGroup = Favorites.wheelGroup(prefs.getString("wheelGroup", null));
            int i = library.indexOfCustom(prefs.getString("customRecipe", null));
            recipe = i >= 0 ? i : prefs.getInt("recipe", 0);
            if (!library.valid(recipe)) recipe = 0;
            overlay = DevTools.restoredPanel(prefs.getInt("panel", OV_FULL));
            showRecipe(); applyPreview(); render();
        }
    };

    // ------------------------------------------------------------ recipe QR codes: Share, and Read Recipe QR Code
    /** a custom recipe's options → Share: its code full screen, for a phone or another camera to read */
    private void openShare() {
        Recipes.Recipe r = library.get(recipe);
        String link = RecipeShare.encode(r);
        if (link == null) { showToast(Lang.t("qr_share_failed", r.name, String.valueOf(CustomRecipes.problem(r))), 0); return; }
        QrCode code = RecipeShare.qr(link);
        boolean[] m = new boolean[code.size * code.size];
        for (int y = 0; y < code.size; y++) for (int x = 0; x < code.size; x++) m[y * code.size + x] = code.getModule(x, y);
        shareRecipe = r; shareModules = m; shareSize = code.size;
        cardShape = Math.max(0, Math.min(RecipeCardLayout.SHAPES - 1, prefs.getInt("cardShape", RecipeCardLayout.PORTRAIT)));
        qrOpen = true; scanning = false; shareCard = true; shareQr = false; shareRow = SHARE_SAVE;
        renderShareCard();
        showQr();
        log(CardLog.QR, "share " + r.name + " " + link + " (" + code.size + " modules)");
    }

    /** Share's screen: the card in the chosen shape, and the rows — shape, Save image, Show QR code */
    private void renderShareCard() {
        cardPainter.setTypeface(UiFont.of(this, Lang.current()));
        cardPainter.useStudioFonts(getAssets());
        String[] rows = { Lang.t("share_shape"), Lang.t("share_save"), Lang.t("share_show_qr") };
        qr.card(cardPainter, RecipeCardLayout.of(cardShape), shareRecipe, shareModules, shareSize, rows,
                RecipeCardLayout.LABEL[cardShape], shareRow, Keys.hints(Keys.H_SHARE, caps));
    }

    /** the code alone, full screen, for someone next to the camera to scan; MENU goes back to the card */
    private void showShareQr() {
        shareCard = false; shareQr = true;
        qr.share(shareModules, shareSize, shareRecipe.name, Lang.t("qr_share_hint"), Keys.hints(Keys.H_PAGE, caps));
    }

    private void stepShape(int dir) {
        cardShape = RecipeCardLayout.next(cardShape, dir);
        prefs.edit().putInt("cardShape", cardShape).commit();
        renderShareCard();
    }

    /**
     * Save image: the card drawn full size and saved as one of the camera's photos (Playback), so it shows in playback
     * and travels as any photo does. The camera is let go meanwhile — its decoder refuses every photo while the app
     * holds it — and opened again after. A few seconds; the screen says so.
     */
    private void saveCard() {
        final Recipes.Recipe r = shareRecipe;
        final RecipeCardLayout l = RecipeCardLayout.of(cardShape);
        final boolean[] modules = shareModules;
        final int size = shareSize;
        final File dcim = new File(cardRoot(), "DCIM");
        final android.content.ContentResolver cr = getContentResolver();
        final CardPainter painter = new CardPainter();
        painter.setTypeface(UiFont.of(this, Lang.current()));
        painter.useStudioFonts(getAssets());
        saving = true;
        qr.cover(r.name, Lang.t("share_saving"), true, new Keys.Hints(new int[0], new int[0], new String[0]));
        releaseCamera();
        log(CardLog.QR, "save card " + r.name + " " + RecipeCardLayout.LABEL[l.shape] + " " + l.width + "x" + l.height);
        final HandlerThread thread = new HandlerThread("card-save");
        thread.start();
        final Handler worker = new Handler(thread.getLooper());
        final Playback.Log plog = new Playback.Log() { public void line(String s) { log(CardLog.QR, s); } };
        worker.post(new Runnable() {
            public void run() {
                Playback.Target t = null;
                try {
                    t = Playback.prepare(cr, dcim, l.width, l.height, plog);
                    plog.line("playback: image " + java.util.Arrays.toString(t.geometry));
                    writeCard(t, painter.bitmap(l, r, modules, size), l);
                    Playback.export(t, cr, dcim, worker, plog, new Playback.Done() {
                        public void done(String path, String why) {
                            if (path != null) log(CardLog.QR, ExifDates.align(new File(path)));
                            savedCard(thread, path, why);
                        }
                    });
                } catch (Throwable e) {
                    Playback.discard(t);
                    String why = String.valueOf(e instanceof java.lang.reflect.InvocationTargetException && e.getCause() != null ? e.getCause() : e);
                    savedCard(thread, null, why.contains("no photo the camera could make") || why.contains("no card in the camera's database")
                            ? Lang.t("share_need_photo") : why);
                }
            }
        });
    }

    /** the card's pixels into the camera's image, 32 rows at a time, the bitmap let go after */
    private static void writeCard(Playback.Target t, Bitmap b, RecipeCardLayout l) {
        try {
            int w = l.width, band = 32;
            int[] px = new int[w * band];
            int handle = NativePlayback.open(t.image, t.geometry, w, l.height);
            for (int y = 0; y < l.height; y += band) {
                int n = Math.min(band, l.height - y);
                b.getPixels(px, 0, w, 0, y, w, n);
                NativePlayback.rows(handle, px, w, y, n);
            }
            String why = NativePlayback.close(handle, l.height);
            if (why != null) throw new IllegalStateException(why);
        } finally {
            b.recycle();
        }
    }

    /** the save over, on the save's thread: back on the app's, the camera opened again and the card screen shown */
    private void savedCard(final HandlerThread thread, final String path, final String why) {
        handler.post(new Runnable() {
            public void run() {
                thread.quit();
                saving = false;
                log(CardLog.QR, path != null ? "saved card as " + path : "card not saved: " + why);
                if (resumed) reopenCamera();
                if (qrOpen && shareRecipe != null) { shareCard = true; renderShareCard(); }
                showToast(path != null ? Lang.t("share_saved", new File(path).getName()) : Lang.t("share_save_failed", why), path != null ? 5000 : 0);
            }
        });
    }

    /**
     * App menu → Read Recipe QR Code: the live view in a frame, each frame read for a code. A body whose live view hands
     * no frames to the app (not known before trying: none of the app's other screens reads them) falls back to the
     * shutter after a few seconds — the photo it takes is read instead, and stays on the card.
     */
    private void openScan() {
        if (cardDir == null) { showToast(Lang.t("custom_need_card"), 4000); return; }
        if (camera == null) { showToast(Lang.t("qr_no_photo", previewErr), 0); return; }
        qrOpen = true; scanning = true; scanShutter = false; scanBusy = false; scanFrames = 0; scanFound = null;
        renderScan(Lang.t("qr_scan_live"));
        showQr();
        int[] size = previewSize();
        log(CardLog.QR, "scan: preview " + (size == null ? "size unknown" : size[0] + "x" + size[1]));
        // three ways Android hands out live view frames; which (if any) this body honours is what the log tells
        Camera.PreviewCallback cb = new Camera.PreviewCallback() {
            public void onPreviewFrame(byte[] data, Camera c) { scanFrame(data); }
        };
        try { camera.setPreviewCallback(cb); } catch (Throwable t) { log(CardLog.QR, "scan: setPreviewCallback refused: " + t); }
        try { camera.setOneShotPreviewCallback(cb); } catch (Throwable t) { log(CardLog.QR, "scan: setOneShotPreviewCallback refused: " + t); }
        try {
            camera.addCallbackBuffer(new byte[1920 * 1080 * 2]);
            camera.setPreviewCallbackWithBuffer(cb);
        } catch (Throwable t) { log(CardLog.QR, "scan: setPreviewCallbackWithBuffer refused: " + t); }
        handler.postDelayed(scanNoFrames, 4000);
    }

    private void renderScan(String status) { qr.scan(Lang.t("qr_scan_title"), status, Keys.hints(Keys.H_PAGE, caps)); }

    /** the QR screen over everything the panel shows */
    private void showQr() {
        panel.setVisibility(View.GONE); mini.setVisibility(View.GONE); picker.setVisibility(View.GONE); sponsor.setVisibility(View.GONE);
        qr.setVisibility(View.VISIBLE);
    }

    private void closeQr() {
        if (!qrOpen) return;
        qrOpen = false; scanning = false; shareCard = false; shareQr = false;
        handler.removeCallbacks(scanNoFrames); handler.removeCallbacks(scanPollPhoto);
        try { if (camera != null) camera.setPreviewCallback(null); } catch (Throwable t) {}
        qr.setVisibility(View.GONE);
        render();
    }

    /** the live view's size, {width, height}; null when the camera will not say (the A6000 will not) */
    private int[] previewSize() {
        try { Camera.Size s = camera.getParameters().getPreviewSize(); return s == null ? null : new int[] { s.width, s.height }; }
        catch (Throwable t) { return null; }
    }

    /**
     * A live view frame: read on a thread of its own, one at a time — the frames that come meanwhile are dropped. A frame
     * whose size the camera will not say cannot be read: it is logged once, and the shutter takes over as if none came.
     */
    private void scanFrame(final byte[] data) {
        if (!scanning || scanShutter || promptOpen || data == null) return;
        final int[] size = previewSize();
        if (scanFrames++ == 0) log(CardLog.QR, "scan: first live view frame, " + data.length + " bytes" + (size == null ? ", size unknown" : ""));
        try { camera.addCallbackBuffer(data); } catch (Throwable t) {}   // the buffer back, for the next one
        if (size == null) return;
        handler.removeCallbacks(scanNoFrames);
        if (scanBusy) return;
        final int w = size[0], h = size[1];
        scanBusy = true;
        new Thread(new Runnable() {
            public void run() {
                final String text = QrScan.fromLuminance(data, w, h);
                handler.post(new Runnable() { public void run() { scanBusy = false; scanRead(text, false); } });
            }
        }, "qr-frame").start();
    }

    /** no frame that can be read came: the live view does not hand them out on this body, so the shutter takes over */
    private void scanFallBack() {
        if (!scanning) return;
        scanShutter = true;
        log(CardLog.QR, "scan: " + scanFrames + " live view frames in 4 s, none readable: reading photos instead");
        renderScan(Lang.t("qr_scan_shutter"));
    }

    /** keys while a QR screen is up: MENU closes it; on the scanner the shutter reads a photo, a half-press focuses */
    private boolean qrKey(int sc) {
        if (saving) { keepCover(sc); return true; }               // the camera is let go while a card is saved: it must finish
        if (scanning && scanShutter && scanBusy) {               // a photo being read: MENU still leaves, the rest waits
            if (sc == K_MENU || sc == K_SK1) { swallowMenuUp = true; log(CardLog.QR, "scan: left while reading"); closeQr(); }
            else keepCover(sc);
            return true;
        }
        if (shareCard) return shareKey(sc);
        switch (sc) {
            case K_MENU: case K_SK1:
                swallowMenuUp = true;
                if (shareQr) { shareQr = false; shareCard = true; renderShareCard(); } else closeQr();   // the code: back to the card
                return true;
            case K_ENTER: if (shareQr) { shareQr = false; shareCard = true; renderShareCard(); } else if (!scanning) closeQr(); return true;
            case K_S1: if (scanning) try { camera.autoFocus(null); } catch (Throwable t) { logPreview("autofocus refused: " + t); } return true;
            case K_S2: if (scanning && !scanBusy) scanShoot(); return true;
            default: return true;
        }
    }

    /**
     * A key while a card is saved or a photo read: nothing to do, but the black screen and its ring stay up. Seen once on
     * an A6000, not again after a restart: a key took the ring away while the work went on. Logged, with what the screen
     * was, so another time says why.
     */
    private void keepCover(int sc) {
        log(CardLog.QR, "key " + sc + " while busy: screen " + (qr.isShown() ? "shown" : "hidden")
                + ", window " + (hasWindowFocus() ? "focused" : "not focused"));
        panel.setVisibility(View.GONE); mini.setVisibility(View.GONE); picker.setVisibility(View.GONE); sponsor.setVisibility(View.GONE);
        qr.setVisibility(View.VISIBLE);
        qr.bringToFront();
        qr.invalidate();
    }

    /** keys on Share's card screen: up / down choose a row, left / right (and the dials) the shape, centre does the row */
    private boolean shareKey(int sc) {
        int t = turn(sc);
        if (t != 0) { stepShape(t); return true; }
        switch (sc) {
            case K_UP: case K_DOWN:
                shareRow = (shareRow + SHARE_ROWS + (sc == K_DOWN ? 1 : -1)) % SHARE_ROWS; renderShareCard(); return true;
            case K_LEFT: stepShape(-1); return true;
            case K_RIGHT: stepShape(+1); return true;
            case K_ENTER:
                if (shareRow == SHARE_SHAPE) stepShape(+1);
                else if (shareRow == SHARE_SAVE) saveCard();
                else showShareQr();
                return true;
            case K_MENU: case K_SK1: swallowMenuUp = true; closeQr(); return true;
            default: return true;
        }
    }

    /** the shutter on the scanner: a photo, then the newest picture on the card is read once the camera has written it */
    private void scanShoot() {
        scanPolls = 0; scanBusy = true; scanPhoto = null; scanPhotoLength = -1; scanShotAt = SystemClock.uptimeMillis();
        // the card's clock is not the app's (files read an hour off on an A6000), so the new picture is the one not here now
        scanBefore = photos(new File(cardRoot(), "DCIM"));
        qr.cover(Lang.t("qr_scan_title"), Lang.t("qr_scan_reading"), true, Keys.hints(Keys.H_PAGE, caps));   // the live view off, the ring turning
        try { shoot("read recipe QR code"); }
        catch (Throwable t) { scanBusy = false; renderScan(Lang.t("qr_no_photo", String.valueOf(t))); return; }
        handler.postDelayed(scanPollPhoto, SCAN_POLL_MS);
    }

    /**
     * The photo the shutter took: a JPG (else an ARW) in DCIM that was not there before, once its size has stopped
     * changing — the camera may still be writing it. Looked for every {@link #SCAN_POLL_MS} for a while.
     */
    private void scanFindPhoto() {
        if (!scanning) { scanBusy = false; return; }
        if (scanPhoto == null) scanPhoto = newPhoto(new File(cardRoot(), "DCIM"), scanBefore);
        long length = scanPhoto == null ? -1 : scanPhoto.length();
        if (scanPhoto == null || length <= 0 || length != scanPhotoLength) {
            scanPhotoLength = length;
            if (++scanPolls < SCAN_POLLS) { handler.postDelayed(scanPollPhoto, SCAN_POLL_MS); return; }
            scanBusy = false; resumePreview(); renderScan(Lang.t("qr_no_photo", "no new picture in DCIM"));
            log(CardLog.QR, "scan: no new picture in DCIM");
            return;
        }
        resumePreview();
        final File photo = scanPhoto;
        final long found = SystemClock.uptimeMillis();
        Runtime rt = Runtime.getRuntime();
        log(CardLog.QR, "scan: reading " + photo.getPath() + " (" + photo.length() + " bytes), written " + (found - scanShotAt) + " ms after the shutter"
                + "  ·  heap " + (rt.totalMemory() - rt.freeMemory()) / 1024 + " of " + rt.maxMemory() / 1024 + " KB");
        new Thread(new Runnable() {
            public void run() {
                String text = null, failed = null;
                try { text = readPhoto(photo); }
                catch (Throwable t) { failed = String.valueOf(t); }
                final String read = text, why = failed;
                final long took = SystemClock.uptimeMillis() - found;
                handler.post(new Runnable() {                    // the answer first: deleting can wait behind it
                    public void run() {
                        scanBusy = false;
                        log(CardLog.QR, "scan: read in " + took + " ms, " + (SystemClock.uptimeMillis() - scanShotAt) + " ms after the shutter");
                        if (why != null) { log(CardLog.QR, "scan: photo unreadable: " + why); renderScan(Lang.t("qr_no_photo", why)); return; }
                        scanRead(read, true);
                    }
                });
                handler.post(new Runnable() {                    // read or not: the picture was only ever a way to see the code
                    public void run() { keepScanPhotos(); }
                });
            }
        }, "qr-photo").start();
    }

    /** every .JPG and .ARW in the folders under {@code dcim}, by path */
    private static java.util.Set<String> photos(File dcim) {
        java.util.Set<String> out = new java.util.HashSet<String>();
        File[] dirs = dcim.listFiles();
        if (dirs == null) return out;
        for (File dir : dirs) {
            File[] files = dir.isDirectory() ? dir.listFiles() : null;
            if (files == null) continue;
            for (File f : files) {
                String n = f.getName().toUpperCase(java.util.Locale.US);
                if (n.endsWith(".JPG") || n.endsWith(".ARW")) out.add(f.getPath());
            }
        }
        return out;
    }

    /** a picture under {@code dcim} not in {@code before}: the JPG when the shot wrote one, else the ARW; null when none */
    private static File newPhoto(File dcim, java.util.Set<String> before) {
        String p = QrScan.toRead(QrScan.added(before, photos(dcim)));
        return p == null ? null : new File(p);
    }

    /** the scanner's photos, deleted once the app is left (deleteScanPhotos) */
    private static final java.util.List<String> scanLeft = new java.util.ArrayList<String>();

    /**
     * What the scanner's shutter added to the card — the JPG and the ARW of the shot, not there before the press — set
     * aside to be deleted when the app is left. Deleted now, the camera's own delete hung with the camera open (and the
     * camera then stored no more shots), and letting the camera go for it left the live view dark (A6000, 2026-11-03).
     * Playback, the only place they would show, is outside the app.
     */
    private void keepScanPhotos() {
        int n = 0;
        synchronized (scanLeft) {
            for (String p : QrScan.added(scanBefore, photos(new File(cardRoot(), "DCIM"))))
                if (!scanLeft.contains(p)) { scanLeft.add(p); n++; }
        }
        log(CardLog.QR, "scan: " + n + " files to delete when the app is left");
    }

    /**
     * The scanner's photos deleted, on leaving the app with the camera let go: through the camera's own delete first
     * ({@link Playback#deleteShot}) — a file deleted behind its back stays in playback as a picture it cannot display —
     * then what that leaves as files. The camera's delete gets {@link #DB_DELETE_MS}; once it has not answered it is not
     * asked again until the app starts over. Each deletion is logged.
     */
    private void deleteScanPhotos() {
        final java.util.List<String> paths;
        synchronized (scanLeft) { paths = new java.util.ArrayList<String>(scanLeft); scanLeft.clear(); }
        if (paths.isEmpty()) return;
        new Thread(new Runnable() {
            public void run() {
                for (String p : paths) {
                    File f = new File(p);
                    if (!f.exists()) continue;                     // the camera's delete took it with its pair
                    long size = f.length();
                    if (!dbDeleteStuck) {
                        String why = dbDelete(p);
                        log(CardLog.QR, "scan: " + p + ": " + why);
                        if (!f.exists()) { log(CardLog.QR, "scan: deleted " + p + " (" + size + " bytes) from playback"); continue; }
                    }
                    log(CardLog.QR, f.delete() ? "scan: deleted " + p + " (" + size + " bytes)" : "scan: could not delete " + p);
                }
            }
        }, "qr-clean").start();
    }

    private static final long DB_DELETE_MS = 3000;
    private static volatile boolean dbDeleteStuck = false;       // the camera's delete did not answer: files only from then on

    /** {@link Playback#deleteShot} on a thread of its own, waited for {@link #DB_DELETE_MS} at most */
    private String dbDelete(final String path) {
        final String[] out = new String[1];
        Thread t = new Thread(new Runnable() {
            public void run() { String r = Playback.deleteShot(getContentResolver(), path, new boolean[1]); synchronized (out) { out[0] = r; } }
        }, "qr-delete");
        t.setDaemon(true);
        t.start();
        try { t.join(DB_DELETE_MS); } catch (InterruptedException e) {}
        synchronized (out) {
            if (out[0] != null) return out[0];
        }
        dbDeleteStuck = true;
        return "the camera's delete did not answer in " + DB_DELETE_MS + " ms";
    }

    /**
     * A code in a photo: a JPEG scaled down, or the JPEG an ARW carries inside. Small first ({@link QrScan#QUICK} pixels
     * across: a code that fills a fair part of the frame reads there, four times faster), then larger
     * ({@link QrScan#FULL}) only when the small one held none.
     */
    private static String readPhoto(File photo) throws Exception {
        String text = readPhoto(photo, QrScan.QUICK);
        return text != null ? text : readPhoto(photo, QrScan.FULL);
    }

    private static String readPhoto(File photo, int across) throws Exception {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inPreferredConfig = Bitmap.Config.RGB_565;
        Bitmap b;
        if (photo.getName().toUpperCase(java.util.Locale.US).endsWith(".ARW")) {
            ArwPreview.Jpeg j = ArwPreview.locate(photo).pick(false);
            if (j == null) throw new Exception("no preview in the ARW");
            byte[] bytes = new byte[(int) j.length];
            RandomAccessFile raf = new RandomAccessFile(photo, "r");
            try { raf.seek(j.offset); raf.readFully(bytes); } finally { raf.close(); }
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
            o.inSampleSize = QrScan.sample(Math.max(bounds.outWidth, bounds.outHeight), across);
            b = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, o);
        } else {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(photo.getPath(), bounds);
            o.inSampleSize = QrScan.sample(Math.max(bounds.outWidth, bounds.outHeight), across);
            b = BitmapFactory.decodeFile(photo.getPath(), o);
        }
        if (b == null) throw new Exception("the picture did not decode");
        // the luminance only, a row at a time: a quarter of the memory of every pixel at once, which ran out (2026-11-03)
        int w = b.getWidth(), h = b.getHeight();
        byte[] y;
        try {
            y = new byte[w * h];
            int[] row = new int[w];
            for (int r = 0; r < h; r++) {
                b.getPixels(row, 0, w, 0, r, w, 1);
                QrScan.luminance(row, w, y, r * w);
            }
        } finally {
            b.recycle();
        }
        return QrScan.fromLuminance(y, w, h);
    }

    /** what a frame or a photo held: a recipe is offered, anything else said and the scanner goes on */
    private void scanRead(String text, boolean fromPhoto) {
        if (!scanning || promptOpen) return;
        if (text == null) {
            if (fromPhoto) { renderScan(Lang.t("qr_no_code")); log(CardLog.QR, "scan: no code in the photo"); }
            return;                                              // a frame without a code: the next one is read
        }
        log(CardLog.QR, "scan: read " + text);
        switch (QrScan.kind(text)) {
            case QrScan.NOT_RECIPE: {
                long now = System.currentTimeMillis();
                if (fromPhoto || now - notRecipeAt > 4000) { notRecipeAt = now; showToast(Lang.t("qr_not_recipe"), 3000); }
                if (fromPhoto) renderScan(Lang.t("qr_scan_shutter"));
                return;
            }
            case QrScan.NEWER: showToast(Lang.t("qr_newer"), 6000); closeQr(); return;
            case QrScan.UNREADABLE: showToast(Lang.t("qr_unreadable"), 6000); closeQr(); return;
        }
        Recipes.Recipe r = RecipeShare.decode(text);
        List<CustomRecipes.Entry> have = new ArrayList<CustomRecipes.Entry>();
        for (int i = 0; i < library.customCount(); i++) have.add(library.entry(Library.BASE + i));
        String name = CustomRecipes.sharedName(r, have);
        if (name == null) { showToast(Lang.t("qr_already", r.name), 4000); closeQr(); return; }
        scanFound = r; scanName = name;
        qr.cover(Lang.t("qr_scan_title"), "", false, Keys.hints(Keys.H_PAGE, caps));   // read: the ring stops, the question is asked over black
        openPrompt(P_ADD, CustomRecipes.ADD_DEFAULT);
    }

    /** the add question answered Add: the recipe is written to the card and highlighted */
    private void addScanned() {
        Recipes.Recipe r = CustomRecipes.renamed(scanFound, scanName);
        CustomRecipes.Entry e;
        try { e = CustomRecipes.keep(recipeStore(), cardDir, r, madeOn(), null); }
        catch (Throwable t) { log(CardLog.FAIL, "save " + r.name + ": " + t); showToast(Lang.t("custom_save_failed", String.valueOf(t.getMessage())), 0); return; }
        log(CardLog.QR, "added " + r.name + " as " + e.file);
        reloadCustoms();
        follow(r.name);
        stageRecipe(); applyPreview();
        showToast(Lang.t("qr_added", r.name), 4000);
    }

    // ------------------------------------------------------------ favorites (app storage, not the camera store: lost on uninstall)
    private void saveFavorites() {
        favStored = Favorites.encode(favs, library, favStored);
        prefs.edit().putString(Favorites.PREF, favStored).commit();
    }

    /** hold on the centre button: mark / unmark the highlighted recipe, built-in or custom */
    private void toggleFavorite() {
        int pos = favs.indexOf(recipe);
        boolean on = Favorites.toggle(favs, recipe);
        saveFavorites();
        showToast(Favorites.toggleMessage(Recipes.displayName(library.get(recipe)), on), 2500);
        if (overlay == OV_BROWSER && browserGroup == Favorites.GROUP && !on) {
            // unmarked inside the Favorites list: the highlight moves to a neighbour, or back to the brand column when the list is empty
            int next = Favorites.afterRemoval(favs, pos);
            if (next < 0) browserCol = COL_GROUPS;
            else { recipe = next; showRecipe(); applyPreview(); }
        }
        render();
    }


    // ------------------------------------------------------------ custom recipes (the memory card, RECIPES)
    /** the card's recipe folder; null when no card is in or the camera will not say */
    private static File findCardDir() {
        try {
            if (!Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState())) return null;
            return new File(Environment.getExternalStorageDirectory(), CustomRecipes.DIR);
        } catch (Throwable t) { return null; }
    }

    /** the camera's own copy of the custom recipes, in the app's storage: what a format or a new card cannot take */
    private File recipeStore() { return new File(getFilesDir(), CustomRecipes.DIR); }

    /** the model a saved file says it was made on */
    private static String madeOn() { return KeyProbe.prop("model.name"); }

    private void writeLinks(List<CustomRecipes.Entry> entries) {
        try { if (CustomRecipes.writeLinks(cardDir, entries)) log(CardLog.QR, "links: " + CustomRecipes.path(CustomRecipes.LINKS) + " for " + entries.size() + " recipes"); }
        catch (Throwable t) { log(CardLog.FAIL, "links: " + t); }
    }

    /**
     * Reads the card's recipes again. The highlighted custom recipe is followed by name, as its index can move; when it
     * is gone the first listed recipe takes its place. The favorites are decoded again for the new indexes.
     */
    private void reloadCustoms() {
        String keep = library.isCustom(recipe) ? library.get(recipe).name : null;
        cardDir = findCardDir();
        // the camera's copy is the one that counts: the card gets back what it lost, and the camera what the card brought
        CustomRecipes.Synced y = cardDir == null ? null : CustomRecipes.sync(recipeStore(), cardDir);
        CustomRecipes.Loaded l = y == null ? CustomRecipes.load(null) : y.store;
        if (y != null) {
            for (String n : y.imported) log(CardLog.INFO, "recipes: copied " + n + " from the card into the camera");
            for (String n : y.restored) log(CardLog.INFO, "recipes: put " + n + " back on the card");
            for (String p : y.problems) log(CardLog.FAIL, "recipes: " + p);
            if (!y.restored.isEmpty()) showToast(Lang.t("custom_restored", y.restored.size()), 4000);
        }
        library.set(l.entries);
        // each recipe's share link where a computer or a phone can copy it: the camera has no clipboard
        if (isCardOpen()) writeLinks(l.entries); else heldLinks = l.entries;
        List<String> now = new ArrayList<String>(l.skipped);
        if (y != null) now.addAll(0, y.cardSkipped);
        if (!now.equals(skipped)) { skipped = now; skippedShown = false; }
        favs = Favorites.decode(favStored, library);
        if (keep != null) recipe = library.indexOfCustom(keep);
        if (!library.valid(recipe)) recipe = 0;
    }

    /** the files the last load skipped, said once, the first time the Custom group is shown after it */
    private void reportSkipped() {
        if (skippedShown || skipped.isEmpty()) return;
        skippedShown = true;
        showToast(CustomRecipes.skippedMessage(skipped), 0);
    }

    /** the name editor for one of the NAME_* purposes; refused without a card, as nothing could be kept */
    private void openName(int purpose) {
        if (cardDir == null) { showToast(Lang.t("custom_need_card"), 4000); return; }
        if (purpose != NAME_RENAME) {                           // nothing to name if the look is not one a file can hold
            String bad = CustomRecipes.problem(purpose == NAME_NEW ? CustomRecipes.recipe(CustomRecipes.UNTITLED, cur, curCube) : CustomRecipes.recipe(CustomRecipes.UNTITLED, edit, editCube));
            if (bad != null) { showToast(Lang.t("custom_capture_failed", bad), 0); return; }
        }
        nameFor = purpose;
        nameEntry = purpose == NAME_RENAME ? NameEntry.of(library.get(recipe).name)
                : NameEntry.blank(purpose == NAME_COPY ? CustomRecipes.copyName(library.get(recipe).name, library.customNames()) : CustomRecipes.defaultName(library.customNames()));
        nameOpen = true;
        renderName();
    }

    private void renderName() {
        String title = nameFor == NAME_RENAME ? Lang.t("name_title_rename", library.get(recipe).name) : Lang.t("name_title_new");
        keyboard.set(title, nameEntry, Keys.hints(Keys.H_NAME, caps));
        keyboard.setVisibility(View.VISIBLE);
    }

    private void closeName() { if (keyboard != null) keyboard.setVisibility(View.GONE); nameOpen = false; }

    /** keys while the name editor is up: the four-way and the dials move, centre types, trash deletes, MENU cancels */
    private boolean nameKey(int sc) {
        if (turn(sc) != 0) { nameEntry.step(turn(sc)); renderName(); return true; }
        switch (sc) {
            case K_UP: nameEntry.move(-1, 0); break;
            case K_DOWN: nameEntry.move(+1, 0); break;
            case K_LEFT: nameEntry.move(0, -1); break;
            case K_RIGHT: nameEntry.move(0, +1); break;
            case K_ENTER: if (nameEntry.press() == NameEntry.DONE) { nameDone(); return true; } break;
            case K_DELETE: case K_SK2: nameEntry.backspace(); break;
            case K_MENU: case K_SK1:
                swallowMenuUp = true; closeName();
                render(); return true;
            default: return true;
        }
        renderName();
        return true;
    }

    /** OK on the name editor: a name nobody has is kept, anything else says why under the field */
    private void nameDone() {
        String name = nameEntry.value();
        String self = nameFor == NAME_RENAME ? library.get(recipe).name : null;
        String bad = CustomRecipes.nameProblem(name, library.customNames(), self);
        if (bad != null) { nameEntry.setError(bad); renderName(); return; }
        closeName();
        switch (nameFor) {
            case NAME_NEW: if (saveNew(name, cur, curCube)) rememberReopen(); break;   // the camera's own look: the one it holds
            case NAME_COPY: if (saveNew(name, edit, editCube)) writeAll(); break;   // the copy is the look now: stored too
            case NAME_RENAME: renameCustom(name); break;
        }
        render();
    }

    /** keeps {@code rows}, and the cube beside them, as a new custom recipe and highlights it; false when the card refused */
    private boolean saveNew(String name, int[] rows, LutLook.Cube cube) {
        CustomRecipes.Entry e;
        try { e = CustomRecipes.keep(recipeStore(), cardDir, CustomRecipes.recipe(name, rows, cube), madeOn(), null); }
        catch (Throwable t) { log(CardLog.FAIL, "save " + name + ": " + t); showToast(Lang.t("custom_save_failed", String.valueOf(t.getMessage())), 0); return false; }
        reloadCustoms();
        follow(name);
        stageRecipe(); applyPreview();
        showToast(CardGuard.blocked() ? Lang.t("custom_saved", name) : Lang.t("custom_created", name, CustomRecipes.path(e.file)), 5000);
        return true;
    }

    /** an edit of a custom recipe finished: its file takes the new values */
    private boolean saveInPlace() {
        CustomRecipes.Entry e = library.entry(recipe);
        if (cardDir == null) { showToast(Lang.t("custom_need_card"), 4000); return false; }
        try { CustomRecipes.keep(recipeStore(), cardDir, CustomRecipes.recipe(e.recipe.name, edit, editCube), madeOn(), e.file); }
        catch (Throwable t) { log(CardLog.FAIL, "save " + e.recipe.name + ": " + t); showToast(Lang.t("custom_save_failed", String.valueOf(t.getMessage())), 0); return false; }
        reloadCustoms();
        showToast(Lang.t("custom_saved", e.recipe.name), 2500);
        return true;
    }

    private void renameCustom(String name) {
        CustomRecipes.Entry e = library.entry(recipe);
        if (name.equals(e.recipe.name)) return;
        try { CustomRecipes.keep(recipeStore(), cardDir, CustomRecipes.renamed(e.recipe, name), madeOn(), e.file); }
        catch (Throwable t) { log(CardLog.FAIL, "save " + name + ": " + t); showToast(Lang.t("custom_save_failed", String.valueOf(t.getMessage())), 0); return; }
        favStored = Favorites.renameCustom(favStored, e.recipe.name, name);
        prefs.edit().putString(Favorites.PREF, favStored).commit();
        if (e.recipe.name.equalsIgnoreCase(prefs.getString("customRecipe", ""))) prefs.edit().putString("customRecipe", name).commit();
        if (Favorites.key(recipe, library).equals(prefs.getString("appliedRecipe", null)))
            prefs.edit().putString("appliedRecipe", Favorites.CUSTOM_PREFIX + name).commit();   // its applied edit moves with it
        reloadCustoms();
        follow(name);
        stageRecipe();
        showToast(Lang.t("custom_renamed", name), 3000);
    }

    /** highlights the custom recipe just written — unless the reload could not read it back, which leaves the highlight where it is */
    private void follow(String name) { int i = library.indexOfCustom(name); if (i >= 0) recipe = i; }

    /** the delete question answered Delete: the file goes, and its favorite mark; the highlight moves to a neighbour */
    private void deleteCustom() {
        CustomRecipes.Entry e = library.entry(recipe);
        int k = recipe - Library.BASE, favPos = favs.indexOf(recipe);
        try { CustomRecipes.forget(recipeStore(), cardDir, e.file); }
        catch (Throwable t) { log(CardLog.FAIL, "delete " + e.recipe.name + ": " + t); showToast(Lang.t("custom_delete_failed", e.recipe.name, String.valueOf(t.getMessage())), 0); return; }
        favStored = Favorites.forgetCustom(favStored, e.recipe.name);
        prefs.edit().putString(Favorites.PREF, favStored).commit();
        reloadCustoms();                                         // the recipe is gone: the first one stands in
        if (overlay == OV_BROWSER && browserGroup == Favorites.GROUP) {
            int next = Favorites.afterRemoval(favs, favPos);
            if (next < 0) browserCol = COL_GROUPS; else recipe = next;
        } else if (library.customCount() > 0) recipe = Library.BASE + Math.min(k, library.customCount() - 1);
        else if (overlay == OV_BROWSER && browserGroup == Favorites.CUSTOM) browserCol = COL_GROUPS;   // nothing left to highlight
        showRecipe(); applyPreview();
        showToast(Lang.t("custom_deleted", e.recipe.name), 3000);
        render();
    }

    /** the staged values are not the recipe's own: its edits, saved nowhere yet (the line under the name says so) */
    private boolean edited() { return Params.differsFromRecipe(library.get(recipe), edit, editCube); }

    /** edits that would be lost by leaving the recipe: neither saved nor applied — after Apply the camera has them */
    private boolean editsAtRisk() { return edited() && dirty(); }

    /** goes on with {@code go} — leaving the recipe — after asking, when that would drop edits nothing keeps */
    private void unlessEditsLost(Runnable go) {
        if (!editsAtRisk()) { go.run(); return; }
        afterDiscard = go;
        openPrompt(P_DISCARD, CustomRecipes.DISCARD_DEFAULT);
    }

    /**
     * The centre button on the recipe line: pick it. With edits on it, that means going back to the recipe, so ask first —
     * Discard puts its own values back and picks them; saving, copying and applying edits are the buttons under the tabs.
     */
    private void pick() {
        if (!edited()) { writeAll(); return; }
        afterDiscard = new Runnable() { public void run() { stageRecipe(); applyPreview(); writeAll(); } };
        openPrompt(P_DISCARD, CustomRecipes.DISCARD_DEFAULT);
    }

    /** the edit buttons that make sense now: none without edits, or without the full panel to show them on */
    private int[] actions() {
        if (!panelUp(overlay) || !edited()) return new int[0];
        return CustomRecipes.editActions(library.isCustom(recipe), !dirty());
    }

    /** centre on an edit button */
    private void doAction(int action) {
        switch (action) {
            case CustomRecipes.EDIT_SAVE: if (saveInPlace() && dirty()) writeAll(); break;   // custom only; stored too, unless the camera has it already
            case CustomRecipes.EDIT_COPY: openName(NAME_COPY); break;
            case CustomRecipes.EDIT_APPLY: writeAll(); break;
            case CustomRecipes.EDIT_DISCARD:                         // asks first; then the recipe's own values, written too when the camera had the edits
                afterDiscard = new Runnable() { public void run() {
                    boolean applied = !dirty();
                    stageRecipe(); applyPreview();
                    if (applied) writeAll();
                    render();
                } };
                openPrompt(P_DISCARD, CustomRecipes.DISCARD_DEFAULT);
                break;
        }
        render();
    }

    /** the cursor is on the edit buttons and they are on screen — not under the pill, or after the edits went */
    private boolean onButtons() { return line == LINE_ACTIONS && actions().length > 0; }

    /** the cursor is on the tabs, and so the page is in the panel's place; inside: on a value, a colour or a range */
    private boolean onPage() { return line == LINE_TABS && panelUp(overlay); }
    private boolean insidePage() { return onPage() && page.on() != EditPage.ON_TAB; }

    private String[] editLabels() {
        int[] acts = actions();
        String[] s = new String[acts.length];
        for (int i = 0; i < s.length; i++) s[i] = CustomRecipes.editLabel(acts[i]);
        return s;
    }

    /** UP / DOWN: recipe name → edit buttons (while there are edits) → tabs → recipe name */
    private void moveLine(int dir) {
        line = Params.nextLine(line, dir, actions().length > 0);
        if (line == LINE_TABS) page.home();
        actionSel = 0;
        render();
    }

    /** the buttons went away (saved, restored, another recipe): the cursor goes back to the recipe */
    private void settleActions(int count) {
        if (line == LINE_ACTIONS && count == 0) line = LINE_RECIPE;
        if (actionSel >= count) actionSel = Math.max(0, count - 1);
    }

    // ------------------------------------------------------------ live preview (runtime params)
    /**
     * The wheel's preview: the camera's parameters take longer to set than a fast spin takes per click, so a spin
     * moves the panel or list at once and sets the camera when the wheel rests (PREVIEW_SETTLE_MS).
     */
    private void previewLater() { handler.removeCallbacks(previewSoon); handler.postDelayed(previewSoon, PREVIEW_SETTLE_MS); previewPending = true; }

    /** a preview still waiting goes to the camera now: before a shot, which must take the look on screen */
    private void flushPreview() { if (previewPending) applyPreview(); }

    private void applyPreview() {
        handler.removeCallbacks(previewSoon); previewPending = false;   // this one supersedes a wheel's pending one
        if (camera == null) return;
        try {
            Map<String, String> wanted = Params.preview(edit);
            if (previewOk && wanted.equals(previewSent)) return;  // only profile rows moved: the camera already has the rest
            previewSent = null;
            Camera.Parameters p = camera.getParameters();
            for (Map.Entry<String, String> e : wanted.entrySet()) p.set(e.getKey(), e.getValue());
            camera.setParameters(p);
            previewOk = true;
            previewSent = wanted;
            Camera.Parameters back = camera.getParameters();     // what the camera kept: a dropped value throws nothing (#104)
            Map<String, String> got = new java.util.HashMap<String, String>();
            for (String k : wanted.keySet()) got.put(k, back.get(k));
            String dropped = CardLog.previewDropped(wanted, got);
            if (dropped.length() > 0) logPreview(Recipes.displayName(library.get(recipe)) + ": not kept  " + dropped);
            String mode = back.get(CardLog.MODE_KEY);              // read anyway: a dial turned with the app open costs nothing more
            if (mode != null && !mode.equals(lastMode)) { log(CardLog.INFO, "mode " + lastMode + " > " + mode); lastMode = mode; }
        } catch (Throwable t) { previewOk = false; previewErr = String.valueOf(t.getMessage()); logPreview("parameters refused: " + previewErr); }
        finally { ispSync(false); lutSync(false); }              // the profile and mixer rows: the image processor, a moment later
    }

    // ------------------------------------------------------------ UI
    private void showToast(String msg, int ms) {
        float room = getResources().getDisplayMetrics().widthPixels - toast.getPaddingLeft() - toast.getPaddingRight();
        ViewGroup.MarginLayoutParams at = (ViewGroup.MarginLayoutParams) toast.getLayoutParams();
        StringBuilder text = new StringBuilder();                  // our own line breaks: a TextView's split words
        for (String line : TextFit.lines(msg, new TextFit.Width() {
            public float of(String s, int start, int end) { return toast.getPaint().measureText(s, start, end); }
        }, room - at.leftMargin - at.rightMargin)) text.append(text.length() > 0 ? "\n" : "").append(line);
        toast.setText(text); toast.setVisibility(View.VISIBLE);
        handler.removeCallbacks(hideToast);
        if (ms > 0) handler.postDelayed(hideToast, ms);
    }

    private void render() {
        Recipes.Recipe r = library.get(recipe);
        boolean dirty = dirty();
        String pos = Favorites.wheelPosition(wheelGroup, recipe, favs, library);
        page.settle(editCube);                                       // another recipe under it may lack the tab
        boolean onPage = onPage();                                   // over live view, in the panel's place
        pageView.setVisibility(onPage ? View.VISIBLE : View.GONE);
        if (onPage) {
            panel.setVisibility(View.GONE); mini.setVisibility(View.GONE); sponsor.setVisibility(View.GONE); picker.setVisibility(View.GONE);
            String warning = Params.metaLine(edit, previewOk ? null : previewErr);
            boolean unseen = lutUnseen && (page.tab() == EditPage.MIXER || page.tab() == EditPage.GRADING);
            pageView.set(page, edit, editCube, Recipes.displayName(r), dirty, edited(),
                    unseen ? Lang.t(IspBodies.liveViewApart(ispModel, ispFw) ? "lut_photos_only" : "lut_unseen") : warning.isEmpty() ? null : warning, editLabels(), overlay != OV_QUIET);
            return;
        }
        picker.setVisibility(overlay == OV_BROWSER ? View.VISIBLE : View.GONE);
        sponsor.setText(DevTools.sponsorLine());                     // the README's ask, small, over the live view
        sponsor.setVisibility(overlay == OV_FULL ? View.VISIBLE : View.GONE);   // Full only; No keys, Label and Hidden hide it
        if (overlay == OV_BROWSER) { panel.setVisibility(View.GONE); mini.setVisibility(View.GONE); picker.set(recipe, browserCol, browserGroup, favs, library, cardDir != null); return; }
        if (panelUp(overlay)) {
            panel.setVisibility(View.VISIBLE); mini.setVisibility(View.GONE);
            name.setText(Recipes.displayName(r));
            name.setTextColor(line == LINE_RECIPE ? ACCENT : WHITE);
            String original = Recipes.originalName(r);            // a translated name keeps the canonical one under it
            nameOriginal.setText(original == null ? "" : original);
            nameOriginal.setVisibility(original == null ? View.GONE : View.VISIBLE);
            count.setText(Favorites.wheelCount(wheelGroup, recipe, favs, library));
            tag.setText(Lang.t("tag_jpeg_only"));                    // a Picture Effect: the camera drops it under RAW
            tag.setTextColor(ACCENT);
            tag.setVisibility(edit[R_PE] != 0 ? View.VISIBLE : View.GONE);
            fav.setVisibility(favs.contains(recipe) ? View.VISIBLE : View.GONE);
            // two questions, two badges: does the camera have what you see (ACTIVE / PREVIEW), and is it the recipe as it was (EDITED)
            if (dirty) { badge.setText(Lang.t("state_preview")); badge.setBackgroundResource(R.drawable.badge_warn); }
            else { badge.setText(Lang.t("state_active")); badge.setBackgroundResource(R.drawable.badge_ok); }
            editedBadge.setText(Lang.t("state_edited"));
            editedBadge.setVisibility(edited() ? View.VISIBLE : View.GONE);
            String m = Params.metaLine(edit, previewOk ? null : previewErr);   // warnings only: the values are on the tabs
            meta.setText(m);
            meta.setVisibility(m.isEmpty() ? View.GONE : View.VISIBLE);
            int[] acts = actions();
            settleActions(acts.length);
            actionsRow.setVisibility(acts.length > 0 ? View.VISIBLE : View.GONE);
            for (int i = 0; i < actionBtn.length; i++) {
                if (i >= acts.length) { actionBtn[i].setVisibility(View.GONE); continue; }
                boolean on = line == LINE_ACTIONS && i == actionSel;
                actionBtn[i].setVisibility(View.VISIBLE);
                actionBtn[i].setText(CustomRecipes.editLabel(acts[i]));
                actionBtn[i].setBackgroundResource(on ? R.drawable.chip_sel : R.drawable.chip);
                actionBtn[i].setTextColor(on ? INK : WHITE);
            }
            tabsView.setTabs(page, edit, editCube);
            hints.setVisibility(overlay == OV_QUIET ? View.GONE : View.VISIBLE);
            hints.setMode(line == LINE_ACTIONS ? Keys.H_ACTIONS : HintBar.RECIPE);
        } else if (overlay == OV_PILL) {
            panel.setVisibility(View.GONE); mini.setVisibility(View.VISIBLE);
            mini.setText(Params.miniLine(r, pos, cur, edit, dirty));
        } else {
            panel.setVisibility(View.GONE); mini.setVisibility(View.GONE);
        }
    }

    /**
     * A key with the cursor on the tabs; false for one that works as elsewhere: the shutter, half pressed or whole, and on
     * the tab itself what the panel does with Fn, trash and MENU.
     */
    private boolean pageKey(int sc) {
        int did = page.key(sc, edit, editCube, recipeQuality(library.get(recipe)));
        if (did == EditPage.PASS) return false;
        if (isMenu(sc)) swallowMenuUp = true;                        // it went back a step: its release does not leave the app
        if (did == EditPage.QUALITY_PICKED) qualityChanged();
        if (did == EditPage.CHANGED || did == EditPage.QUALITY_PICKED) previewLater();   // live view follows once the wheel rests
        if (did != EditPage.NOTHING) render();
        return true;
    }

    // ------------------------------------------------------------ input
    /** left / right on the edit buttons, wrapping */
    private void moveAction(int dir) { int n = actions().length; if (n > 0) actionSel = (actionSel + n + dir) % n; render(); }

    /** Fn, or Browse recipes: the brand list, whose highlight previews other recipes — after asking, when that would drop edits */
    private void browse() { unlessEditsLost(new Runnable() { public void run() { openBrowser(true); } }); }

    /** MENU: out of the app — after asking, when that would drop edits */
    private void leave() { unlessEditsLost(new Runnable() { public void run() { finish(); } }); }

    /**
     * The wheel, or left / right on the recipe line: the next recipe of the group it was last picked from — after asking,
     * when that would drop edits.
     */
    private void nextRecipe(final int dir) {
        unlessEditsLost(new Runnable() { public void run() {
            recipe = Favorites.wheel(wheelGroup, recipe, dir, favs, library); showRecipe(); previewLater(); render();
        } });
    }

    /**
     * Brand column: the group above / below, its first recipe previewed. An empty Favorites or Custom list leaves the
     * recipe alone.
     */
    private void nextGroup(int dir) {
        browserGroup = Favorites.nextGroup(browserGroup, dir);
        int land = Favorites.landing(browserGroup, favs, library);
        if (land >= 0) { recipe = land; showRecipe(); previewLater(); }
        if (browserGroup == Favorites.CUSTOM) reportSkipped();
        render();
    }

    private void openBrowser(boolean open) {
        if (open) panelBefore = overlay;
        overlay = open ? OV_BROWSER : fullPanel(); line = LINE_RECIPE;
        browserGroup = Favorites.openingGroup(favs, recipe, library, wheelGroup);
        browserCol = COL_RECIPES;
        if (open && browserGroup == Favorites.CUSTOM) reportSkipped();
        render();
    }

    /** recipe column: the next / previous recipe of the group the browser is on, wrapping */
    private void nextInGroup(int dir) {
        int to = Favorites.nextIn(browserGroup, recipe, dir, favs, library);
        if (to < 0) return;
        recipe = to;
        showRecipe(); previewLater(); render();
    }

    /** the recipe column is not reachable while the Favorites or Custom list is empty */
    private boolean enterRecipeColumn() {
        if (!Favorites.hasRecipes(browserGroup, favs, library)) { showToast(Favorites.emptyHint(browserGroup), 3000); return false; }
        browserCol = COL_RECIPES; render(); return true;
    }

    /** the centre button on a recipe in the browser: close it, leaving that recipe previewed */
    private void pickInBrowser() {
        if (!Favorites.key(recipe, library).equals(prefs.getString("appliedRecipe", null))) forgetAppliedEdit();   // a new one chosen
        rememberReopen();                                        // a recipe chosen in the list is where the app reopens
        wheelGroup = browserGroup;                               // and its group is what the wheel loops through
        prefs.edit().putString("wheelGroup", Favorites.wheelKey(wheelGroup)).commit();
        openBrowser(false); showToast(Lang.t("status_recipe_previewed", Recipes.displayName(library.get(recipe))), 3000);
    }

    /** the reset question answered Reset: the factory look, stored — the same store as a centre press */
    private void storeFactory() {
        overlay = fullPanel(); line = LINE_RECIPE;
        recipe = Recipes.FACTORY; stageRecipe();
        wheelGroup = Favorites.ALL;                              // the wheel loops through All again, not the folder it was in
        prefs.edit().putString("wheelGroup", Favorites.wheelKey(wheelGroup)).commit();
        lutForce = true;                                         // the 3D LUT is part of what Reset undoes: the camera's own LUT again, even when the app thinks it already is
        applyPreview(); lutSync(true); render();
        writeAll();
    }

    /** trash: full panel → no keys → pill → hidden → full; the browser is not in the cycle */
    private void cycleOverlay() { stepPanel(+1); render(); }

    /**
     * The panel state chosen with trash or the menu row, kept for the next opening (issue #203). The full panel that the
     * browser or a reset brings up is not a choice, so it is not kept.
     */
    private void stepPanel(int dir) {
        overlay = DevTools.nextPanel(overlay, dir);
        prefs.edit().putInt("panel", overlay).commit();
    }

    /** the full panel to come back to from the browser: without its legend if that is how it was left, else with it */
    private int fullPanel() { return Params.fullPanel(overlay, panelBefore); }

    /** MENU held past HOLD_MS: the app menu, or out of the key logger; its release is swallowed either way */
    private void menuHoldFired() {
        if (menuKeyHold.fire() != Keys.Hold.HOLD) return;
        swallowMenuUp = true;
        if (logging) { stopLogger(); showToast(Lang.t("status_logger_stopped", cardRoot() != null ? CardLog.path(CardLog.KEYS) : DevTools.KEY_LOG), 4000); return; }
        if (running || promptOpen || menuOpen || nameOpen || insidePage()) return;
        if (overlay == OV_BROWSER) { if (onCustomRow()) openPrompt(P_OPTIONS, CustomRecipes.OPT_DEFAULT); return; }
        if (menuHoldArms(overlay, insidePage())) openMenu(DevTools.LEVEL_APP);
    }

    /** the brand list's highlight is on a custom recipe, whose options a MENU hold opens */
    private boolean onCustomRow() { return overlay == OV_BROWSER && browserCol == COL_RECIPES && library.isCustom(recipe); }

    /** trash held past HOLD_MS: ask to reset — unless the camera says the key is already up, and its release got lost */
    private void trashHoldFired() {
        if (trash.fire() != Keys.Hold.HOLD) return;
        if (running || promptOpen || menuOpen || nameOpen || insidePage()) { trash.reset(); return; }
        if (!trashHoldActs(KeyProbe.isDown(trashScan))) { trash.reset(); trashPress(); return; }   // a press whose release never came
        if (overlay == OV_BROWSER) openBrowser(false);
        askReset();
    }

    /** trash pressed and released before the hold: close the brand list, or step the panel full → label → hidden → full */
    private void trashPress() {
        if (running || promptOpen || menuOpen || nameOpen || insidePage()) return;
        if (overlay == OV_BROWSER) openBrowser(false); else cycleOverlay();
    }

    private boolean browserKey(int sc) {
        int dir = sc == K_UP ? -1 : sc == K_DOWN ? +1 : turn(sc);
        if (dir != 0) { if (browserCol == COL_GROUPS) nextGroup(dir); else nextInGroup(dir); return true; }
        switch (sc) {
            case K_LEFT: case K_RIGHT: if (browserCol == COL_RECIPES) { browserCol = COL_GROUPS; render(); } else enterRecipeColumn(); return true;
            case K_MENU: case K_SK1:
                // on a custom recipe MENU is press / hold: the release closes the list, a hold opens the recipe's options
                if (onCustomRow()) { if (menuKeyHold.down(0) == Keys.Hold.ARM) handler.postDelayed(menuHold, HOLD_MS); return true; }
                swallowMenuUp = true; openBrowser(false); return true;
            case K_FN: openBrowser(false); return true;
            case K_DELETE: case K_SK2: armTrash(sc); return true;       // closes the list on the release; a hold asks to reset
            case K_S1: try { camera.autoFocus(null); } catch (Throwable t) { logPreview("autofocus refused: " + t); } return true;
            case K_S2: shootKey(); return true;
        }
        return true;
    }

    /** handle keys before any focusable view (a scrolling one would otherwise eat LEFT/RIGHT) */
    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (self != null && !selfKey && !self.asks()) {          // the self test presses the keys: a person's do nothing but stop it
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0 && isMenu(e.getScanCode())) { self.stop(selfApp); showToast(self.progress(), 0); }
            return true;
        }
        if (e.getAction() == KeyEvent.ACTION_DOWN) return onKeyDown(e.getKeyCode(), e);
        if (e.getAction() == KeyEvent.ACTION_UP) return onKeyUp(e.getKeyCode(), e);
        return super.dispatchKeyEvent(e);
    }

    /** whether a hold on the centre button marks a favorite where the user is now */
    private boolean holdMarksFavorite() { return Params.holdMarksFavorite(overlay, line, browserCol); }

    /** the centre button pressed: the short action waits for the release, a hold becomes "favorite" (a custom recipe's options) */
    private void enterDown(int repeat) {
        if (enter.down(repeat) != Keys.Hold.ARM) return;          // key repeat while held
        if (holdMarksFavorite()) handler.postDelayed(enterHold, HOLD_MS);
    }

    /** the centre button released before the hold fired: what ENTER used to do on the press */
    private void enterUp() {
        handler.removeCallbacks(enterHold);
        if (enter.up() != Keys.Hold.SHORT || menuOpen) return;   // a menu opened while it was held: the release is not a pick
        switch (Params.enterAction(overlay, line, browserCol)) {
            case ENTER_BROWSER_COLUMN: enterRecipeColumn(); break;
            case ENTER_BROWSER_PICK: pickInBrowser(); break;
            case ENTER_PICK: pick(); break;
            default: if (onButtons()) { int[] acts = actions(); if (actionSel < acts.length) doAction(acts[actionSel]); }   // the tabs take the centre button on the press (pageKey)
        }
    }

    /** trash pressed: nothing happens yet — the release hides the panel, a hold past HOLD_MS asks to reset */
    private void armTrash(int sc) {
        trashScan = sc;
        if (trash.down(0) == Keys.Hold.ARM) handler.postDelayed(trashHold, HOLD_MS);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent e) {
        int sc = e.getScanCode();
        if (logging) return logKey(e, true);
        if (turn(sc) != 0 && Keys.stale(e.getEventTime(), SystemClock.uptimeMillis())) return true;   // the wheel stopped since: a backlog
        if (e.getRepeatCount() > 0 && oneShot(sc)) return true;  // held Fn / trash / MENU / centre act once
        if (isMenu(sc) && menuKeyHold.isDown()) return true;     // still the press that opened the menu: not a second press
        if (isTrash(sc) && trash.isDown()) return true;          // still the press that hid the panel
        if (running) return runKey(sc);
        if (promptOpen) return promptKey(sc);
        if (nameOpen) return nameKey(sc);
        if (qrOpen) return qrKey(sc);
        if (menuOpen && menuPage == PAGE_TRANSFER && transfer != null) return transferKey(sc, e.getRepeatCount());
        if (menuOpen) return menuKey(sc);
        if (onPage() && pageKey(sc)) return true;
        if (insidePage() && keyCode == KeyEvent.KEYCODE_BACK) { page.home(); render(); return true; }
        if (sc == K_ENTER) { enterDown(e.getRepeatCount()); return true; }
        if (sc == K_AEL || sc == K_C1 || sc == K_DISP) return true;   // not bound on any screen (issue #18)
        if (overlay == OV_BROWSER && sc != K_PLAY) return browserKey(sc);
        int step = turn(sc);
        if (step != 0) {                                         // any wheel or dial: along the line the highlight is on
            if (onButtons()) moveAction(step); else nextRecipe(step);
            return true;
        }
        switch (sc) {
            case K_LEFT: case K_RIGHT: {
                int dir = e.getScanCode() == K_RIGHT ? +1 : -1;
                if (onButtons()) moveAction(dir); else nextRecipe(dir);
                return true;
            }
            case K_UP: case K_DOWN: {
                if (!panelUp(overlay)) return true;
                moveLine(e.getScanCode() == K_DOWN ? +1 : -1);
                return true;
            }
            case K_FN: browse(); return true;
            case K_DELETE: case K_SK2: armTrash(sc); return true;       // hides on the release; a hold asks to reset
            case K_S1: try { camera.autoFocus(null); } catch (Throwable t) { logPreview("autofocus refused: " + t); } return true;
            case K_S2: shootKey(); return true;
            case K_MENU: case K_SK1:
                if (menuHoldArms(overlay, insidePage()) && menuKeyHold.down(0) == Keys.Hold.ARM) handler.postDelayed(menuHold, HOLD_MS);
                return true;                                     // exit waits for the release, unless the hold fires first
            case K_PLAY: return true;
        }
        if (keyCode == KeyEvent.KEYCODE_BACK) { leave(); return true; }
        return super.onKeyDown(keyCode, e);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent e) {
        int sc = e.getScanCode();
        if (logging) return logKey(e, false);
        // the hold bookkeeping runs on every release, whatever is on screen, or a lost release would block the next press
        if (isTrash(sc)) { handler.removeCallbacks(trashHold); if (trash.up() == Keys.Hold.SHORT) trashPress(); }
        if (isMenu(sc)) { handler.removeCallbacks(menuHold); menuKeyHold.up(); }
        if (sc == K_ENTER && (promptOpen || nameOpen || running)) { handler.removeCallbacks(enterHold); enter.reset(); }
        if (promptOpen || nameOpen) { if (isMenu(sc)) swallowMenuUp = false; return true; }
        if (qrOpen) {                                            // the shutter and focus releases; nothing else leaves the screen
            if (sc == K_S2) cancelCapture();
            if (sc == K_S1) try { camera.cancelAutoFocus(); } catch (Throwable t) {}
            return true;
        }
        if (running) return true;                               // the release of whatever key started or stopped the run
        if (turn(sc) != 0) return true;
        switch (sc) {
            case K_ENTER: enterUp(); return true;
            case K_FN: return true;
            case K_MENU: case K_SK1:
                if (swallowMenuUp) { swallowMenuUp = false; return true; }
                if (overlay == OV_BROWSER) { openBrowser(false); return true; }   // a short press on a custom recipe's row
                leave(); return true;
            case K_S1: try { camera.cancelAutoFocus(); } catch (Throwable t) {} return true;
            case K_S2: cancelCapture(); return true;
            case K_UP: case K_DOWN: case K_LEFT: case K_RIGHT: case K_PLAY: case K_DISP:
            case K_DELETE: case K_SK2: case K_C1: case K_AEL: return true;
        }
        return super.onKeyUp(keyCode, e);
    }
}
