# Development notes

Reverse-engineering notes, the settings-store map, and how to build Recipe Lab.
For using the app, see the [README](../README.md). For the branch/commit/release rules,
see [CONTRIBUTING.md](CONTRIBUTING.md).

---

**Contents**

- [Source layout](#source-layout)
- [Settings slots](#settings-slots)
- [App menu and developer menu](#app-menu-and-developer-menu)
- [Exit rule](#exit-rule)
- [Live preview](#live-preview)
- [Custom recipes](#custom-recipes)
- [Transfer to phone](#transfer-to-phone)
- [Keys on every body](#keys-on-every-body)
- [Developing on WSL](#developing-on-wsl)
- [Building](#building)
- [Unit tests](#unit-tests)
- [Installing on the camera](#installing-on-the-camera)
- [Versioning](#versioning)
- [Adding recipes](#adding-recipes)

---

## Source layout

```
AndroidManifest.xml            package com.voxivoid.recipelab
src/com/voxivoid/recipelab/
  MainActivity.java            UI state, key handling, the camera (CameraEx via reflection), store + sync
  Params.java                  the parameter rows: slot ids, store encodings, preview parameters, the panel's
                               lines, HUD strings — pure functions, no Android, covered by test/
  Recipes.java                 the 89-entry table (the factory look, FACTORY, first in Sony, then the 76 others, then the
                               twelve picture profiles in Pic Profiles), brands,
                               GROUP_START / GROUP_COUNT, list navigation
  Favorites.java               the favorites list: stored by name in the app's preferences, and how the browser
                               walks the All, Favorites and Custom groups, and the wheel's loop — pure functions, no
                               Android, covered by test/
  CustomRecipes.java           custom recipes on the memory card: what a recipe may hold, names, file names, and reading /
                               writing the RECIPES folder — no Android, covered by test/
  RecipeFormats.java           the custom recipe file's versions: which RecipeFormat reads a file (its format line) and
                               which writes one (the newest); RecipeFormat.java is a version, RecipeFormatV1.java format 1,
                               RecipeFormatV2.java format 2 (format 1 plus the camera family)
  RecipeShare.java             a recipe as a share link / QR code (Recipe share code); io/nayuki/qrcodegen draws the QR
  RecipeShareV3.java           version 3 of the link: a recipe with a mixer, grading or LUT as one small number
  QrScan.java                  Read Recipe QR Code: a code in a frame or a photo (com/google/zxing), what it holds, the
                               pictures a shutter press added (to read, then delete) — no Android, covered by test/
  QrView.java                  Canvas-drawn QR screens: a recipe's code, the scanner's frame, the black cover with its
                               ring, Share's card with its rows
  RecipeCardLayout.java        the picture Share saves: shapes, where everything goes (Recipe Lab Studio's
                               numbers) — no Android, covered by test/; CardPainter.java draws it
  Playback.java                a picture into playback as a photo the camera took (decode, scale, write rows, export) and
                               a shot deleted the camera's way; NativePlayback.java + jni/playback.c, jni/canvas.c write
                               the rows; ImageCanvas.java the sizes and memory checks — covered by test/
  Dcf.java                     the camera's DCF folders: the JPEGs under DCIM, and the folder / file numbers the picture
                               database files a photo under — no Android, covered by test/
  CardLog.java                 the shareable logs on the card, RECIPLAB/LOGS: LOG.TXT (opens, writes, failures, preview
                               values the camera did not keep, the shutter, crashes) and DIFF.TXT (the snapshot tool),
                               line format and roll-over — no Android, covered by test/
  ProfileLog.java              RECIPLAB/PROFILES.TXT: which picture profile the camera held after which photo, for Recipe Lab
                               Studio — no Android, covered by test/
  LutOn.java                   which look the 3D LUT holds, for PROFILES.TXT: confirmed, or told from the camera's saved table
  LutLook.java                 what a recipe puts in the camera's 3D LUT: the .cube look, the mixer, the grade, composed into the
                               table the root helper adds; its lines in a recipe file and in LUT/look.txt — no Android,
                               covered by test/. LutMix.java the mixer and tone step, LutGrade.java the grading step,
                               LutModel.java what the LUT's grid stands for in colour (docs/A6000_3D_LUT.md)
  LutChart.java                the colour chart shots (developer menu): the nine test tables, what the helper's answers
                               mean, the way back, RECIPLAB/CHART.TXT for tools/lut-chart.py — no Android, covered by test/
  EditPage.java                the tabs of a recipe's settings: which value the cursor is on, what each key does, what is
                               marked, the tracks' colours — no Android, covered by test/. EditPageView.java draws them
  Library.java                 one index over the table's recipes and the custom ones after it: the wheel, the panel's
                               count — no Android, covered by test/
  NameEntry.java               the name editor: placeholder, capitals, delete, walking the keyboard grid — no Android,
                               covered by test/
  DevTools.java                the app menu and developer menu rows, the About and key-logger lines, and the sample
                               run's delays, messages and manifest — pure functions, no Android, covered by test/
  Keys.java                    scan codes, the press / hold gesture, the trash-hold guard, and the legend for the
                               keys a body has — pure functions, no Android, covered by test/
  KeyProbe.java                asks the camera which keys it has and which model it is (Sony classes by reflection);
                               every answer is null off the camera — no Android, covered by test/
  Lang.java                    the display language: the language choices, what Auto resolves to, and the lookup
                               every word on screen goes through — no Android, covered by test/ (docs/LOCALIZATION.md)
  TextEn.java                  the English text, key by key: the source, and what every other table falls back to
  TextZhHans.java, TextZhHant.java   Simplified and Traditional Chinese, plus the recipe / brand / style names
  TextJa.java, TextKo.java, TextVi.java   Japanese, Korean and Vietnamese, the same way
  UiFont.java                  the typeface of each language: the camera's for English and Vietnamese, assets/fonts for the rest
  res/raw/ids.txt              every settings entry of 16 bytes or less, used by the snapshot/diff tool
  PickerView.java              Canvas-drawn brand browser (All, Favorites, Custom, then the brands; an empty group says how to fill it)
  KeyboardView.java            Canvas-drawn name editor: the field and NameEntry's keyboard grid
  MenuView.java                Canvas-drawn full-screen list: the app menu, the developer menu (rows with drawn icons, DevTools.icons; some with a
                               value left / right change in place, between drawn arrows), and read-only pages
                               (About, the key logger)
  TextFit.java                 text cut to a width with an ellipsis, or wrapped onto a few lines (MenuView's pages); the
                               width comes from the caller's Paint — no Android, covered by test/
  Legend.java                  Canvas-drawn key icons and the favorite star, wrapped onto more lines when a row does not fit (Keys.lineCounts; camera font has no symbol glyphs).
                               Draws what Keys.hints builds: the four-way and the wheel are left out as self-evident,
                               a hold is its key's icon labelled "(hold)", and Fn, where the body has it, sits before
                               MENU when both close the list ("Fn / MENU close")
  StarView.java                the star next to the recipe name when it is a favorite
  SponsorLine.java             the small "Love this app? Leave a tip!" line, with a drawn heart, at the top of
                               the live view on the Full panel only (DevTools.sponsorLine, Ko-fi); the About page lists Ko-fi and GitHub Sponsors
  HintBar.java                 legend view under the panel (uses Legend)
  NativeBackup.java            JNI: read / write / attr / sync
  transfer/                    Transfer to phone (see Transfer to phone): the camera hotspot and the protocol 8 HTTP
                               server for Recipe Lab Studio — no Android in it but Hotspot, HotspotP2p and TransferMode, covered by test/
jni/jni.cpp                    Backup_read / Backup_write / Backup_sync_all via OpenMemories-Platform
jni/platform/                  git submodule: ma1co/OpenMemories-Platform
res/                           layout, shape drawables, launcher icon
assets/fonts/                  the CJK fonts: Noto Sans CJK SC / TC / JP / KR cut down to what the tables use (OFL)
test/com/voxivoid/recipelab/   JUnit tests for the camera-free classes (see Unit tests); transfer/ for the server
test/com/sony/scalar/sysutil/  test doubles of the Sony classes KeyProbe reflects on
build.sh                       the build: ndk-build, aapt, javac, d8, zipalign, apksigner
build.cmd                      the same seven steps on Windows
tools/                         version computation, bumping, the unit tests, the CI gates, the font subsetter, and
                               transfer-host-server.sh (the transfer server on a desktop, for the phone app's tests)
```

## Settings slots

Found by disassembling the camera app's parameter registration in `libObj.so`):

| setting | id | notes |
|---|---|---|
| Creative Style | `0x01070175` | index in the runtime `color-mode-values` list (verified by menu diff: 1 standard, 2 vivid, 3 neutral, 6 mono, **14 sepia**). 13 is a style the menu never selected for us, so `Recipes.STYLE_NAMES[13]` is `null` and the Style tab skips it; 4..12 are still guessed from the runtime list order and each needs its own menu diff |
| Contrast | `0x01070178` | signed byte |
| Saturation | `0x01070187` | signed byte, keep it in -3..+3 (see [Adding recipes](#adding-recipes)) |
| Sharpness | `0x0107018a` | signed byte |
| NEX-5R, NEX-5T, NEX-6: contrast / saturation / sharpness per style | `0x01070735` / `0x01070742` / `0x0107074f` + style position | signed byte. These menus ("My Style") keep each adjustment per style, in runs of 13, and never read the three slots above (#174). The firmware of all three (NEX-5R 1.03, NEX-5T 1.01, NEX-6 1.03; `libObj.so` and `viewUnified2.so`) holds one table of the 13 styles in menu order: Standard 0, Vivid 1, Neutral 9, Clear 10, Deep 11, Light 12, Portrait 5, Landscape 6, Sunset 7, Night 2, Autumn 3, then B&W 8 and Sepia 4 with contrast and sharpness only (`Params.styleAdjIndex`). NEX-5T menu diffs confirmed six of them. No other app-capable body's latest firmware has that table (checked: A5000, A5100, A6000, A6300, A6500, A7, A7 II, A7R, A7R II, A7S, A7S II, A77 II, A99 II, RX100 III/IV/V, RX10 II, HX60, HX400; RX1R II, RX10 III, HX90, WX500 and A68 have no updater on Sony's site): they keep the shared slots. On the three (`Params.perStyleAdjust`, by `model.name`) the app reads and writes the staged style's slots, all three when the style changes. Only the NEX-5T was diffed; the NEX-5R and NEX-6 rest on the firmware |
| Picture Profile no. | `0x0107031c` | 0 off. On no tab: every staged recipe writes 0, clearing the PP3 that the old matrix recipes stored (#38). Opening the app with it non-zero asks to write 0 on its own (#90). PP3's alternate matrix did not hold on the A6000, so the app no longer uses it |
| WB mode | `0x01070019` | 1 auto, 14 colour temperature |
| WB Kelvin | `0x01070018` | Kelvin / 100 |
| WB A-B / G-M | `0x01070017` / `0x01070016` + per-mode copies: AWB `0x0107067f` / `0x0107067e`, colour temp `0x01070683` / `0x01070682` | signed, magenta positive (menu G1 = 0xff). The camera applies the per-mode copy (verified end-to-end) |
| Picture Effect | `0x010706f1` | index in `picture-effect-values` (verified: Retro = 4) |
| Effect sub-setting | `0x010709d8` high-key tint · `0x010706f3` toy tone · `0x010706ee` partial-colour hue · `0x010706ef` posterization | index in the runtime value list (high-key tint verified) |
| Exposure bias | `0x010700b8` + copy `0x01070c7f` | 1/3 EV steps, signed (verified: +0.7 = 2); both written when `0x01070c7f` exists on the body (#84) |
| DRO | `0x01070104` (+ level byte `0x01070775`) | Off 0, Auto 1, Lv1–5 = 2–6; level byte 1 for Off/Auto, Lv n = n+1 (verified) |
| Quality: file format | `0x01070013` (+ mirror `0x01070aa9`) | RAW = 1, RAW+JPEG = 2, JPEG = 0 (verified) |
| Quality: JPEG level | `0x01070014` (+ mirror `0x01070aaa`) | Std = 0, Fine = 1 (verified) |

## App menu and developer menu

**Holding MENU** (600 ms) on the live screen opens the app menu, full screen (`MenuView`, rows and strings in `DevTools`). Up /
down or the wheel move, the centre button runs a row, a short MENU goes back a level and then closes it. It opens on
**Browse recipes**, so a body without Fn is hold MENU → centre away from the brand list:

| row | what it does |
|---|---|
| **Browse recipes** | the brand list, as Fn opens it |
| **New recipe** | the name editor, then the camera's current *stored* settings become a custom recipe ([Custom recipes](#custom-recipes)) |
| **Transfer to phone** | a page of the menu that starts the camera's hotspot and serves the memory card for Recipe Lab Studio until MENU — [Transfer to phone](#transfer-to-phone) |
| **Panel visibility** | a value — *Full* / *No keys* / *Label* / *Hidden* (`DevTools.PANELS`) — that left / right step through in place, wrapping, with the menu left open; centre steps forward. The same states trash cycles. *No keys* (`OV_QUIET`) is the full panel, tabs and all (`Params.panelUp`), without the `HintBar` legend; closing the browser returns to it if it was left on it. The state chosen, with trash or here, is kept in the preferences as `panel` (the `OV_*` value) and the app opens in it (`DevTools.restoredPanel`); the full panel that closing the browser or a reset brings up is not kept |
| **Language** | a value — *Auto* / *English* / *简体中文* / *繁體中文* / *日本語* / *한국어* / *Tiếng Việt* — stepped the same way, kept in the app's preferences under `language` by code (`Lang.CODES`). The app redraws in it at once. *Auto* follows the camera's locale (`Lang.fromLocale`); each language's name is drawn in its own script and font. See [LOCALIZATION.md](LOCALIZATION.md) |
| **Reset settings** | asks `DevTools.resetTitle()` (Cancel highlighted), then stages `Recipes.FACTORY` and stores it (`writeAll`, so the quality prompt still asks when it must). The same look as **Factory**, the first Sony recipe, which is in the list like the others (it was hidden once, and users went looking for it) |
| **Save a bug report** | `saveReport()`: one file, `RECIPLAB/REPORT.TXT`, replaced on every save — the header, mode and `STATE` as of now, then the end of `LOG1.TXT` + `LOG.TXT` (48 KB), of `LOCKS.TXT`, `DIFF.TXT` and `KEYS.TXT` (8 KB each) and every camera parameter (`CardLog.report`). No card: a toast says so. Its fourth line, after the title, the `saved` timestamp and the header, is the app as shown (`CardLog.app`: the recipe, ACTIVE / PREVIEW, EDITED, the language, the custom recipes and any skipped file, the favorites), and the header carries the firmware (`KeyProbe.firmware`), so the bug form asks for this file and a description only, as most reporters are not developers |
| **About** | the installed version (from `PackageManager` — never a string in the source, `tools/check-version.sh`), `model.name`, the firmware version (`ScalarProperties.getFirmwareVersion()`, `KeyProbe.firmware`), `version.platform`, the source URL, and the sponsor footer |
| **Developer >** | the developer menu below |

A row with a value (`DevTools.appValue` / `rowValue`) draws it at its right edge between two arrows, and the legend
swaps "select" for "change" while such a row is highlighted.

The **developer menu** holds the tools that are not part of using the app:

| row | what it does |
|---|---|
| **Settings snapshot** / **Settings diff** | the snapshot / diff tool below; the row's name says which half is next |
| **Read-only check — 26 slots** | the read-only check below: does this body flag any slot a recipe writes |
| **Shoot samples — 89 recipes** | the sample run below |
| **Settle delay** | a value — the delay the sample run waits after applying a recipe; left / right step through 0.8 / 1.2 / 2.0 / 3.0 / 5.0 s in place (centre steps forward), kept in the app's preferences |
| **Key logger** | every key event on screen, newest first, and appended to `RECIPLAB/LOGS/KEYS.TXT` on the card (`keys.txt` in `getFilesDir()` without one): scan code, down / up, repeat count, Sony's logic code; the header is the model, the platform and what the probe found. Nothing else happens while it runs; **hold MENU** leaves |
| **Colour mixer test** | finds the 3D LUT's trigger on an unproven body by asking what live view did ([A6000_3D_LUT.md](A6000_3D_LUT.md)); on a NEX-5R, 5T or 6 it tries a picture profile first ([PICTURE-PROFILES.md](PICTURE-PROFILES.md#the-nex-5r-5t-and-6-cxd4132)) |
| **Colour chart shots** | nine photos of `tools/lut-chart.py`'s chart, each under its own test table, and `RECIPLAB/CHART.TXT` for the script ([the colour model](A6000_3D_LUT.md#the-colour-model)). MENU stops. However it ends, the camera's colours go back |
| **Self test** | for a body whose mixer is not confirmed, and after changes to the keys, the store or the 3D LUT: presses the app's own keys through every tab, stores five looks and photographs each, asks for two power cycles, resets, and puts the owner's settings back (`SelfTest`; its state is in the mixer's folder on the card). Writes `RECIPLAB/SELFTEST.TXT`; `tools/selftest-check.py` judges the photos' colours. English only. [How to run it](MIXER-TEST.md) |

New functions go in as app menu rows, not on new keys — see [Keys on every body](#keys-on-every-body).

### Snapshot / diff tool

How the slots above were found, and how to find the next one. The row runs `snapshotOrDiff()`, over every
id in `res/raw/ids.txt` (each settings entry of 16 bytes or less):

1. **First press** writes `snapshot.bin` into `getFilesDir()` — the current value of every id. The file is `RLSNAP`,
   a format byte (2), then a four-byte length and the value per id; a file without that header is format 1 (one length
   byte, which broke on bodies that answer with 256 bytes or more).
2. Leave the app, change **one** thing in the camera menus, reopen.
3. **Second press** re-reads every id, diffs it against the snapshot, shows the changed ones as
   `id:old>new` (up to 64 bytes of each; first 14 on screen), appends **every** change, timestamped, to `RECIPLAB/LOGS/DIFF.TXT` on the card
   (`diff.txt` in `getFilesDir()` without a card), and deletes
   `snapshot.bin` — so the next press starts a fresh snapshot.

Whatever shows up is the slot for the menu item you changed. Change one thing at a time or the diff is useless:
the camera rewrites unrelated entries on its own, so a second change means guessing which id belongs to what.

### Log on the card

`CardLog`. Reports kept arriving without the one thing that would explain them — the developer tools wrote to `getFilesDir()`,
which a user cannot reach without a shell. So the files that help debugging go where they can — `LOG.TXT`, and the
tools' `DIFF.TXT`, `KEYS.TXT` and `LOCKS.TXT` — while `samples.txt` and `snapshot.bin` stay private: `RECIPLAB/LOGS/LOG.TXT` at the root of the card, which the camera shows over USB Mass Storage. The folder is
`RECIPLAB`, not `RECIPE-LAB`: the card's FUSE layer takes 8.3 names only (see [Custom recipes](#custom-recipes)).

| kind | when |
|---|---|
| `OPEN` | every `onResume`: model, platform, app version, the mode dial (`scene-mode` from the parameters `onResume` already read: `program-auto`, `shutter-speed`, …; an A6000 on the **Movie** dial reports `auto`, so the log writes `auto (Auto or Movie)`), the keys `KeyProbe` found |
| `STATE` | at an opening, what the store holds for every recipe row (`STYLE=1 SAT=0 …`) — only when it changed since it was last logged (prefs `loggedState`), so the camera's own menus show up between two openings |
| `INFO` | the mode dial turned with the app open (read back with the preview parameters), the snapshot tool's diff in `DIFF.TXT` |
| `WRITE` | a successful store: the recipe and every `id=value` written |
| `FAIL` | a refused write (slot, value, the error, how many went in first), read-only slots, a failed store read, a custom recipe save / delete, the shutter throwing |
| `PREVIEW` | autofocus refused, the camera not opening, the preview not starting, `setParameters` throwing — and the preview values the camera did not keep, read back after each `setParameters` (`color-mode mono>standard`), since a dropped value throws nothing (#104). Logged once per change, not per key press |
| `SHOOT` | before every `takePicture`, the shutter key's and the sample run's: on a body that reboots on the shutter (#100) the last line is the frame that did it |
| `CRASH` | the default uncaught-exception handler: the stack, then the platform's own handler |

Times are the camera's clock, read from Sony's `TimeUtil` (the Android clock is never set: an A6000 log read 1970). Each line is opened, written and closed on its own, so a reboot loses at most the line being written. Past
`CardLog.MAX_BYTES` (64 KB) any of them becomes its older file (`LOG1.TXT`, `KEYS1.TXT`, …), replacing the one before.

`PARAMS.TXT` is every camera parameter (`flatten()`, about 9 KB on an A6000), one sorted line each, so two reports
diff cleanly. It is **replaced**, not appended, and only when the parameters changed (prefs `paramsHash`): a full
picture of the camera as of the last opening that differed, with nothing read beyond what `onResume` already reads. The
folder never holds more than nine fixed names, about 600 KB. No card, nothing is written, and a
log that cannot be written never stops the app. English always. The report forms do not ask for these files one by one: **Save a bug report** in the app menu bundles them into `RECIPLAB/REPORT.TXT`, the one file a user attaches.

### Read-only check

Whether **backup protection** can stop a recipe on this body, which is the question the old `PROTECTED` badge
got wrong ([#19](https://github.com/voxivoid/recipe-lab-sony-pmca/issues/19)).

Protection is not a global write lock. Each settings slot carries attributes, and `BACKUP_ATTR_READ_ONLY`
(`Params.ATTR_READ_ONLY`) is the one that matters: a slot with that bit is refused with
`-BACKUP_ERROR_READ_ONLY` while protection is on and accepted once OpenMemories-Tweak has turned protection off.
A slot **without** the bit is writable either way. The badge called `Backup_guess_protection()`, which writes one
hardcoded read-only slot (`0x010d008f`) back over itself and reports whether that was refused — a true answer
about that slot, and no answer at all about Creative Style, saturation or white balance.

So the app asks per slot instead. The row reads `NativeBackup.attr(id)` for every entry of `Params.allSlots()` —
the 26 slots any recipe can write — and reports `26 recipe slots checked · none read-only`, or names the rows
that are flagged. The full list goes to `RECIPLAB/LOGS/LOCKS.TXT` on the card (`locks.txt` in `getFilesDir()` without one), one line per slot
(`01070175 STYLE attr=0`), which is what a compatibility report should quote. A slot the camera will not answer
for counts as writable: the write path reports a refusal properly, so a failed probe must not block a recipe.

The same check runs before every write (`Params.lockedFrom`, over the slots that write would touch). When
it finds one, nothing is written at all — a refusal half-way through would leave half a recipe in the store — and
the message names the settings and the Protection tweak. If the camera refuses anyway,
`Params.writeFailedMessage` names the slot that stopped it and how many bytes went in first.

**Run it on a factory body with protection still on.** That is the measurement the removal rests on: if a body
reports nothing read-only there, no recipe can ever be refused on it, whatever the protection flag says.

### Sample run

One frame per recipe, in table order — the capture half of issue #17. The run is a timed loop on the activity's
`Handler`, not a thread:

1. stage recipe *n* as a live preview, forcing **JPEG Fine** (a RAW frame carries no look, and a Picture Effect
   needs JPEG at all); the store is never written, so a run changes nothing permanent
2. wait the **settle delay** so the preview pipeline catches up
3. `takePicture`, then `cancelTakePicture` and `startPreview` `DevTools.SHUTTER_MS` later — the shutter key's
   press / release, automated
4. next recipe, until the table ends

While it runs, a sticky line counts the frames (`Shooting 12 / 82 · Velvia — MENU stops`) and **every key is
swallowed** so nothing walks the table underneath it; **MENU** stops the run. The run also stops in `onPause` — it
cannot outlive the camera it shoots with. When it ends, the recipe the user was on is staged again.

The frames are identified by **order**: the camera names the files, and the run appends its own list to
`samples.txt` in `getFilesDir()`, one line per frame —

```
# recipe-lab samples  ·  82 frames in recipe order  ·  settle 1200 ms  ·  frame|recipe|brand|values
01|FACTORY (ST)|Sony|Standard  0/0
02|Sony PT (portrait)|Sony|Portrait  0/0
```

**What the run cannot tell you.** Whether the settle delay is long enough is a property of the camera: too short and
a frame still carries the previous recipe's look. Shoot a run, then store two or three of the same recipes by hand
and shoot them again — if the frames differ, raise the delay in the menu and shoot again. Same for
`DevTools.SHUTTER_MS` and the `startPreview` between frames: both are what a capture needs on *this* body, and
neither a build nor `tools/test.sh` can say anything about them.

## Picture profiles

How the profile survives a power cycle (boot event, keep-alive loop, the shell's limits, what failed): read
[PICTURE-PROFILES.md](PICTURE-PROFILES.md) before changing `BootReceiver`, `IspProfiles.bootCommand` or the `isp*`
code in `MainActivity`.

**Which profile a photo was taken with.** The ISP is not in the maker notes, so a photo cannot say. `ProfileLog`
keeps `RECIPLAB/PROFILES.TXT` (8.3, next to `LOGS/`): a head with `format: 1`, then one line per change: the time,
`after=` the newest photo on the card then (`Dcf.newest`, folder-file, `none` for an empty card) and format 3's
profile keys, e.g. `2026-11-26 14:03:27  after=100-8117 gamma=s-log3 color-mode=s-gamut3-cine ... s-curve=0`, or
`gamma=off`. A photo numbered after a line's `after` was taken under it. Since protocol 7 a line also says
`clip=` the newest XAVC S clip then (`PRIVATE/M4ROOT/CLIP/C0004.MP4` → `0004`, `none`; `ProfileLog.newestClip`): a
clip numbered above it was filmed under the line. Clips are placed by number, never by file time: an A6000 that lost
its date files clips years back. `clip` joined format 1 as a key older Studio builds pass over; a line without it
places no clip, so a last line without it gets a new line (same profile, now placed), and so does a newest clip below
the last line's (the clips started over). `avchd=` is the same for AVCHD clips (`PRIVATE/AVCHD/BDMV/STREAM/00002.MTS`
→ `00002`, `none`; `ProfileLog.newestAvchd`), numbered apart from both, after `clip=` and joined format 1 the same way.
MP4-mode movies (`MP_ROOT/100ANV01/MAH08276.MP4`) share the photos' counter, so `after=` is the newest of the photos and
those movies (`ProfileLog.newest`) and Studio places them as photos. The time is only for a person: `CardLog.now`
is not always the clock Exif uses (an A6000 on summer time logged an hour ahead of its photos), so nothing matches on
it. A line goes in on leaving the app (`onPause`: the stored profile, or off on a body that cannot run one) and at
power-on (`BootReceiver`: what it sent, else off), only when the profile differs from the last line's, or when the
newest photo is numbered below the last line's `after` (`none` too: the card's numbers started over, File Number
Reset or its photos deleted), which starts the file again with the new line alone. `Dcf.newest` lists the highest
folder only, so every exit can look. Past 16 KB the
file keeps its last 100 lines; a file in a newer format is left alone. Recipe Lab Studio reads it on import (over
Wi-Fi as `/files/RECIPLAB/PROFILES.TXT`, or over USB). `test/fixtures/profile-log-vectors.tsv`
(`RECIPELAB_WRITE_GOLDEN=1 tools/test.sh ProfileLog`) is copied to Studio, which reads every line of it back. A new
curve or colour mode needs no new `format` (Studio takes a line it cannot read as unknown, not wrong); a change to
how a line is laid out does. Until the camera app next writes a line after the numbers start over, Studio
sees the card's newest photo below the log's lines and takes them as from before it: those photos are unknown, never
given an older profile.

**Which 3D LUT look a photo was taken with.** A photo does not record it either, so since protocol 8 a line ends with
`lut=`: `off` for the camera's own table, or the look's fingerprint (`LutOn.fingerprint`, 16 hex digits: the start of the
SHA-256 of its mixer, grading and cube values, the cube as a share link rounds it, its name left out). It is left out
when the app cannot tell, and Studio then names no recipe that has a mixer, grading or LUT: a photo unnamed, never
misnamed. Any change of it, to or from not known too, is a new line. It joined format 1 as a key older Studio builds pass
over (they read the keys they know; Studio's `profile_log_test.dart` runs the released 1.27.0 reader on every vector).
Studio builds the same text for the hash (`lutFingerprint`), so it must never change: photos already imported keep it.
`LutOn.now` decides what is on:
- what the helper last confirmed (`RESULT OK`) in this boot, kept in the `lut` preferences with `boot_id`. Any write makes it
  unsure first (`?`), and `LUT NOTRIGGER` leaves it so;
- with nothing from this boot: the camera's saved table, Backup unit `0x00030004`, read through the settings store with no
  root. Equal to the stock table plus the look in `LUT/look.txt`: that look. Equal to the stock table: off. Anything else
  (the card was swapped, a test's table): not known. Not readable: not known.

The card's look alone is never trusted. An A6000 whose battery came out while it was on (2027-01-02) came back with its
older settings, clock and app preferences, while the card still named the look that was gone. `load` checks the same way: a look
on the card that the camera does not have is not shown as stored.

`LOG.TXT` has a `LUT` line on leaving the app and at power-on: the answer, and what told it. The unit can be read with the app
open (A6000, 2027-01-02); at power-on with the app closed is not proven yet. The unit
changes when the camera is switched off, not when the table is written: a battery pulled before that loses the last look.

RAM only, on the bodies and firmware listed in `jni/rlisp/bodies.h` (see [Bodies](#bodies) below; the README's
Picture profiles section says which have been tried). A picture profile is part of a recipe — Gamma and the nine rows after it on the Profile tab — but its look goes to
the ISP's SRAM, not to the settings store. On the A6000 3.21:

| what | where | how |
|---|---|---|
| gamma | PA `0xF3215300`, 96 × u32 | 10-bit output per knot. Knots are linear 11-bit input: 2..64 step 2, 68..128/4, 136..256/8, 272..512/16, 576..1024/64, 1152..1920/128, 2047 (`IspProfiles.KNOTS`). 18% grey sits at knot 76 |
| colour matrix | PA `0xF321550C`, 9 × u32 | s16 Q10 in the low half, row-major, applied after white balance |
| gamma setter | PA `0x83b67414` (av-cam VA `0x43b67414`), `00 f5 a8 30` | patched to `70 47 a8 30` (`bx lr`), so the camera stops rewriting the table |
| matrix setter | PA `0x83b675e0`, `70 b5 0c 46` | patched to `70 47 0c 46` |

Evidence and the wider register map are in the a6000-qemu research repo (`docs/A6000_ISP_REGISTER_MAP.md`).

**The look** (`IspProfiles.Look`, one row of the Profile tab each, all visible only while GAMMA is not *Off*):

| row | values | what it does to the tables |
|---|---|---|
| GAMMA | *Off*, S-Log2, S-Log3, ITU709, HLG, Movie, Still, Cine1-4, ITU709(800%) | the base curve: a published formula, or from Movie on a table from the A6500 firmware (`tools/sony-gamma.py`), sampled with its 18% grey on knot 76 like the formulas. *Off* is no profile: the helper's `off`, the other chips hidden. A step on the chip sets COLOR to the curve's own (`IspProfiles.defaultGamut`; Studio does the same) |
| COLOR | Camera (BT.709, no change), S-Gamut3 (= S-Gamut), S-Gamut3.Cine, BT.2020 | the gamut matrix `inv(M_target) · M_709` |
| BLACK | -15 .. +15 | black level: 3 code values per step at black, fading to none at white |
| B.GAMMA, B.RANGE | -7 .. +7; Narrow / Middle / Wide (15 / 25 / 40% of the output) | black gamma: `top · (y/top)^e` under the range, `e = 2^(-0.6·level/7)`. B.RANGE shows only with B.GAMMA ≠ 0 |
| KNEE, SLOPE | *Off*, 75 .. 105%; -5 .. +5 | above the point, `kp + (y - kp) · 0.25 · 2^(slope/5)`, on the curve's unclipped values (BT.709 and HLG go on rising past 1 for it). SLOPE shows only with a knee |
| C.SAT | -32 .. +32 | `(1 - s)·luma + s·I`, `s = 1 + sat/32`, the colour mode's own luminance weights (its Y row): -32 is black and white, and no colour gets brighter or darker |
| PHASE | -7 .. +7 | a rotation of every hue about the grey axis, 3° a step |
| S-CURVE | -7 .. +7 | contrast about middle grey: a power curve each side of it with slope `2^(0.6·c/7)` at grey |

The order is a Sony Picture Profile's: knee, black gamma, S-curve, black level on the curve; then gamut, phase,
saturation in the matrix. Every adjustment keeps 0 and 1023 where they are and grey stays grey, so a neutral look is the
published curve exactly (`IspProfilesTest` holds the reference words). `IspReferenceTest` checks every curve and gamut
against colour-science, an independent library, through `test/fixtures/isp-reference.tsv`; `tools/isp-reference.py`
rewrites that file (it needs `pip install colour-science`), so `tools/test.sh` stays JDK-only. Both prove the tables match
the specifications, not what the camera does with them. A range with no black gamma or a slope with no
knee is not part of the look (`Look.normal`): it is neither dirty nor saved.

**How the app drives it.** The profile rows are rows like the others (`Params.R_GAMMA .. R_SCURVE`), with `ROW_ID` `ISP`:
no store slot, so `Params.writes` never has them, but they are dirty, staged and saved like any row. Their `cur` is the
look of the recipe last stored, which the app keeps in its preferences (`ispLook`, `Params.lookText`). The staged look
(`edit`) goes to the image processor like a live preview: `applyPreview` ends with `ispSync`, which runs the helper
1 s after the rows stop changing, and only when the look differs from what the processor holds. A step that leaves the
camera's preview parameters as they were (any profile row) skips the camera round trip (`previewSent`), so the wheel
stays quick on those rows. A successful write
(`writeAll`) makes the staged look the stored one (`storeLook`); leaving the app (`onPause`) puts the stored one back. On
`onResume` the processor may have been reset by a power cycle, so a stored look is applied again; with none stored the
helper is not run at all. The built-in Pic Profiles group holds the twelve built-in profiles, Standard, auto WB, DRO off.
The Profile tab and the Pic Profiles group show on every body. `IspBodies.status(model, firmware)` decides what runs:
only a supported body runs the helper's `apply` and gets the boot loop; on any other `ispApply` does not run the helper and
says why in a toast (`IspBodies.refusal`: update the firmware to X, not confirmed yet, or not supported yet). A body that
does not report its model is not supported.

**The pieces:**

- `IspProfiles` (camera-free, tested) builds the 96 gamma words and the Q14 matrix of a look, and writes them to
  `profile.bin`. The file is `RLPP`, version 1, flags, 96 words and 9 words, all LE32.
  - Curves follow the published formulas: S-Log2 in legal range (grey 347), S-Log3 as code values
    (grey 420 and 400), and BT.709 clipped at 1 (grey 418).
  - HLG follows BT.2100 with the BT.2408 scale (100% white at 75%, grey 387).
  - Gamuts: S-Gamut = S-Gamut3, S-Gamut3.Cine, BT.2020 and ALEXA Wide Gamut 3. ITU709 keeps the camera's colour (identity).
- `jni/rlisp/rlisp.c` is the root helper. It is freestanding (raw syscalls, no libc), built by `build.sh` / `build.cmd` with
  the NDK's gcc and shipped as `lib/armeabi/librlisp.so` so the installer unpacks it executable. It runs `ping | apply |
  reapply | off | status | pptry | ppback | probe <dir>`.
  - It reads `<dir>/body` (model and firmware, `IspBodies.bodyFile`) and picks that row of `bodies.h`; none means
    `RESULT REFUSE body` or `REFUSE fw <wanted>`, a row not yet enabled `REFUSE untested`.
  - It finds av-cam's load address (the row's, a cached one in `<dir>/base`, or the one page-aligned base in System RAM
    where both setters match), reads `/dev/mem` only inside `/proc/iomem`'s System RAM, and compares the full 32 bytes
    at each setter with the row: neither stock nor patched means `REFUSE sig`. The live tables never stop a write: the A6000
    shows a gamma word of 1732 before ISP init and matrix rows far from 1024 in normal use
    ([PICTURE-PROFILES.md, rule 8](PICTURE-PROFILES.md#rules-that-must-not-break)). Every refusal drops `<dir>/stop`,
    which ends the boot loop.
  - `apply` multiplies the gamut by the creative style's own stock matrix, adjusting the diagonal so each row sums to 1024.
    A stock is only taken when its rows sum to 1024 ± 16, as every style's do: the A6000 also shows transient matrices
    (rows 1812/1300/1944) that, built on, make a lower saturation swap hues. Otherwise the saved stock is kept, and with
    no good one at all (after *Off*, which deletes `state.bin`, the camera shows only transients until its next style
    event) the A6000's Standard matrix is used, logged as `STOCK standard` with both live tables. The NEX bodies read it from
    live view's own registers ([PICTURE-PROFILES.md](PICTURE-PROFILES.md#the-nex-5r-5t-and-6-cxd4132)).
  - `apply` then freezes the setters, writes both tables and reads them back.
  - `state.bin` remembers the stock matrix and the one last written, so after *Off* (our values stay until the camera's
    next event) the stock is not recaptured from our own.
  - It ends its `log` with one `RESULT …` line.
- `NativeShell.exec` is `shell_exec_async` from the platform. It is OSAL message `0x940005` to the boot-in queue,
  the same route OpenMemories-Tweak uses to start telnetd, and it runs the line as root. It is async, prints nothing,
  and takes 255 characters at most. That shell lives outside Android's root, so `/x` in the app is `/android/x` there
  (`IspProfiles.command`).
- `MainActivity.ispApply` writes the file, deletes the old log, runs the helper and polls the log every 250 ms for 5 s
  (`IspProfiles.result`). It runs one at a time, and a change made meanwhile runs next. Only a problem is said (a toast);
  every run goes to `LOG.TXT` with the look and the helper's log.
- A profile recipe is shared as a version 2 share code (QR, link and `LINKS.TXT`), or version 3 when it has a colour
  mixer, grading or LUT too; one with none of these stays version 1.

- *Hold MENU → Save a bug report* first runs `librlisp.so probe` in `RECIPLAB/ISP/PROBE/` (read only: never writes a
  setter or the ISP) and puts its log in `REPORT.TXT` under `PROBE`. A body with no row gets a RAM search for the gamma
  setter, with the 32 bytes at it and at the matrix setter `0x1cc` after it, which is what a new row needs.

**By hand** (telnet, root): `librlisp.so status <dir>`, then `cat <dir>/log`. A battery pull is the full undo.

### Bodies

Every proven body except the NEX ones is a CXD90014 (fwtool's `devices.yml`), with av-cam built from the same source.
A row of `bodies.h` comes from that body's newest Sony updater, with the a6000-qemu research repo:

1. `tools/port/fetch_avcam.sh <updater URL>`: downloads the updater, cuts out the firmware `.dat`, unpacks it with
   fwtool and keeps `av-cam.bin`. Sony Japan's page `support.d-imaging.sony.co.jp/www/cscs/firm/?mdl=<model>` links
   every updater.
2. `tools/port/port_scan.py <av-cam.bin> <model> <fw>`: finds the gamma leaf by its 12 bytes and the matrix setter by
   the register accessors it calls (`0x1550c..0x1552c`), checks each 32-byte signature is unique, and prints the row.
   It must reproduce the A6000 3.21 row exactly.
3. The row goes into `bodies.h` and into `IspBodies.ROWS` (`IspBodiesTest` checks both agree). With `enabled` 0 the
   body says "not confirmed yet" and its bug report carries the probe; the 15 rows from the first port are on, with the
   A6000's base as a first guess, so owners can try the profile itself.
4. A probe from that body that says `ROW disabled`, `BASE …`, and both setters `original` switches the row
   on (`enabled` 1 in both places), with the base it found written into the row.

av-cam's load address lives in each camera's `Backup.bin`, not in the updater, which is why the probe finds it.

## Exit rule

The camera writes some live parameters (exposure bias, WB fine-tune) straight back into the settings
store, so on exit the app sets the live parameters to the *stored* values rather than to its launch snapshot —
otherwise a freshly stored recipe would be undone the moment the app closes.

## Live preview

Goes through `Camera.Parameters`: `color-mode`, `saturation`, `contrast`, `sharpness`,
`whitebalance`, `color-temperture-white-balance`, `light-balance-for-white-balance`,
`color-compensation-for-white-balance`, `rgb-matrix-mode` (always `false`), `picture-effect`,
`exposure-compensation` (1/3 EV steps), `dro-mode` + `dro-level`.
**Key scan codes** (all in `Keys`, Sony's `ScalarInput` names): wheel 522 / 523, top dial 525 / 526, four-way 103 /
108 / 105 / 106, centre 232, MENU 514 (SK1 229 on the NEX bodies), trash 595 (SK2 513), shutter 516 / 518, Fn 520.
Every rotary code — KURU 522 / 523, DIAL_1 525 / 526, DIAL_2 528 / 529, DIAL_3 635 / 634 (clockwise / counter) — is a turn (`Keys.turn`) and does the same on every screen: bodies number their wheels differently (the A5100's one wheel arrives as DIAL_1). Read but not bound: AEL 532, C1 622, DISP 608, PLAY 207 (all swallowed), MOVIE 515 and the zoom lever 610 / 611 (passed on).

## Custom recipes

Issues [#14](https://github.com/voxivoid/recipe-lab-sony-pmca/issues/14) and
[#15](https://github.com/voxivoid/recipe-lab-sony-pmca/issues/15). The user's own recipes are files on the memory card,
not app storage: they survive an uninstall, show up over USB Mass Storage, and travel by copying. Formatting the card
deletes them.

**Where.** `RECIPES/` at the root of `Environment.getExternalStorageDirectory()` (hence `WRITE_EXTERNAL_STORAGE` in the
manifest), one file per recipe. Apps reach the card through Sony's FUSE layer, `libInfraFuFsys.so`, mounted at
`/android/mnt/sdcard` (`allow_other,direct_io,atomic_o_trunc`) — not the kernel's vfat. It takes **DOS 8.3 names
only**: its `getattr` answers `ENAMETOOLONG` past them, it carries an upper-casing table, and the one PMCA app known to
write to the card, PMCADemo, uses `PMCADEMO/LOG.TXT`. A first build that used `RECIPELAB` (nine letters) got
`cannot create /mnt/sdcard/RECIPELAB` on an A6000. So the folder is seven letters and `CustomRecipes.fileName` makes
`GOLDENHO.YML` out of "Golden Hour" — the first eight letters and digits, in capitals — and `GOLDENH2.YML`, `GOLDEN10.YML`
… when a file already has it (compared ignoring case); the recipe's name lives in the file. The folder is read again on every `onResume`, so a card edited on a computer or swapped is picked up. No card
(`getExternalStorageState() != MEDIA_MOUNTED`): the Custom group says so and saving refuses with a toast.

**Index.** `Library` puts them after the table: `recipe` in `0 .. BASE-1` is `Recipes.ALL`, `BASE ..` a custom recipe, A
to Z. An index moves when a recipe is added, renamed or deleted, so nothing persistent holds one: the recipe the app
reopens on — the last one selected (centre in the brand list) or applied (a successful write, New recipe), whichever
came last, never just the last one the wheel scrolled past (`rememberReopen`) — is kept as `customRecipe` (its name) beside `recipe`, and favorites by name.
The group that recipe was selected from is what the wheel loops through on the main screen (issue #155), kept as
`wheelGroup` by name (`Favorites.wheelKey`: `all`, `favorites`, `custom` or the brand); nothing stored, or a group
left empty, loops through all of them.

**The file.** YAML — a flat mapping, one `key: value` per line, `#` comments, values plain or quoted — UTF-8 (a BOM is
ignored), English always, `.YML`. Anything else YAML allows (lists, nesting) and any line that is not `key: value` (an
old `key = value` file included) skips the file with its line number. The name is always written quoted, so other YAML
tools read it as text; note that strict YAML 1.1 tools read `dro: off` as false — the app reads every value as text.
Format 2 (`RecipeFormatV2`) is what the app writes for a recipe without a picture profile: format 1's keys (below)
plus `family`. A recipe with one is written in format 3 (`RecipeFormatV3`): format 2's keys plus the profile's
(`RecipeFormats.writerFor`). Format 1 (`RecipeFormatV1`) files, written by v1.11.1 and earlier, are still read.

| key | values | missing → |
|---|---|---|
| `format` | the reader to use; this build writes `2`, `3` for a recipe with a picture profile or `4` for one with a 3D LUT look, and reads `1` to `4` | 1 |
| `family` | format 2 only, required: the cameras the values are for. `sony-creative-style` — every body Recipe Lab runs on (Creative Style, Picture Effect, DRO, white balance fine tune). Another family's file (a Canon's, from a later Recipe Lab Studio) is skipped, *made for other cameras* — never read as Sony's | format 2: the file is skipped |
| `name` | 1–24 of `A–Z a–z 0–9` and ` -.'()&+` — what the name editor can type and every bundled font can draw | the file name |
| `made-on` | the model it was saved on (`model.name`), informational — setting ids differ across bodies | — |
| `style` | a runtime name from `Recipes.STYLE_NAMES` (only identified styles) | standard |
| `saturation`, `contrast`, `sharpness` | -3 .. +3 | 0 |
| `effect` | a runtime name from `Recipes.PE_KEYS` | off |
| `effect-option` | one of `Recipes.subValues(effect)`; only read for an effect that has options | the first |
| `white-balance` | `auto`, `keep` (leave the camera's alone — what a preset captured by *New recipe* becomes), or `2500K` .. `9900K` in hundreds | auto |
| `amber-blue`, `green-magenta` | -7 .. +7, amber / green positive | 0 |
| `exposure` | -5.0 .. +5.0 in thirds, as its tab shows it: `+0.7`, `-1.3`, `0` | 0 |
| `dro` | `off`, `auto`, `1` .. `5` | auto |
| `gamma` | format 3 only: `off`, `s-log2`, `s-log3`, `itu709`, `hlg`, `movie`, `still`, `cine1`..`cine4`, `itu709-800` (a file from a test build with `logc3` loads with no profile, `awg3` as `camera`). `off` is a recipe without a profile, and the keys below are not read | off |
| `color-mode` | `camera`, `s-gamut3`, `s-gamut3-cine`, `bt2020` | camera |
| `black-level` | -15 .. +15 | 0 |
| `black-gamma`, `black-gamma-range` | -7 .. +7; `narrow`, `middle`, `wide` | 0; middle |
| `knee`, `knee-slope` | `off` or 75 .. 105 (percent); -5 .. +5 | off; 0 |
| `color-saturation` | -32 .. +32 | 0 |
| `color-phase`, `s-curve` | -7 .. +7 | 0 |
| `mixer-<band>-hue` | format 4 only; `<band>` is `red orange yellow green aqua blue purple magenta`. -30 .. +30, one step is one degree of hue on the camera's Cb/Cr wheel (grid step 32, so bands under about 25° do not separate) | 0 |
| `mixer-<band>-saturation` | format 4 only; -20 .. +20, one step is 4% of the colour's chroma | 0 |
| `mixer-<band>-luminance` | format 4 only; -20 .. +20, one step is 2.4 units of Y (of 256), weighted by how coloured the colour is, so grey stays put | 0 |
| `tone-blacks`, `tone-shadows`, `tone-midtones`, `tone-highlights`, `tone-whites` | format 4 only; -20 .. +20, one step is 3 units of Y at Y 0, 64, 128, 192 and 256 (every colour at that level) | 0 |
| `grade-<range>-hue` | format 4 only; `<range>` is `shadows midtones highlights global`. 0 .. 359 on the colour wheel: 0 red, 120 green, 240 blue | 0 |
| `grade-<range>-saturation` | format 4 only; 0 .. 100, how strong the tint is (100 is 32 units of Cb/Cr); it fades out at black and white | 0 |
| `grade-<range>-luminance` | format 4 only; -100 .. +100 (100 is 48 units of Y) | 0 |
| `grade-blending`, `grade-balance` | format 4 only; 0 .. 100, how far the ranges reach into each other; -100 .. +100, up gives the highlights more, down the shadows | 50; 0 |
| `lut` | format 4 only: a .cube look as Studio fitted it to the camera's table, the 1215 int8 values (each -64 .. 63) in standard base64, 1620 characters on one line | no cube |
| `lut-name`, `lut-strength` | format 4 only, and only with `lut`: its name, by the rules of `name`; 0 .. 100 percent | LUT; 100 |

Quality is not part of a recipe: it follows the Factory base like every other recipe.

**Versions.** Each version of the format is a `RecipeFormat` — its number, a reader and a writer — and
`RecipeFormats.ALL` lists them, oldest first. A file is read by the version its `format` line names (no line: 1); the
app writes with the newest (`RecipeFormats.current()`). The YAML envelope every version shares is
`RecipeFormats.keys`. The rules that keep old files readable:

- A key a reader does not know is ignored. **Adding** a key never needs a new version; give it a default that means
  "what an older file meant".
- **Changing what a key means** (units, a renamed value) is a new version: add `RecipeFormatV2` with its reader and
  writer, append it to `RecipeFormats.ALL`, and leave V1 as it is — every file once written keeps loading with the reader
  it was written for. `RecipeFormatsTest` checks the versions are numbered 1, 2, 3 … and that every writer reads back
  through its own reader.
- A file whose `format` is newer than the build is skipped as a whole (*made by a newer Recipe Lab*), never half-read —
  its values end up in the settings store.
- Format 2 exists for the camera family: format 1 had none, and an older app ignores a key it does not know, so a
  family line in a format 1 file would let a Canon recipe be read as Sony's on v1.11.1. Those apps skip a format 2
  file instead. The cost: a card from a newer camera, or recipes Studio sends, are not read by v1.11.1 or earlier —
  protocol 5 is how Studio knows a camera reads them.
- Format 4 exists for what the camera writes into its 3D LUT (`LutLook`, `rlisp lutmix`, docs/A6000_3D_LUT.md): format 3's
  keys plus `mixer-*`, `tone-*`, `grade-*` and `lut*`, each written only when not at its default. The file holds the
  sliders and the cube's own table, never the composed one, so they stay editable. A grade without any saturation or
  luminance does nothing and is dropped; a cube is kept at strength 0. The mixer and the
  grade have a page each ([The mixer and grading pages](#the-mixer-and-grading-pages)); a cube only comes from a file. The largest file is about 5.3 KB (`LutRecipeTest`), of the 8192 bytes a reader takes. A recipe with one is
  written in format 4, every other as before, so an older app or Studio skips a format 4 file (*made by a newer Recipe Lab*)
  rather than read a different look under the same name; protocol 8 is how Studio knows a camera reads it. A link of version 3 carries it too; its cube is rounded there (Recipe share code). The look is applied the moment
  a value changes, not stored by the recipe write; picking a recipe without one puts the camera's own LUT back.
- Format 3 exists for the picture profile: an older app, or a Studio that predates it, would read a profile recipe's
  Creative Style keys and drop the rest — another look under the same name. They skip a format 3 file instead, and a
  recipe without a profile stays format 2 so they keep reading it. Protocol 6 is how Studio knows a camera reads them.

**Untrusted input.** A file may come from anyone. Every value is checked against what the store takes
(`CustomRecipes.problem`, the same ranges as the tabs); one bad value skips the file with the reason, nothing is
clamped. A second file with a name already loaded is skipped too, so a card brought in never replaces a recipe. Files
over 8 KB, hidden files and anything but `*.txt` are ignored. Skipped files are toasted once, when the Custom group is
first shown after a load.

**Writing.** `CustomRecipes.save` writes `SAVING.TMP` (removing one a cut-short save left), tries to `fsync` it — the FUSE
layer has no `fsync` handler, so a refusal is ignored — then renames it over the target; an edit, or a rename to a name
with the same 8.3 file, deletes the old file first, any other rename deletes it after. A camera switched off mid-write
leaves the old file or the new one.

**The flows** (`MainActivity`, question text in `CustomRecipes`):

| | |
|---|---|
| a recipe — any recipe — has edits (`Params.differsFromRecipe`) | they stay a preview, saved nowhere: the **EDITED** badge shows, and with the full panel up a row of buttons shows under the recipe's name, `CustomRecipes.editActions(custom, applied)`, in this order: **Save** (custom only: its file rewritten, then written to the camera unless it has the values already — a built-in recipe never changes), **Apply** (the write; left out once the store has the values), **Save as new** (name editor on `copyName` — *Velvia 2*, *Golden Hour 2*, the name cleaned of what a name may not hold — then the new recipe is written to the camera too), **Discard** (asks *Discard edits?* first, then `stageRecipe`, and the write too when the edits had been applied). Down from the name reaches the row (`Params.nextLine`: recipe → buttons → tabs → recipe), left / right / the dial choose, centre presses; the legend is `H_ACTIONS` |
| the badges | two, answering two questions: ACTIVE / PREVIEW — does the store have what the tabs show (`dirty()`); and beside it **EDITED** (`badge_edited`) — are they not the recipe's own (`edited()`). ACTIVE EDITED is an applied edit, PREVIEW EDITED one not stored yet |
| a write succeeded after edits (**Apply**; badges **ACTIVE** **EDITED**) | the tabs keep what was written (`load()` only) instead of re-staging the recipe; a refused write re-stages the recipe |
| reopening the app after an applied edit | `rememberAppliedEdit` keeps, after each successful write, which recipe (`Favorites.key`) and which rows (`Params.rowsText`) were written when they are not the recipe's own (prefs `appliedRecipe` / `appliedRows`). Whenever that recipe is shown again — on `onResume`, or coming back to it with the wheel or the brand list (`showRecipe`) — and the camera still holds the same look (`Params.showsAppliedEdit`), the stored rows replace the staged recipe: **ACTIVE** **EDITED** again. Selecting another recipe in the brand list, or any write that is not an edit, lets go of it; Discard and Reset stage the recipe's own values. A camera changed since — its own menus, another recipe — shows the recipe as before |
| centre on the recipe line with edits | *Discard edits to Velvia?* — **Discard** re-stages the recipe and writes it (the pick it asked for), **Cancel** highlighted. Saving and copying live only in the button row |
| leaving an edited recipe — wheel / left / right on the recipe line, Fn or Browse recipes, MENU out of the app — with edits neither saved nor applied (`editsAtRisk`) | the same question; **Discard** goes on with the move (`unlessEditsLost`). After Apply the camera has the edits, so nothing is asked |
| app menu → **New recipe** (`APP_NEW`, below Browse recipes) | name editor, then the camera's *stored* rows (`cur`) become the recipe — set a look in Sony's menus, bottle it. An unidentified style refuses with a toast before the editor opens |
| hold MENU on a custom recipe in the brand list (`onCustomRow`) | **Rename**, **Delete** (asks again), **Cancel** — Cancel highlighted. MENU is press / hold there: the release closes the list, the hold (`HOLD_MS`) opens the options. Hold centre marks a favorite on every recipe, custom ones included. On the live screen hold MENU stays the app menu |

The name editor (`NameEntry`, `KeyboardView`) is a key grid on universal keys: four-way moves (wrapping, keeping the
column across rows of different widths), wheel / dial walk cell by cell, centre types, trash deletes, MENU cancels, the
**OK** cell saves. A new recipe opens on `CustomRecipes.defaultName` (*Untitled*, *Untitled 2* …) drawn dimmed: the
first character replaces it, delete clears it, OK keeps it. A rename opens on the real name. The first letter is a
capital, then lower case; the shift cell gives one more capital. Names are unique ignoring case.

**On the camera, still to prove:** that `getExternalStorageDirectory()` is the memory card on every body, that the folder
is visible over USB Mass Storage, that a file a computer gave a long name is still read (through its 8.3 alias), that
rename survives a power-off mid-save, and — as always — that a custom
recipe picked, then power-cycled, is still the camera's look.

## Recipe share code

A custom recipe as a link, `https://recipelab.io/r#<code>`, for QR codes (`RecipeShare`). Recipe Lab Studio and
recipelab.io read and write the same codes; `test/fixtures/recipe-share-vectors.tsv` is the same file in all three
repos, and each one's tests run it. The `#` part never reaches a server. The code is base64url without padding (no
`=`, and stray bits after the last byte refuse it) of the bytes below. The link is the same for every version: byte 0
says how to read the rest, so a link once shared keeps working.

**Assume every table grows.** A newer app will write recipes this one cannot hold. Telling that apart from a damaged
code is the rule, in all three repos (`RecipeShare.needsNewerApp`, Studio's the same, `recipeCodeNeedsNewerApp` on
the site): a version above the highest known, or a camera family not known, is *newer* — say "update the app", never
"invalid" — and anything else wrong (out of range, truncated) is *invalid*. The recipe file's `format: N` above the
highest known is likewise refused as *made by a newer Recipe Lab: update the app*. So a change that adds a value to a
table (a style, effect, option, gamma, colour mode) is a new link version and, for files, a new format, plus a new
protocol number so Studio knows the camera reads it; an old reader then says *update* instead of misreading. Writers use
the oldest version that holds the recipe. `RecipeShareTest` pins each table's size and fails when one grows: that
failure is the reminder. Add the new `newer` rows to the vectors file when you bump the version. Never reorder a table.

| byte | value |
|---|---|
| 0 | version: 1 for a recipe without a picture profile, 2 for one with, 3 for one with a colour mixer, tone, grading or LUT |
| 1 | camera family: `0` `sony-creative-style`. Another family's link is refused (*made for other cameras*); its values after this byte are its own |
| 2 | style, index in `RecipeShare.STYLES` — the runtime names in the order of the file's `style` comment, not the stored enum |
| 3, 4, 5 | saturation, contrast, sharpness, plus 3 |
| 6 | white balance: 0 auto, 1 keep, 25 .. 99 the kelvin / 100 |
| 7, 8 | amber-blue, green-magenta, plus 7 |
| 9 | exposure in thirds, plus 15 |
| 10 | DRO: 0 off, 1 .. 5, 6 auto |
| 11 | effect, index in `Recipes.PE_KEYS` |
| 12 | effect option, index in `Recipes.subValues`; 0 for an effect without options |
| 13 .. | version 1: the name, ASCII, 1 .. 24 characters a name may hold |

Version 2 is version 1 with the picture profile between byte 12 and the name, as `IspProfiles.Look.normal` keeps it
(a black gamma range with no black gamma reads as middle, a knee slope with no knee as 0):

| byte | value |
|---|---|
| 13 | gamma, index in `IspProfiles.CURVE_CODES`: 1 .. 11 (0, no profile, is refused: that recipe is a version 1 link) |
| 14 | colour mode, index in `IspProfiles.GAMUT_CODES` |
| 15 | black level, plus 15 |
| 16 | black gamma, plus 7 |
| 17 | black gamma range, index in `IspProfiles.RANGE_CODES` |
| 18 | knee: 0 off, else the point in percent, 75 .. 105 |
| 19 | knee slope, plus 5 |
| 20 | colour saturation, plus 32 |
| 21 | colour phase, plus 7 |
| 22 | s-curve, plus 7 |
| 23 .. | the name, as version 1's |

Version 3 holds what goes into the camera's 3D LUT (`LutLook`), with or without a picture profile. It is made to be as
small as it can, so that a recipe with **any** LUT fits a QR code: after byte 0 the code is one whole number, high byte
first and without a leading zero byte, with every value folded into it (`RecipeShareV3`). There is no family byte: another
family is another version.

**The number** (asymmetric numeral coding, on a number of any size). The values are written last to first, so that they
come out first to last. A value with a total `M`, its own chances `f` and the chances `c` of the values below it turns the
number `x` into `(x div f) * M + x mod f + c`; reading takes `s = x mod M`, finds the value whose range holds `s`, and
goes on with `f * (x div M) + s - c`. For a value *of n*, `f` is 1 and `M` is n. For one *of n, usually u*, a value of 2
comes first: 0 when it is u, else 1 and then the value of n - 1, counted without u. The number starts as the check: over
every value in order, `h = (h * 4099 + value + 1) mod 65521`, from 0. After the last value it must be all that is left; a
damaged or cut code fails there.

| value | how |
|---|---|
| name | its length less 1, of 24; each character by the letter table (total 1024): the first row at the start of a word (at the start of the name, or after a character that is neither letter nor digit), else the second |
| style, then the values of bytes 3 .. 12, in that order | of 13, usually 0; saturation, contrast, sharpness of 7, usually 3; white balance of 77 (0 auto, 1 keep, else the kelvin / 100 less 23), usually 0; amber-blue, green-magenta of 15, usually 7; exposure of 31, usually 15; DRO of 7, usually 6; effect of 14, usually 0; for an effect with options, which, usually 0 |
| parts | picture profile, mixer and tone, grading, LUT: of 2 each. One of the last three at least, and none that changes nothing |
| picture profile | gamma less 1, of 11; colour mode of 4, usually 0; black level of 31, usually 15; black gamma of 15, usually 7; when it is not 7, its range of 3, usually 1; knee of 32 (0 off, else the point less 74), usually 0; when it is not 0, its slope of 11, usually 5; saturation of 65, usually 32; phase and s-curve of 15, usually 7 |
| mixer and tone | the 29 values in file key order plus their maximum, usually that |
| grading | the 14 values in file key order less their minimum (hue of 360, saturation of 101, luminance of 201, blending of 101, balance of 201), usually 0, luminance and balance 100, blending 50 |
| LUT | strength of 101, usually 100; its name of 3: 0 `LUT`, 1 the recipe's own, 2 another, which follows as a name; the table |

**The LUT's table is rounded**, the only thing in a link that is. Each of the 405 nodes of a plane has a step (`STEPS`,
4 to 31), larger the less the node weighs in any colour a photo can hold; 123 nodes that hardly any colour reaches have
none, are not written, and are read as what their neighbours tell. On 275 film looks fitted from `.cube` files the rounding
moved a colour by ΔE 0.32 on average (0.41 for the worst look, 3.1 for the worst single colour). A rounded table stays as
it is, so a recipe passed on again does not drift. Files, the camera's own store and Sync recipes keep the exact table; a
scanned recipe is "already here" when the rounded tables are the same.

Each value is told from 12 known neighbours (`NEAR`, `WEIGHTS`, in 64ths; a neighbour outside the grid is the nearest one
in it, and one that is not known yet is the node before in Cr, else in Cb, else in Y), and what is written is how many steps it is off, by a table of chances (`RESIDUALS`) picked by how far off the
values around it were (`MISSES`, `EDGES`): sizes 0 .. 9, or 10 and then size less 10 of 23; then, unless it is 0, the sign
of 2. A value of 2 before the table says when that is not worth it (1): each value is then its own step among those of its
node. That is what gives any table, noise too, a size it cannot go past: 465 bytes. All of it is in whole numbers, rounding
down, so every app gets the same. **Every constant is frozen: another is a new version.**

**In a QR code** the code is digits (`RecipeShare.qr`): `3`, up to three zeros that make its length a multiple of four, and
the number in decimal, the link's start as a byte segment and the digits as a numeric one. That takes a quarter less
room than the letters. The multiple of four is for apps that predate it: they read the digits as base64url, find a version they do not
know and say to update. Everything reads both forms; a code that begins with a digit is the digits form, whose first digit
is the version, so 4 to 9 are a newer app's.

| recipe | link | QR code at M |
|---|---|---|
| everything but a LUT, at its longest | 127 characters | 41 × 41 |
| a film look's LUT | 385, at most 465 | 69 × 69 to 73 × 73 |
| **everything set, any LUT, noise included** | **766** (`RecipeShare.LONGEST`) | **93 × 93** (`RecipeShare.LARGEST`) |

A recipe without a profile is always written as version 1, so apps from before version 2 (camera up to v1.13.1, and
Studio and recipelab.io before it) keep reading it; they refuse a version 2 link rather than read it without its
profile, another look under the same name. Likewise only a recipe with a mixer, grading or LUT is version 3: the apps
that read version 2 (camera v1.14.0 to v1.18.0) say *update the app* to it. Camera v1.12.0 to v1.13.1 had no such answer
yet, and call any later version damaged.

The tables are frozen: a new style, effect, gamma or colour mode goes at the end. The longest version 1 code fits a
version 5 QR code (37 × 37) at error correction M, the longest version 2 code a version 6 (41 × 41). On the camera's
640 × 480 screen a module is 8 whole pixels at 41 × 41, 5 for a film look's LUT and 4 for the largest code there is
(`RecipeShare.modulePixels`).

### On the camera

**Share** (hold MENU on a custom recipe): the card is Studio's — its layout (`RecipeCardLayout`), colours and fonts
(`CardPainter`: static Latin cuts of Inter, Archivo and Space Mono made by `tools/card-fonts.py`, Flutter's letter
spacing and line boxes; CJK lines in the language's font). It shows the recipe's name, a line to make people want it
(`card_pitch`) and a big QR code, and no settings: recipelab.io/r, where the code leads, draws those. The card screen, the picture on the left in the chosen shape (4:5, 1:1, 9:16,
kept in the preferences as `cardShape`), rows on the right. **Save image** puts the picture into playback the way the
overlay app does (`Playback`: the camera released, one of its photos decoded and scaled to the picture's size, the
picture's rows written into it, `JpegExporter`, the camera opened again); it needs one photo the camera took on the
card. The exporter keeps that photo's DateTimeOriginal and DateTimeDigitized (its DateTime is the save time), so
`ExifDates` sets both to DateTime in the saved file, in place. The camera's database files the card under that photo's date
all the same (there is no call to change it), so the newest photo is the one used (`ImageCanvas.newestFirst`, by
`content_created_utc_date_time`): the card then sits last in playback. On reopening, `startPreview` throws on the
A6000 for a while; it is asked again every 250 ms (up to 6 s) until the live view is back, the look applied again. **Show QR code** is the code alone, full screen.

**Read Recipe QR Code** (app menu): the A6000 hands out no live view frames (`getPreviewSize` fails), so after 4 s
without a readable one the shutter takes over. The new picture is the one in DCIM that was not there before the press
(the card's file times read an hour off the app's clock), read once its size stops changing, every 200 ms; small
first (750 px across), larger (1500 px) only when that held no code. The answer shows first; then the shot is deleted
through `AvindexStore.Images.Media.deleteImage(ContentResolver, Uri, long _id)` (found in the firmware's
database_library), so playback does not keep a picture it cannot display. Not straight away: with the camera open
that call hung and the camera then stored no more shots until the app restarted, and letting the camera go for it
left the live view dark. The shots are kept until the app is left (`onPause`, the camera released there anyway),
then deleted; playback, the only place they would show, is outside the app. The call gets 3 s, then the files are
deleted directly and it is not tried again until the app restarts. The photo is read a row at a time into luminance bytes (a quarter of the memory of its
pixels; the whole-pixel read ran out of memory). MENU leaves at any point. The log's `QR` lines time each step.

**RECIPES/LINKS.TXT**: each custom recipe's name and share link, as the camera has no clipboard
(`CustomRecipes.linksText` / `writeLinks`). Brought up to date on every load of the folder (start, return from
Transfer to phone, save, rename, delete, add), written only when its text changed, removed with the last recipe. It is
not a `.YML`, so the recipe reader, the listing and Studio's sync pass it by.

## Transfer to phone

**Hold MENU → Transfer to phone** turns the camera into a small file server for **Recipe Lab Studio**, the phone app:
it starts the camera's own hotspot (Sony's "Direct" mode — the camera is the access point, at `192.168.122.1`) and
serves the memory card's photos and custom recipes over HTTP on port 8080. The phone joins the camera's network and
browses by the embedded previews, downloading what it wants. The camera side only moves files: matching photos to
recipes is the phone's job. There is no other mode: the camera never joins another network, and nothing is broadcast.

It began as *Photo Studio Link*, a separate PMCA app speaking protocol 1; moving it into Recipe Lab made it protocol
2, which adds the JPEGs and the recipe files. Protocol 3 adds one request, `PUT` of a custom recipe file, and
changes nothing else; protocol 4 adds `DELETE` of one; protocol 5 changes nothing on the wire but says the camera reads
format 2 recipe files; protocol 6 likewise says it reads format 3 (a picture profile); protocol 7 lists and previews MP4 clips and changes
nothing else on the wire; protocol 8 changes nothing on the wire but says the camera reads format 4 (a colour mixer, tone points, grading or a cube). The phone app takes photos from any of them, clips from 7 on, sends recipes from 5 on (it writes format 2, which 3 and 4 take but skip), a recipe with a picture profile
from 6 on, a format 4 recipe from 8 on, and deletes them from 4 on. A phone app that predates a protocol refuses the camera (*Update both*), so
Studio ships the new number first.

**Hold MENU → Sync recipes** is the same hotspot and the same server under its own title, with the phone's other way
in on the page (Import → Sync recipes): there the phone lists `RECIPES`, fetches the files it lacks and sends the ones
the card lacks. `MainActivity.openTransfer(sync)` opens either; leaving the page reads the card's recipes again
(`reloadCustoms`), so what the phone sent is in Custom at once. The camera still only moves files: which recipe goes
which way, and what to do with one name set two ways, is decided on the phone.

**The page.** Its own layout in `MenuView.setTransfer`, filled from `DevTools.transferPage` (a `DevTools.TransferPage`:
every string already in the display language), redrawn on every hotspot event and once a second:

| part | shows |
|---|---|
| header | the transfer icon and title, and a status chip: *Starting…* (grey), *Ready* (green), *Error* (red) |
| card | **Network** and **Password**, 22 dp bold monospace (`0`/`O`, `1`/`l` told apart), shrunk to fit; `—` until the hotspot is up |
| under the card | what went wrong in red, if anything (the hotspot's failure, else no card / port 8080 taken); then what to do, wrapped to the width: *join this Wi-Fi, then in Recipe Lab Studio: Import → From camera (Wi-Fi) → Already on the camera's Wi-Fi*, or, after a failure, *Is Airplane Mode on? Press MENU, then open Transfer to phone again* |
| footer | `192.168.122.1:8080` and the last request (`GET /api/files -> 200`, ellipsized), or a hotspot note, or *Waiting for the phone…*; then requests, MB sent, the current rate and how many are running |
| legend | MENU stop (`Keys.H_TRANSFER`) |

Every line is fitted to the width — the card values shrink, the rest wrap or end in an ellipsis — so long
SSIDs, long request paths and the Chinese strings stay on screen. MENU is the only key on the page.

**Stopping.** MENU, or leaving the app any other way (`onPause` — the playback button, power off — and `onDestroy`),
stops it: server off, the Direct group removed, Direct and Wi-Fi off, the window's keep-screen-on cleared, auto
power-off back. While it runs the camera's auto power-off is held off (the `DAConnectionManagerService.apo`
broadcast, renewed every minute), the activity tells the camera framework it is in front (`AppInfoReceive`, as
PMCADemo does), and an uncaught exception turns the hotspot and Wi-Fi off and auto power-off back on before the app
dies.

**The hotspot** (`Hotspot`, `com.sony.wifi.direct.DirectManager` by reflection, the sequence PMCADemo's
`WifiDirectActivity` uses): Wi-Fi on, `setDirectEnabled(true)`, and once `DIRECT_STATE_CHANGED_ACTION` says enabled,
`startGo` on the last of `getConfigurations()` — the camera's own Direct network, the `DIRECT-xxxx:ILCE-6000` one its
smartphone functions use. `GROUP_CREATE_SUCCESS_ACTION` carries a `DirectConfiguration` whose `getSsid()` and
`getPreSharedKey()` are the network and password on the page (read from the configuration `startGo` was given if the
broadcast's copy cannot be read). A body without `DirectManager` says *This camera has no Wi-Fi Direct mode*; one with
no Direct configuration, a refused `setDirectEnabled`, a `GROUP_CREATE_FAILURE_ACTION` (its error code shown) or no
answer in 30 s (`TransferState.START_TIMEOUT_MS`) say so on the red line. There is no fallback. `STA_CONNECTED` /
`STA_DISCONNECTED` show as *A phone joined / left the camera's Wi-Fi* until the first request.

The model in `/api/info` is `model.name` (`KeyProbe`) — `Build.MODEL` is `ScalarA` on every body.

### Protocol 7

HTTP/1.1 on TCP port **8080**, all interfaces, one response per connection (`Connection: close`), files streamed
in 32 KB chunks and never held whole. Paths are relative to the card root, with `/` separators.

| request | response |
|---|---|
| `GET /api/info` | `{"app":"recipe-lab","protocol":8,"model":"ILCE-6000","name":"Sony α6000"}` — non-ASCII `\u` escaped, so `"Sony \u03b16000"` on the wire |
| `GET /api/files` | `{"files":[{"path":"DCIM/100MSDCF/DSC01542.ARW","size":25624576,"modified":1507981649000,"type":"arw"}, …]}`: every `.ARW`, `.JPG`, `.JPEG` and `.MP4` (any case) outside `PRIVATE/`, `AVF_INFO/`, `RECIPES/` and dot-folders, plus the `.MP4` clips directly in `PRIVATE/M4ROOT/CLIP` (XAVC S) and the `.MTS` clips directly in `PRIVATE/AVCHD/BDMV/STREAM` (AVCHD; nothing else under `PRIVATE/` is listed, and `.MTS` nowhere else), newest first (equal times by path, descending), `modified` in epoch ms, `type` `arw`, `jpg`, `mp4` or `mts` (`mp4` from protocol 7; `mts` joined 7 too, as a phone app passes over a type it does not know, and Studio rewraps it into an MP4 on import) |
| `GET /api/preview?path=<rel>&size=small\|large` | `image/jpeg` with `X-Orientation: 1–8`; `size` defaults to `large`. **ARW:** the JPEG embedded in it (about 1616×1080 large, 160×120 small; falls back to the other if one is missing). **JPEG:** `small` is its Exif thumbnail (IFD1, 160×120 on the A6000) — 404 when it has none; `large` is the file itself. The orientation is IFD0's 0x0112, 1 when absent. **MP4:** for `M4ROOT/CLIP/Cnnnn.MP4`, both sizes are `M4ROOT/THMBNL/CnnnnT01.JPG` (orientation 1); for an MP4-mode clip (`MP_ROOT/100ANV01/MAHnnnnn.MP4`), the `MAHnnnnn.THM` beside it (older builds of the camera app 404 it). A missing thumbnail or an AVCHD `.MTS` (the card keeps none; Studio decodes the clip's head) is a 404 `no preview`. Protocol 7 |
| `GET /api/recipes` | `{"files":[{"path":"RECIPES/GOLDENHO.YML","size":214,"modified":1507981649000}, …]}`: every `*.YML` (any case) directly in the `RECIPES` folder (any case) at the card root, by path; `{"files":[]}` when there is none. The path is the card's own spelling, ready for `/files/` |
| `GET` / `HEAD /files/<rel>` | the file as `application/octet-stream`, with `Content-Length` and `Accept-Ranges: bytes`. `Range: bytes=a-b`, `bytes=a-` or `bytes=-n` gives 206 with `Content-Range`; an unsatisfiable range 416 with `Content-Range: bytes */total`. Multi-range or malformed `Range` headers are ignored (200). Recipe files download this way too |
| `PUT /files/RECIPES/<NAME>.YML` | writes the body as that custom recipe file: 201 when new, 200 when it replaced one, with `{"path":"RECIPES/NAME.YML"}` (the card's own spelling of the folder and of a file it replaced; a new name is stored in capitals). `NAME` is one to eight ASCII letters and digits, as the card's file system takes; `Content-Length` is required (411) and at most 8192 (413). The bytes go to `SAVING.TMP` and then take the name, like Recipe Lab's own saves. What the file says is not checked here: Recipe Lab reads it as it reads any file a card brings |
| `DELETE /files/RECIPES/<NAME>.YML` | removes that custom recipe file (any case): 200 with `{"path":"RECIPES/NAME.YML"}` in the card's own spelling, 404 when there is none. Protocol 4 |

Errors are JSON `{"error":"..."}`: 400 for a malformed request or path, 403 for a PUT or DELETE of anything but a recipe file
in `RECIPES`, 404 for a missing file, a file that is not an ARW, JPEG or MP4 (preview) or no preview, 405 for any method
other than GET, HEAD, PUT and DELETE (with `Allow: GET, HEAD, PUT, DELETE`), 500 for a file that cannot be written and
for anything unexpected. Every path — the recipe listing's included — must resolve canonically inside the card
(`StorageRoot`): `..`, `.`, empty segments, absolute paths, backslashes and symlinks that lead out are a 400, and a
`RECIPES` folder or file that links out of the card is left out of the list. The only thing that can be written is a
recipe file in `RECIPES`, and the only thing that can be deleted is one of those; no request touches a photo or a clip.

**Previews.** Nothing is decoded. `ArwPreview` walks the TIFF — the IFD chain, SubIFDs, `0x0201/0x0202` and
compression-6 strips — and picks by pixel size; a candidate counts only if it lies inside the file, starts with SOI
and has a baseline / progressive SOF. On the A6000, IFD0 holds the 1616×1080 preview and IFD1 the 160×120 thumbnail.
A camera JPEG carries the same structure in its APP1 `Exif\0\0` segment, whose offsets count from the TIFF header:
`ArwPreview.locateExif` finds that segment and runs the same walk with the TIFF's base offset, bounded by the segment.

**Finding the camera.** Nothing to discover: in the camera's own network it is always `192.168.122.1:8080`, which
the phone app uses once it is on that Wi-Fi.

**Speed.** The A6000 has 2.4 GHz 802.11n and a slow card bus: about 1 MB/s, some 25 s for a 24 MP ARW. Previews are
about 1.1 MB large and 12 KB small.

### Code

```
src/com/voxivoid/recipelab/transfer/
  TransferMode.java     the Android half: the hotspot, auto power-off, the broadcasts, the lifecycle MainActivity drives
  Hotspot.java          Sony's Direct mode by reflection; every call fails soft
  TransferState.java    what the page knows: starting / ready / why it failed, the network and password, the timeout — no Android, covered by test/
  LinkServer.java       sockets, routing, streaming (32 KB buffer, at most 6 connections, one response each)
  HttpRequest.java      request-head parsing and percent-decoding
  ByteRange.java        Range header → 200 / 206 / 416
  StorageRoot.java      request path → canonical file inside the card
  FileIndex.java        the photo and clip listing and the recipe listing, and their JSON
  ArwPreview.java       the TIFF walk to the embedded JPEGs, in an ARW or in a JPEG's Exif
  Protocol.java         the app name, the protocol version, the port, the hotspot address, and the info document
  Json.java, Stats.java, Utf8.java, Logger.java, HttpException.java
```

Everything in `transfer/` but `Hotspot` and `TransferMode` is in `UNITS` in `tools/test.sh`, compiled without
`android.jar`. The words on the page are `DevTools.transferPage` / `transferProblem`, through `Lang` like every other
screen; the legend is `Keys.H_TRANSFER`.

### Testing it without a camera

```bash
./tools/transfer-host-server.sh /path/to/card          # port 8080
./tools/transfer-host-server.sh /path/to/card 0        # any free port; it prints "PORT n"
```

The app's own server, built against the bare JDK and run on this machine, answering as an ILCE-6000 for a folder
laid out like a card (`DCIM/100MSDCF/*.ARW`, `*.JPG`, `RECIPES/*.YML`). It is what the phone app's end-to-end tests run
against: type this machine's address in the phone app.

**On the camera.** The hotspot has been seen working on an A6000, with RAWs transferred to the phone. Still to
prove: this page's layout on the LCD (it was only rendered off the camera), that auto power-off stays off for a long
import and comes back after, other bodies, and the failure lines (none could be provoked on the A6000).

## The tabs of a recipe's settings

`EditPage` holds them, with the names and the order of Studio's recipe editor (`RecipeTool`, in its
`camera_look_tools.dart`), so a setting is found in the same place on both; *Quality* is the camera's own and last. When
Studio moves or renames one, follow it here. A tab is a list of rows of `Params`, of which those that do something for the
look staged show (`Params.rowVisible`); the row numbers are what the preferences keep, so they never change. LUT shows only
with a cube. *Mixer* and *Grading* hold the same few values for each colour or range (a group), so they have one line more.

`MainActivity.line` says which line of the panel the cursor is on: the recipe's name, the tabs or the edit buttons. On the
tabs the page takes the panel's place at the bottom, at most a third of the screen, legend included
(`ScreenBudget.PAGE_MAX`), with the panel's edit buttons under the name while there are edits (one row more, `PAGE_MAX_EDITED`); they take the cursor with UP
from the tabs, back on the panel. From the top: the recipe's name, the edit buttons, the tabs, the groups, the values, the legend. Five values show at once (`EditPage.SHOWN`),
a longer tab scrolls; the room under the tabs is the same on every tab, so the tabs do not move.

| key | on a tab | on a group (Mixer, Grading) | on a value |
|---|---|---|---|
| left / right | the next tab, wrapping | the next group, wrapping | changes it |
| wheel, any dial | the next tab | changes the value picked last, and takes the cursor to it | changes it |
| up | the recipe's name | the tab | the one above; from the first, the group or the tab |
| down | in, as centre | the value picked last | the one below; from the last, nothing |
| centre | in: the group, else the value picked last | the value picked last | back to the group, else the tab |
| trash | the panel's: hide, hold to reset | nothing | its default (`Params.reset`), on the press |
| MENU | the panel's: leave, hold for the app menu | the tab | the group or the tab |
| Fn | the brand list | nothing | nothing |
| shutter | shoots, the page stays | same | same |

Orange is the cursor, on one thing only, and the dots: a tab, group or row with a setting off the camera's neutral look
(`EditPage.changed`, as Studio's `isSet`; `Params.def` is that look). Choices (`Params.isChoice`) are drawn between arrows
and wrap, numbers on a track and stop at its ends. One step is 1, on the grade and the LUT's strength `Params.LUT_STEP` (5);
the grade's hue wraps.

A change goes through `previewLater`, and what is in the 3D LUT through the debounced `lutSync`. When the helper answers
`LUT NOTRIGGER`, Mixer and Grading say *Live view does not show this yet*. Edits not applied are gone when the app is left.
Mixer and Grading stay under black and white styles and Picture Effects: how the 3D LUT behaves there has not been checked
on a camera.

## Keys on every body

Issue #18. The A6000 has Fn, AEL and C1; the A5100 and A5000 have none of them, the A7S II's AEL did nothing in both
reports, and the compacts differ again. So every function has a route on keys **every** body has — wheel, four-way,
centre, MENU, trash, shutter — and Fn is the one shortcut on top:

| function | every body | shortcut |
|---|---|---|
| store the recipe | centre | — |
| favorite | hold centre | — |
| brand list | hold MENU → Browse recipes | Fn |
| hide the panel | trash, or hold MENU → Panel visibility | — |
| reset to factory | hold trash, or hold MENU → Reset settings — both ask first | — |
| developer tools | hold MENU → Developer | — |
| exit | MENU | — |

**Unbound on purpose.** Trash hides the panel on every body, so AEL — missing on the A5100 / A5000, dead on the A7S II —
adds nothing. C1 only ever opened the developer menu, which the app menu now reaches. DISP is dropped because
of what it might be on a body where it is printed on the wheel's top (A6000, A5100, A7 bodies): there the press arrives
as `K_UP` — walking the panel works on the A6000 — but a body that sent 608 for it would have its wheel-up hide the panel
or close the list. All three are swallowed on every screen and shown by the key logger.

**Holds.** Three keys have a press and a hold (`Keys.Hold`, `HOLD_MS` 600 ms): centre (pick / favorite), MENU (exit /
app menu) and trash (hide / ask to reset). The hold is timed with a `Handler.postDelayed` armed on the press and
cancelled on the release, so it does not depend on the firmware delivering key-repeat events. Centre and MENU run their
press action on the **release**; a hold that has fired swallows the release. Trash too: it hides the panel (or closes
the brand list) on the release, and a hold brings up the reset question instead, so holding it never touches the panel.
The question defaults to Cancel, and the legend never names the hold: it is there for whoever needs it, not as an
invitation. Holds are cleared in `onPause`, and the release bookkeeping runs whatever is on screen, so a release that
lands on a prompt does not leave a key stuck.

**The trash hold and a lost release.** A fired timer means the key is still down — the release would have cancelled it
— except on a body that loses the release. So when `ScalarInput.getKeyStatus(scan).status` says the key is already up,
the fired hold counts as a press and hides (`Keys.trashHoldActs`); when the camera will not say, it is a hold, and the
worst case is a question that defaults to Cancel.

**Repeat.** A key-repeat (`getRepeatCount() > 0`) of centre, MENU, trash or Fn is dropped, so a held Fn no longer
opens and then closes the list; the four-way and the dials keep theirs.

**Which keys a body has.** `KeyProbe` asks `com.sony.scalar.sysutil.ScalarInput.getKeyStatus(scan).valid` by reflection,
once per key — how Sony's own app framework counts dials and gates the zoom lever. The legend names Fn only when it
reads 1; when the call is missing or throws, the legend names the universal keys alone. There is no per-model table: nobody can keep one verified. Model and platform come from
`ScalarProperties.getString("model.name" / "version.platform")` — `Build.MODEL` is `ScalarA` on every body — and are
only shown, never branched on. None of this has been checked on a camera yet; the key logger is how it will be.

**Not done yet, until the logger has codes to show:** still review on PLAY (#43), the A7 II AF/MF–AEL lever codes
(589 / 638), what to do with the zoom lever and flash (HX60, #42), and swapping the top dial's
direction on the platform-1 NEX bodies, which Sony's framework does.

On the first launch of a build with these keys a toast says where things went (`Keys.NOTICE`, once, pref
`keysNoticeSeen`).

Favorites live in `getPreferences(MODE_PRIVATE)` under `favorites`, as recipe **names** joined with `|` (so a table
that gains a recipe does not shift the marks); a name the table no longer has is dropped on load. A custom recipe is
stored as `custom:<name>`, and its mark is kept while its card is out (`Favorites.encode` carries over the custom names
it cannot resolve); rename moves it, delete drops it. They are app storage, not the camera settings store: a power cycle
keeps them, an uninstall does not.

## Developing on WSL

This is how the machine is set up: everything except talking to the camera happens inside WSL.

**Keep the repository on the Linux filesystem** — `~/code/...`, never `/mnt/c/...`. Windows
drives are reached over the 9p protocol, where each file operation costs milliseconds instead
of microseconds. A build does thousands of them, so the difference is seconds versus minutes,
and every git command crawls.

Where things live:

| | |
|---|---|
| `~/toolchains/jdk17` | JDK 17 (Temurin) |
| `~/Android/Sdk` | build-tools 30.0.3, platform-28, NDK r16b |
| `~/.keys/recipelab-release.keystore` | the signing key, `chmod 600` |
| `~/.keys/recipelab-release.password` | its password, `chmod 600` — never in the repo |
| `~/code/sony-pmca-re` | Sony-PMCA-RE — dumps, the updater shell, installing |
| `~/code/a6000-dumps` | firmware and settings-store dumps |
| `~/code/pmca-scripts` | camera helper scripts |

Worth putting in `~/.bashrc`:

```bash
export JAVA_HOME=$HOME/toolchains/jdk17
export ANDROID_SDK=$HOME/Android/Sdk
export ANDROID_NDK=$ANDROID_SDK/ndk/16.1.4479499
export PATH="$HOME/.local/bin:$PATH"      # gh lives here
export BROWSER=wsl-browser                # so `gh auth login` opens Windows Firefox
```

To build with the project key instead of a throwaway one:

```bash
export ANDROID_KEYSTORE_B64="$(base64 -w0 ~/.keys/recipelab-release.keystore)"
export ANDROID_KEYSTORE_PASSWORD="$(cat ~/.keys/recipelab-release.password)"
export ANDROID_KEY_ALIAS=probe
export ANDROID_KEY_PASSWORD="$ANDROID_KEYSTORE_PASSWORD"
```

The keystore is PKCS12, so the store and the key share one password. The password and the
keystore are both kept in the maintainer's password manager; losing the keystore means no
update can ever install over an existing Recipe Lab again.

An APK signed with a different key **cannot be installed over an existing Recipe Lab** — the
app has to be removed first — so use these whenever you are updating a camera that already
has it.

`npm ci` is only needed for the release tooling (semantic-release, `tools/next-version.sh`).
No JavaScript ships in the APK.

### Things that bite

- **`apksigner` and `keytool` exec `java` from `PATH`**, so `JAVA_HOME` on its own is not
  enough; `build.sh` prepends `$JAVA_HOME/bin` for exactly this. Without it, step 6 fails with
  `exec: java: not found`.
- **`BROWSER` is word-split**, so a path containing spaces cannot be used directly.
  `~/.local/bin/wsl-browser` is a two-line wrapper that quotes the Windows Firefox path.
- **`sudo` prompts for a password**, so anything needing root — usbip tools, udev rules —
  cannot be scripted unattended.
- **The camera is invisible from WSL.** See [Installing on the camera](#installing-on-the-camera).

## Building

Toolchain, both platforms: **JDK 17**, Android SDK **build-tools 30.0.3** with a platform jar (**API 28**), and
**NDK r16b** — the last NDK with the GCC toolchain this Android 2.3.7 target needs. `jni/Application.mk` pins
`APP_ABI := armeabi`, `APP_STL := stlport_static`, `APP_PLATFORM := android-14`, `NDK_TOOLCHAIN_VERSION := 4.9`;
that combination is what rules out every later NDK.

```
git clone --recursive https://github.com/voxivoid/recipe-lab-sony-pmca.git
cd recipe-lab-sony-pmca
```

**Linux / WSL / macOS** — `build.sh`. This is what CI runs and the supported way to build:

```bash
export JAVA_HOME=$HOME/toolchains/jdk17
export ANDROID_SDK=$HOME/Android/Sdk
export ANDROID_NDK=$ANDROID_SDK/ndk/16.1.4479499
./build.sh                 # X.Y.Z-dev.N
RELEASE=1 ./build.sh       # X.Y.Z — the tag must match the manifest
```

Setting the toolchain up from nothing, no root required:

```bash
# JDK 17
curl -sL -o jdk.tar.gz "https://api.adoptium.net/v3/binary/latest/17/ga/linux/x64/jdk/hotspot/normal/eclipse"
mkdir -p ~/toolchains/jdk17 && tar xzf jdk.tar.gz -C ~/toolchains/jdk17 --strip-components=1

# Android cmdline-tools, then the three packages
curl -sL -o cmdline.zip "https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip"
mkdir -p ~/Android/Sdk/cmdline-tools && unzip -q cmdline.zip -d /tmp/ct
mv /tmp/ct/cmdline-tools ~/Android/Sdk/cmdline-tools/latest
yes | ~/Android/Sdk/cmdline-tools/latest/bin/sdkmanager --licenses >/dev/null
~/Android/Sdk/cmdline-tools/latest/bin/sdkmanager \
  "build-tools;30.0.3" "platforms;android-28" "ndk;16.1.4479499"
```

About 3 GB installed. `build.cmd` is the Windows equivalent and is kept in step with
`build.sh`, but the toolchain it needs is no longer installed on this machine.

To sign with the project key rather than a throwaway one, set
`ANDROID_KEYSTORE_B64` (`base64 -w0 <keystore>`), `ANDROID_KEYSTORE_PASSWORD`,
`ANDROID_KEY_ALIAS` and `ANDROID_KEY_PASSWORD` — the same four values CI holds as secrets.

Both scripts park the platform's `errno.h` shim (updater-only, it shadows the NDK header), then run ndk-build,
aapt, javac (`-encoding UTF-8`), d8 (invoked as `java -cp d8.jar`, because `d8.bat` uses whatever Java is on
PATH), zipalign and apksigner — **v1 signing only**, since the camera does not understand v2/v3.
`build.sh` restores `errno.h` from an `EXIT` trap, so an aborted build never leaves the submodule dirty.

**Signing.** With no keystore configured, both scripts generate a throwaway key. An APK signed with a
different key **cannot be installed over an existing one** — the camera would need the app removed first.
CI therefore signs with the project key, held as the `ANDROID_KEYSTORE_B64` repo secret; set the same four
`ANDROID_KEYSTORE_*` variables locally if you need a build that updates an existing install in place.

## Unit tests

```bash
export JAVA_HOME=$HOME/toolchains/jdk17
./tools/test.sh              # everything
./tools/test.sh Writes       # only test classes whose name contains "Writes"
```

That is the whole of the `test` CI job on work branches; `dev-build` runs the same script before every
development build and `create-release` before anything is pushed to `main`. It needs a JDK 17 and nothing else: the classes listed in `UNITS`
are compiled against the bare JDK — no `android.jar`, no NDK — then the tests under `test/` are compiled and run
with the JUnit 5 console launcher, one jar fetched from Maven Central into `out/test/` on first use and checked
against a SHA-256 pinned in the script (`JUNIT_JAR=<path>` points it at a copy when offline). Reports land in
`out/test/reports/`.

**What is covered.** Everything that decides without the camera lives in `Params`, `Recipes`, `Favorites`,
`CustomRecipes`, `Library` and `NameEntry`, and the tests pin it down:

| | |
|---|---|
| `RecipesTest` | the table itself — 89 entries (the factory look, the 76 film looks and the twelve picture profiles), group order, every value inside its row's range, kelvin in whole hundreds, sub-parameters that exist for the effect; labels, `summary()`, wrap-around navigation |
| `ParamsCodecTest` | how the store encodes each row (DRO bytes, any Picture Profile reading as on, magenta-positive G-M, the quality pair, signed vs unsigned slots) and how it reads back |
| `ParamsWritesTest` | which bytes ENTER writes for a recipe — golden lists for a few, and every recipe stored over a factory camera, then on top of each other, read back through the same decoder |
| `ParamsPreviewTest` | the `Camera.Parameters` the live preview sets, recipe by recipe |
| `ParamsRowsTest` | which rows show, stepping (wrap vs clamp, the effect → SUB / quality side effects), what a value says |
| `ParamsHudTest` | the meta line (warnings only: RAW under an effect, no live preview — the values are on the tabs), the minimal pill, the quality prompt |
| `ParamsToolsTest` | the snapshot tool's id list — including that `res/raw/ids.txt` is well formed and lists every slot the app writes — and its diff lines |
| `DevToolsTest` | the app menu and developer menu rows, About, the Transfer to phone page (chip, card, problem and instruction lines, footer, in Chinese too) and the key logger's lines, settle delays, the sample run's progress / finish lines, and its manifest — a parsable line per recipe, in run order |
| `KeysTest` | the press / hold gesture, the trash-hold guard, and that the legend never names a key the body lacks — every function on a universal key, Fn only when reported, the order pick · browse · save · fav · menu · hide · exit, the reset hold never hinted |
| `KeyProbeTest` | that the key probe answers "unknown" off the camera instead of throwing |
| `KeyProbeCameraTest` | the key probe against test doubles of Sony's `ScalarInput`, `KeyStatus` and `ScalarProperties` (`test/com/sony/scalar/sysutil/`, shaped like the OpenMemories-Framework stubs): the reflection finds the real signatures, only `valid == 1` is a key, only `status == 1` is a press. The doubles throw for anything a test did not set up, which is how the "off the camera" answers stay null |
| `FavoritesTest` | the favorites list — stored by name, unknown names dropped, marking order kept, toggle, the highlight after a removal, custom recipes as `custom:<name>` kept while their card is out — and the browser's group order: All, Favorites, Custom with its New row, the brands; the wheel looping through the group last picked from, stored by name, falling back to all when that group is empty |
| `RecipeFormatsTest` | the file's versions: numbered 1, 2, 3 … with the newest written, every writer read back by its own reader, each file read by the version it names (a stand-in version 3 beside formats 1 and 2), format 2's family line (missing, another family, exact spelling), unknown versions skipped whole, the shared envelope |
| `EditPageTest` | the tabs: every row on one of them and only once, every key on a tab, a group and a value, steps, limits and the hue's wrap, defaults, scrolling, marks, tracks and swatches |
| `LutMixTest`, `LutLookTest` | the 3D LUT look: the mixer's table as it was before cube and grade joined it, each grading range, blending, balance and tint, the order of the steps, the lines (every bad value by its key), `look.txt` and its versions |
| `LutChartTest` | the colour chart shots: every table byte for byte `tools/lut-chart.py`'s and in its order (`test/fixtures/lut-chart-tables.txt`; the script itself too where there is a `python3`), no photo without its confirmed table, no ending without a confirmed way back, the wiring of that in `MainActivity`'s source, `CHART.TXT` |
| `LutLookGoldenTest` | `test/fixtures/lutlook-golden.txt`: composed tables Recipe Lab Studio checks itself against (`RECIPELAB_WRITE_GOLDEN=1` writes it; copy it to Studio) |
| `LutRecipeTest` | the look in a recipe file (`recipe-lut-mixed.yml` and `recipe-lut-largest.yml`, shared with Studio the same way), and staged: the rows and the cube beside them |
| `CardLogTest` | the log's 8.3 names and folder, appending and creating the folders, the roll-over (one old file, never the diff), the line format, the refused-write, written-slots and dropped-preview lines |
| `CustomRecipesTest` | the recipe file: every built-in look survives a round trip, hand-edited files (BOM, CRLF, case, comments, unknown keys) still read, a newer format or any out-of-range value skips the file with the reason, names and default names, file names, and save / edit / rename / delete / load against a temporary folder |
| `LibraryTest` | one index over the table and the custom recipes: the wheel walks into them and wraps, the panel counts them in the total |
| `NameEntryTest` | the name editor: the placeholder the first character replaces, capitals, delete, the length limit, walking the grid with the four-way and the wheel |
| `TransferStateTest` | Transfer to phone's page state: the hotspot starting, up with its network and password (quotes off), failing and why, the start timeout |
| `LinkServerTest` | the protocol 8 server on an ephemeral port against a temporary card, over real sockets: DELETE of a recipe file (removed, refused, missing), PUT of a recipe file (new, replaced, refused, too large, a folder that links out), `/api/info`, the ARW and JPEG listing, ARW and JPEG previews (the Exif thumbnail, the file itself, none), the clip listing, thumbnails and a ranged clip download, `/api/recipes` in any case, ranges, HEAD, 405, path traversal and symlinks that lead out, concurrent downloads, the counters |
| `FileIndexTest`, `ArwPreviewTest` | the photo listing (ARW and JPEG, `type`, newest first, `PRIVATE` / `AVF_INFO` / `RECIPES` / dot-folders skipped) and the recipe listing; the TIFF walk on synthetic ARWs and on JPEGs with an Exif thumbnail (both byte orders, kept inside the segment). `RECIPELAB_TEST_ARW=/path/to/A6000.ARW` adds checks against a real file |
| `HttpRequestTest`, `ByteRangeTest`, `StorageRootTest`, `SmallPartsTest` | request parsing, `Range`, the path rules, JSON escaping, the info document, the rate meter |
| `ReleasedFilesTest` | updating the app loses nothing: `test/fixtures/released` holds what released versions wrote, made by running their code (recipe files of formats 1 to 3, the preferences, the built-in recipes' order), and it must read as it was saved; a recipe without a mixer, grading or LUT is still written byte for byte as v1.17.3 did; a newer app's files and links are left alone |
| `RecipeShareTest`, `QrScanTest` | the share code against the shared vectors, every field's range, refused codes, version 3's every value, any of its links cut short or with a character changed, its digits, the rounding of a LUT, the largest recipe there can be (a LUT of noise) within its size; a generated code read back from a live view frame, a photo, small and off centre, light on dark, the largest code turned and blurred at both photo sizes; what a code holds; which pictures a press added and which to read; the photo's read size |
| `RecipeCardLayoutTest`, `ImageCanvasTest` | the card in each shape: Studio's numbers, nothing overlapping or off the picture, a story inside its safe area; the scaler's steps and the memory checks of a picture into playback |
| `LangTest` | the display language: every table has every key and keeps English's placeholders, every key the code asks for exists, the language page's choices and moves, what Auto resolves to, that samples.txt, locks.txt and favorites stay English in any language, and that each bundled font has a glyph for every character its table uses (read from the font's own cmap) |

**What is not, and cannot be.** `MainActivity` (key dispatch, overlays, the camera and the JNI store), the
Canvas views (`PickerView`, `PromptView`, `MenuView`, `KeyboardView`, `HintBar`, `Legend`), `UiFont` and `jni/jni.cpp` need a running camera or an
Android runtime; there is no Gradle and no Robolectric here, and a mock of `CameraEx` would prove nothing. Those
stay on the [on-camera checklist](CONTRIBUTING.md#on-the-camera). Likewise the slot ids themselves: a
test can show that the app writes `0x01070175 = 6`, not that the camera means B&W by it.

**Keeping it that way.** New logic that does not need the camera goes into `Params` (or `Recipes`, `Favorites`,
`DevTools`, `Keys`, `KeyProbe`, `Lang`, or a new class listed in `UNITS` in `tools/test.sh`) with a test next to it, and is called from `MainActivity`, never the
other way round. `tools/test.sh` compiles those classes without `android.jar` on purpose: an `android.*` import in either fails there before it fails in CI. Tests
are plain JUnit 5 (`org.junit.jupiter.api`), one behaviour per method, no mocking library; `Fixtures` has a
factory-fresh camera as rows and as store bytes and a fake store to write into.

### Installing on the camera

**Build in WSL, install from Windows.** WSL2 is a VM with no USB controller, so the camera is
only reachable from the Windows side. Everything else — building, dumps, git, releases — is
WSL-native.

```bash
./build.sh                              # in the repo
~/code/pmca-scripts/install-to-camera.sh   # copies the APK over and drives Sony-PMCA-RE
```

The camera must be on, with `Setup → USB Connection` set to **Mass Storage**. The script
uses the Windows Python at
`C:\Users\voxiv\AppData\Local\Programs\Python\Python311\python.exe` against the
Sony-PMCA-RE checkout at `C:\Users\voxiv\pmca\src`; those two are the only things this
project still needs on Windows.

If you would rather install from inside WSL as well, `~/code/pmca-scripts/setup-usb-wsl.sh`
sets up the Linux half of USB forwarding (usbip tools, the `054c` udev rule, pyusb). The
Windows half is `usbipd-win`: `winget install dorssel.usbipd-win` once from an Administrator
PowerShell, `usbipd bind --busid <id>` once per camera, then `usbipd.exe attach --wsl --busid
<id>` after each replug. Forwarding a USB device needs a Windows-side driver either way —
that part cannot be removed.

## Versioning

`AndroidManifest.xml` `android:versionName` is the **single source of truth**, and always holds the *next
target release* (`X.Y.Z`, no suffix). Nothing else stores a version — not the README, not the Java source.

```
versionCode = MAJOR*10_000_000 + MINOR*100_000 + PATCH*1_000 + P
P = N    dev prerelease, N = commits since the last v* tag (1..998)
P = 999  release
```

`999` makes a release outrank every prerelease before it, so `1.1.0` installs cleanly over `1.1.0-dev.42`
instead of being refused as a downgrade.

| script | does |
|---|---|
| `tools/version.sh` | computes `VERSION_NAME` / `VERSION_CODE` for a build; sourced by `build.sh` |
| `tools/bump-version.sh <x.y.z>` | opens the next cycle — the only way a version is ever typed |
| `tools/check-version.sh` | CI gate: manifest is consistent and no version mirror has crept back in |
| `tools/dev-notes.js <version>` | prints the notes for a dev build from the commits since the last `v*` tag, using the same semantic-release generator and preset as a release |

A build never mutates the checked-in manifest; it writes `out/AndroidManifest.xml` and points `aapt` there.

## Adding recipes

Adding a recipe is one line in `Recipes.java` inside its brand block. Adding a brand is a new entry in `GROUPS` plus
a block of recipes.

**Saturation, contrast and sharpness stop at ±3.** The live preview takes more (saturation to ±16), which is why a
look beyond the menu range looks right inside the app, but the camera does not keep it: after the app exits the menu
reads a stored Vivid `+5` back as `+1` and a Neutral `-4` as `-1`, and the look goes with it. `Params.ROW_MIN` /
`ROW_MAX` stop the editor at ±3, the preview clamps to it, and `RecipesTest` fails any recipe outside it. For more
punch reach for Vivid and contrast; for less, Neutral at `-3` with DRO off.

**Colour-temperature recipes cannot be judged indoors.** A fixed kelvin renders relative to the light in the room,
not to the recipe's intent: 5600K under warm indoor light comes out amber, and 3200K comes out nearly neutral.
Shoot those eight in daylight before deciding anything about them.
