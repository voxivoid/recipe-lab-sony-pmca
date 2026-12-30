<p align="center">
  <img src="dist/icon-512.png" width="96" alt="Recipe Lab icon">
</p>

<h1 align="center">Recipe Lab</h1>

<p align="center">
  Film simulations and camera looks for the <b>Sony</b> cameras that support <b>PlayMemories Camera Apps</b>, stored in the camera itself.<br>
  <sub>
    <img src="https://img.shields.io/github/v/release/voxivoid/recipe-lab-sony-pmca?label=version" alt="version"> ·
    <a href="https://recipelab.io">Website</a> ·
    <a href="https://github.com/voxivoid/recipe-lab-sony-pmca/releases/latest/download/RecipeLab.apk">Download the app</a> ·
    <a href="https://recipelab.io/recipes">See every recipe</a> ·
    <a href="https://recipelab.io/studio">Recipe Lab Studio</a> ·
    <a href="https://discord.gg/TuJrY4Ypc">Discord</a>
  </sub>
</p>

<h3 align="center">Do you love this project? Leave a tip!</h3>

<p align="center">
  <a href="https://ko-fi.com/voxivoid"><img
    src="https://img.shields.io/badge/Tip_on_Ko--fi-%E2%98%95-ff5e5b?logo=kofi&logoColor=white&style=for-the-badge"
    alt="Tip on Ko-fi"></a>
  <a href="https://github.com/sponsors/voxivoid"><img
    src="https://img.shields.io/badge/Sponsor_on_GitHub-%E2%9D%A4-db61a2?logo=githubsponsors&logoColor=white&style=for-the-badge"
    alt="Sponsor on GitHub"></a>
</p>

<p align="center">
  <sub>
    Recipe Lab is built and maintained by one person. Tips pay for keeping it maintained, for building new features,
    and for buying the cameras it has to be tested on — I currently only own a Sony a6000.
  </sub>
</p>

---

**Contents**

- [What it is](#what-it-is)
- [The recipes](#the-recipes)
- [Compatibility](#compatibility)
  - [Cameras that run PlayMemories apps](#cameras-that-run-playmemories-apps)
  - [Cameras that cannot run camera apps](#cameras-that-cannot-run-camera-apps)
- [Installing](#installing)
- [How to use](#how-to-use)
- [Custom recipes](#custom-recipes)
  - [Making one](#making-one)
  - [The edit buttons](#the-edit-buttons)
  - [Rename, delete, favorite](#rename-delete-favorite)
  - [Sharing](#sharing)
- [Transfer to phone](#transfer-to-phone)
- [What it changes](#what-it-changes)
- [Uninstalling](#uninstalling)
- [Troubleshooting](#troubleshooting)
- [For developers](#for-developers)
- [Credits](#credits)

---

## What it is

Recipe Lab is a small app that runs on the camera itself — on Sony cameras that support PlayMemories Camera Apps, such
as the A6000, A6300, A6500 and A7 II (see [Compatibility](#compatibility)). It comes with 76 colour recipes that
recreate the looks of other cameras — Fuji film simulations, Ricoh GR image controls, Leica, Hasselblad, Canon and
Nikon colour, Sony's newer Creative Looks — and of classic film stocks from Kodak, Fuji, Cinestill, Agfa and Ilford.
You can also make your own, and share them. On the A6000 and [some other bodies](#picture-profiles) it also adds
[picture profiles](#picture-profiles): S-Log2, S-Log3, HLG and more, with the adjustments of Sony's Picture Profile menu.

**Recipe Lab has a phone app too.** [**Recipe Lab Studio**](https://recipelab.io/studio) develops your RAWs on iPhone,
iPad and Android with these same looks, plus the film grain and mist a camera cannot do. The camera sends it photos
and recipes over Wi-Fi ([Transfer to phone](#transfer-to-phone)), so a look you made on the camera is on the phone,
and a look you made on the phone is on the camera. The camera app stays what it is: the looks, stored in the camera.

You turn the wheel, watch the live image change, press a button. From then on the camera shoots that way in **every
mode**, photo and video, with the app closed. Turn it off and on, it is still there.

> **Honest note.** The A6000 has no Picture Profile menu and cannot store tone curves. Every recipe is built only from
> what this camera *can* keep: Creative Style, saturation, contrast, sharpness, white balance, exposure bias, Picture
> Effect and one hidden colour setting Sony never exposed. So these are approximations of a look, not copies of another brand's colour science.
> The [picture profiles](#picture-profiles) are the exception: they write the tone curve into the camera's memory, and
> the app puts them back by itself after each power-on.

## The recipes

| brand | recipes |
|---|---|
| **Sony** | Factory (the camera's own look), PT, NT, VV, VV2, FL, IN, SH |
| **Fuji simulations** | Provia, Velvia, Astia, Classic Chrome, Classic Negative, Nostalgic Neg, Reala Ace, Pro Neg Std / Hi, Eterna, Eterna Bleach Bypass, Acros, Acros +Ye / +R / +G, Sepia |
| **Fuji film** | Pro 400H, Fortia 50, Superia 400, C200, Natura 1600 |
| **Kodak** | Portra 160 / 400 / 800, Gold 200, Ultra Max 400, Color Plus 200, Ektar 100, Ektachrome E100, Kodachrome 64, Vision3 500T, Vision 200T (Asteroid City), Tri-X 400, Tri-X 1600 (pushed), T-Max |
| **Cine** | Cinestill 50D, Cinestill 800T, Classic Cinema, Rec709 Video |
| **Ricoh GR** | Positive Film, Negative Film, Bleach Bypass, Retro, Cross Process, Hi-Contrast B&W, Hard Monotone, Soft Monotone |
| **Leica** | Contemporary, Classic, Eternal, Monochrom |
| **Hasselblad** | HNCS Natural |
| **Canon / Nikon** | Canon Standard / Portrait / Faithful, Nikon Flat / Vivid |
| **Panasonic / Olympus** | L.Monochrome D, L.ClassicNeo, Pop Art, Pale & Light |
| **Other stocks** | Agfa Vista 200, Agfa Ultra 100, Polaroid / Instax |
| **Ilford** | HP5, FP4, Delta 100, Delta 3200, Pan F 50 |

**[See every recipe on the same subject →](https://recipelab.io/recipes)** — 77 frames, one scene, one
exposure, straight out of the camera.

Recipes marked **JPEG only** in the app (Acros +R, Tri-X 1600, GR Retro, GR Hi-Contrast B&W, Sony SH, Polaroid) are
built on a Picture Effect because, against the reference frames, its tone
curve gets closer than Creative Style can; everything else stays Creative Style on purpose.

Not included: V-Log, Blackmagic Film, Cinelike D and tinted black & white (selenium, cyanotype). Sony's camcorder
*Cinematone* gamma exists in the firmware but the A6000's camera layer neither lists nor accepts it. S-Log is not a
setting the camera can store either; see [Picture profiles](#picture-profiles) for how the app adds it.

## Compatibility

Recipe Lab has no model check in it, and every Sony body that runs PlayMemories apps has the same settings store — so
it should install and work beyond the A6000.

The catch: the setting IDs were found on an A6000 and may sit elsewhere on another body, so a recipe could land in the
wrong place. A camera gets a ✅ only once someone has stored a recipe on it and power-cycled the camera.

Tried one? File a
[compatibility report](https://github.com/voxivoid/recipe-lab-sony-pmca/issues/new?template=compatibility_report.yml).
Failures are as useful as successes.

### Cameras that run PlayMemories apps

✅ someone has run it on that body · ❔ app-capable, nobody has reported back yet · ❌ reported not to take the app

| camera | model code | status | comment |
|---|---|---|---|
| **A6000** | ILCE-6000 | ✅ | built and tested on it |
| **A6500** | ILCE-6500 | ✅ |  |
| **A5100** | ILCE-5100 | ✅ | no **Fn** button: the brand list is under **hold MENU → Browse recipes** |
| **A7 II** | ILCE-7M2 | ✅ |  |
| **A7** | ILCE-7 | ✅ |  |
| **NEX-5T** | NEX-5T | ✅ | some menu labels read differently ([#22](https://github.com/voxivoid/recipe-lab-sony-pmca/issues/22)) |
| **A6300** | ILCE-6300 | ✅ |  |
| **A7R** | ILCE-7R | ✅ |  |
| **A7R II** | ILCE-7RM2 | ✅ | one of four reports lost the look after a power cycle — check the mode dial is not on **MR** / **1** / **2** ([#82](https://github.com/voxivoid/recipe-lab-sony-pmca/issues/82)) |
| **RX100 V** | DSC-RX100M5 | ✅ |  |
| **HX60 / HX60V** | DSC-HX60 | ✅ | zoom and flash could not be used ([#42](https://github.com/voxivoid/recipe-lab-sony-pmca/issues/42)) |
| **A7S II** | ILCE-7SM2 | ✅ | the image stabiliser misbehaved with a manual lens while the app was open ([#48](https://github.com/voxivoid/recipe-lab-sony-pmca/issues/48)) |
| **RX100 III** | DSC-RX100M3 | ✅ | one owner could not get the look into **MR** even after registering it from P/A/S/M and power-cycling ([#117](https://github.com/voxivoid/recipe-lab-sony-pmca/issues/117)) |
| **RX1R II** | DSC-RX1RM2 | ✅ |  |
| **A5000** | ILCE-5000 | ✅ | no **Fn** button: the brand list is under **hold MENU → Browse recipes**; one sample run froze the camera after about eight frames, and only pulling the battery brought it back ([#58](https://github.com/voxivoid/recipe-lab-sony-pmca/issues/58)) |
| **HX90 / HX90V** | DSC-HX90 | ✅ |  |
| **NEX-5R** | NEX-5R | ✅ | one owner (firmware 1.00): 1.7.0 and earlier run, 1.8.0 onward start with a black screen and the app is unusable ([#130](https://github.com/voxivoid/recipe-lab-sony-pmca/issues/130)) |
| **A7S** | ILCE-7S | ✅ |  |
| **NEX-6** | NEX-6 | ✅ |  |
| A68 | ILCA-68 | ❔ | not in the installer's device table, so even the install is untested |
| A77 II | ILCA-77M2 | ❌ | one owner (firmware 2.00) found no `MENU → Application`, and the installer refused the camera with `This device does not support apps` ([#114](https://github.com/voxivoid/recipe-lab-sony-pmca/issues/114)) |
| A99 II | ILCA-99M2 | ❔ |  |
| **RX100 IV** | DSC-RX100M4 | ✅ | the zoom rocker does not zoom inside the app, only the lens ring does ([#123](https://github.com/voxivoid/recipe-lab-sony-pmca/issues/123)) |
| RX10 II | DSC-RX10M2 | ❔ |  |
| **RX10 III** | DSC-RX10M3 | ✅ |  |
| HX400 / HX400V | DSC-HX400 | ❔ | compact; no control wheel of the kind the app is driven with |
| **WX500** | DSC-WX500 | ✅ | the rear wheel scrolls the recipes; playback or power off closes the app |

Two more are unclear: the **RX100 II** and the original **RX10** had Sony's app store, but are missing from the
installer's device table, so even the install is untested.

App-capable but pointless: the QX lens cameras (ILCE-QX1, DSC-QX10/QX30/QX100), with no screen or wheel to drive the
app, and the Handycams and action cams, with no Creative Style to write.

### Cameras that cannot run camera apps

Sony's last app-capable bodies are the ones above, from late 2016 — the A6500 and the A99 II. Everything since has
signed firmware and no `MENU → Application`, so nothing can be installed on it: not this app, not Sony's own store,
which closed in 2021.

| | |
|---|---|
| **E-mount, APS-C** | A6100, A6400, A6600, A6700, ZV-E10, ZV-E10 II, FX30 |
| **E-mount, full frame** | A7 III, A7 IV, A7R III, A7R IV / IVA, A7R V, A7S III, A7C, A7C II, A7CR, A9, A9 II, A9 III, A1, A1 II, ZV-E1, FX3 |
| **Cyber-shot** | RX100 VA, RX100 VI, RX100 VII, RX10 IV, RX0, RX0 II, HX99, ZV-1, ZV-1F, ZV-1 II |

…and everything released since, as well as bodies from before Sony's app store, such as the HX50 / HX50V
([#115](https://github.com/voxivoid/recipe-lab-sony-pmca/issues/115)) and the NEX-5N ([#136](https://github.com/voxivoid/recipe-lab-sony-pmca/issues/136)). The menu is the test: no `MENU → Application`
on your camera, no app — so reports of Recipe Lab running on an A6400 or similar are mistaken.

## Installing

Takes about ten minutes, once. You need the camera, its USB cable, a memory card and a computer (Windows, Mac or
Linux).

Rather watch it done? [u/wemax141](https://www.reddit.com/user/wemax141/) made a video walkthrough. It shows the older
installer, *Sony-PMCA-RE*, so follow the steps below for the computer side; the camera side is much the same.

<p align="center">
  <a href="https://www.youtube.com/watch?v=-FpsmLYZcF8"><img src="https://img.youtube.com/vi/-FpsmLYZcF8/hqdefault.jpg"
    alt="How to Install Recipe Lab on a Sony A6000 (or Any Compatible Camera)"></a>
</p>

**1. Get the installer tool.** It is called
[*PMCA-RE RELOADED*](https://github.com/masterflai/pmca-re-reloaded), made by masterflai. It puts apps on Sony cameras
the same way Sony's own app store did before it closed. Download it from its
[latest release](https://github.com/masterflai/pmca-re-reloaded/releases/latest):

- *Windows:* the file ending in `x64-setup.exe`. To run it without installing, take
  `pmca-gui-portable-x86_64-windows.zip`, unzip all of it and open `pmca-gui.exe`.
- *macOS:* the file ending in `universal.dmg`. Close anything that holds USB devices — Photos, Dropbox, Google Drive —
  or it takes the camera first.
- *Linux:* the `.AppImage` (make it executable, then run it) or the `.deb`. If it cannot open the camera, run
  [`linux-prepare.sh`](https://github.com/masterflai/pmca-re-reloaded/blob/main/scripts/linux-prepare.sh) from the same
  project once and reconnect.

**2. Add the key material.** The installer needs keys that do not come with it. You do this once.

1. Open PMCA-RE RELOADED. On **Overview**, scroll down to **Key material needed**.
2. Paste these two addresses into **Source address (one per line)**:

   ```
   https://github.com/ma1co/Sony-PMCA-RE
   https://github.com/ma1co/fwtool.py
   ```

3. Press **Import**. The two rows that say *app installation* must change from *missing* to *present*. Recipe Lab does
   not need the others to install.

<p align="center">
  <img src="docs/install/key-material.png" width="720"
    alt="PMCA-RE RELOADED, Overview page: the Key material needed panel, with an arrow pointing at the Source address box where the two links go, above the Import button">
</p>

**3. Download the app:** [`RecipeLab.apk`](https://github.com/voxivoid/recipe-lab-sony-pmca/releases/latest/download/RecipeLab.apk)
— that link always serves the newest release, so it is the one to use. The
[releases page](https://github.com/voxivoid/recipe-lab-sony-pmca/releases) has older versions and the
version-stamped copies.

**4. Prepare the camera.** Battery charged, memory card inside. With the cable still out, go to
`Setup (toolbox icon) → USB Connection` in the camera menu and choose **Auto** (on a Mac: **MTP**). Leave the camera
on and plug it into the computer.

**5. Install from the APK.**

1. In PMCA-RE RELOADED open **Applications → App from file**.
2. Press **Browse…** and choose `RecipeLab.apk`, or drop the file on the page.
3. Press **Install .apk file…** and confirm.

The camera will flicker, go black and switch modes a couple of times on its own. That is normal — do not press
anything. After about a minute the computer says `Task completed successfully.` **Go by the computer.** The camera
is usually left on its own `Application Download / Connecting via USB...` screen, which looks stuck and is not.

**6. Unplug, then turn the camera off and on.** The app now lives under
`MENU → Application → Application List → Recipe Lab`.

## How to use

Open **Recipe Lab** from the Application List. The live view shows the look. The panel at the bottom names the recipe.

**The basics**

- Turn the **wheel** to change recipe. The live view updates at once.
- Press **centre** to pick it. The camera keeps it — every mode, even with the app closed.
- Press **MENU** to leave.

**Keys**

| key | does |
|---|---|
| **wheel**, **left / right**, **top dial** | next recipe on the name line · next tab on the tabs |
| **up / down** | move between name, edit buttons and tabs · into a tab, through its settings and back out |
| **centre** | pick the recipe · go into a tab and back out · press a button |
| **hold centre** | favorite on / off |
| **TRASH** | panel: full → no keys → label → hidden, kept for the next time you open the app |
| **hold TRASH** | back to the factory look (asks first) |
| **MENU** | back out of a tab · leave the app · close a list |
| **hold MENU** | app menu · in the brand list, a custom recipe's options |
| **Fn** | brand list *(if your camera has Fn — everything works without it)* |
| **shutter** | take a photo |

**Badges**

| badge | means |
|---|---|
| **ACTIVE** | the camera has this look |
| **PREVIEW** | only a preview. **centre** picks it |
| **EDITED** | you changed values — still shown after reopening the app, once applied |

**Change a value**

Go **down** from the recipe's name to the tabs. They have the names and the order of the recipe editor in
[Recipe Lab Studio](https://recipelab.io/studio), and a dot on each one that holds a setting off the camera's default:

| tab | holds |
|---|---|
| **Style** | a Creative Style or a Picture Effect; saturation, contrast, sharpness |
| **Light** | exposure, DRO; blacks, shadows, midtones, highlights, whites |
| **Color** | white balance, colour temperature, A/B, G/M |
| **Grading**, **Mixer** | see [Colour mixer and grading](#colour-mixer-and-grading) |
| **LUT** | how strong the recipe's LUT is — only for a recipe that brings one |
| **Profile** | see [Picture profiles](#picture-profiles) |
| **Quality** | RAW and JPEG — the camera's, not part of a recipe |

| key | on the tabs | on a value |
|---|---|---|
| **left / right**, **wheel**, **top dial** | next tab | change it |
| **up / down** | up: to the values · down: to the edit buttons, or the recipe name | next value |
| **centre** | to the values | back |
| **TRASH** | hide the panel | back to its default |
| **MENU** | leave the app | back |
| **shutter** | take a photo | take a photo |

- It is only a preview until you choose.
- With changes made, buttons appear under the recipe's name, over the tabs — go to them with **down** from the name: **Apply**, **Save as new**, **Discard** — and **Save** on your own recipes.
- See [Custom recipes](#custom-recipes).

**Brand list** — **Fn**, or **hold MENU → Browse recipes**

- Left column: **All**, **Favorites**, **Custom**, then the brands. Right column: their recipes.
- **left / right** switches column. **centre** picks.
- The **wheel** then loops only through the list you picked from — your favorites, one brand — even after a restart.
  Pick from **All** to loop through every recipe again.

**Favorites**

- **Hold centre** on a recipe. A star appears.
- They wait under **Favorites**, in the order you marked them.

**Menu** — **hold MENU**

- **Browse recipes** · **New recipe** · **Transfer to phone** · **Sync recipes** · **Panel visibility** · **Language** · **Reset settings** ·
  **Save a bug report** · **About** · **Developer**.
- **New recipe** saves the camera's current settings as a [custom recipe](#custom-recipes).
- **Transfer to phone** sends your photos and videos to the phone over Wi-Fi — see [Transfer to phone](#transfer-to-phone).
- **Sync recipes** opens the same Wi-Fi link for custom recipes: [Recipe Lab Studio](https://recipelab.io/studio) copies the ones the phone lacks
  and sends the ones the card lacks. Leave the page with MENU and they are under Custom.
- **Language** opens a page of them: *Auto*, English, 简体中文, 繁體中文, 日本語, 한국어, Tiếng Việt, Deutsch, Español, Français,
  Bahasa Indonesia, Italiano, Bahasa Melayu, Nederlands, Polski, Português, ไทย, Türkçe.

## Colour mixer and grading

**The mixer works on** the A6000 (firmware 3.21), and in owners' tests on the A6300 (2.01), A6500 (1.06) and A7 II (4.01).
The new pages, grading and LUTs have not been tried on a camera yet.

They are tabs of a recipe's settings — see [How to use](#how-to-use). Both have a line of colours or ranges between the
tabs and the values:

- **Mixer**: hue, saturation and luminance of eight colours.
- **Grading**: a tint and a brightness for the shadows, midtones, highlights or the whole picture. *Blending*, the last one,
  sets how they meet.
- The tone points (blacks, shadows, midtones, highlights, whites) work the same way and are on **Light**.

| key | does |
|---|---|
| **centre** | from the tab to its colours, from a colour to its values, and back to the colours |
| **left / right** | on a colour: the next one. On a value: change it |
| **down / up** | into the tab, through it, and back out |
| **wheel**, **top dial** | on a colour or a value: change the value |
| **TRASH** | on a value: back to its default |
| **MENU** | back one step |

A recipe from Recipe Lab Studio can bring a LUT. The **LUT** tab then shows its name, and how strong it is.

## Picture profiles

**Tried on these**, each on the firmware named: A6000 (3.21), A5000 (1.10), A5100 (3.10), A6300 (2.01), A7 (3.20) and
A7R II (4.01). **Partly tried:** NEX-5R (1.03), where one owner's photos came out in the profile. Live view shows its
tones while the app is open, and the camera's normal look after you leave it. **Switched on but not tried yet:** A6500 (1.06), A7R (3.20), A7S (3.20), A7 II (4.01), A7S II (3.01),
RX100 III, IV and V (2.00) and HX60 / HX60V (2.10). On older firmware the app names the version to install, and other
cameras say the profile does not work there yet. If it does not work on yours, hold **MENU → Save a bug report** and
attach `RECIPLAB/REPORT.TXT` to a
[compatibility report](https://github.com/voxivoid/recipe-lab-sony-pmca/issues/new?template=compatibility_report.yml).

The **Pic Profiles** group holds twelve picture profiles: *S-Log2* (S-Gamut), *S-Log3 Cine* (S-Gamut3.Cine), *S-Log3*
(S-Gamut3), *ITU709* and *HLG* (BT.2020), then Sony's own *Movie*, *Still*, *Cine1*–*Cine4* and *ITU709(800%)* curves
with the camera's colour (ITU709 Matrix).
They are recipes like the others: pick one, edit it, save it as your own.

Any recipe can carry a profile: **Gamma**, on the **Profile** tab, turns one on, and the settings under it shape it the way
a Sony Picture Profile menu does:

| setting | what it changes |
|---|---|
| **Gamma** | the tone curve: *off*, S-Log2, S-Log3, ITU709, HLG, or Sony's Movie, Still, Cine1–4 and ITU709(800%). Changing it sets the colour mode to match: S-Gamut3 for S-Log2, S-Gamut3.Cine for S-Log3, BT.2020 for HLG, ITU709 Matrix for the rest |
| **Colour mode** | the gamut: *ITU709 Matrix* keeps the camera's own BT.709 colour; S-Gamut3, S-Gamut3.Cine, BT.2020 |
| **Black level** | -15 .. +15 |
| **Black gamma**, **Range** | lifts (+) or sinks (−) the shadows, over a narrow, middle or wide range |
| **Knee**, **Knee slope** | a highlight roll-off from 75 to 105%, and how steep it is |
| **Colour saturation** | -32 (black and white) .. +32 |
| **Colour phase** | turns every hue a little, -7 .. +7 |
| **S-curve** | contrast around middle grey, -7 .. +7 |

The profile covers live view, photos and video, and shows as you change them (on the NEX-5R, live view shows the tones only, and only in the app; video there is not checked). It lives in the camera's memory
only, so the app puts it back by itself at every power-on, without being opened: for up to a minute after switching
on, live view can show the normal look before the profile returns. It shapes the JPEG and video, never the RAW. DRO and the style's own contrast reshape the
picture too, so the built-in profiles turn DRO off. A recipe with a profile can be shared like any other. A
Recipe Lab Studio or app version from before profiles skips its file rather than read half of it.

## Custom recipes

Keep your own looks next to the built-in ones. They live on the **memory card**, under **Custom** in the brand list.

### Making one

- **From a recipe:** change its settings, then press **Save as new** in the buttons under the recipe's name.
- **From the camera:** **hold MENU → New recipe** saves the camera's current settings.
- A keyboard opens to name it. Just type — it replaces *Untitled*. **OK** saves.

### The edit buttons

Change any setting and buttons appear under the recipe's name, over the tabs. Press **up** from the tabs to reach them.

| button | does |
|---|---|
| **Save** | keeps the changes, and stores them *(your own recipes only)* |
| **Apply** | stores the changes in the camera, without saving |
| **Save as new** | saves the changes as a new recipe, and stores it |
| **Discard** | back to the recipe's own values (asks first) |

Leaving a changed recipe asks first: **Discard** or **Cancel**.

### Rename, delete, favorite

- In the brand list, **hold MENU** on a custom recipe → **Rename** or **Delete**.
- **Hold centre** → favorite, as on any recipe.

### Sharing

- **Share:** in the brand list, **hold MENU** on a custom recipe → **Share**. Pick a shape (4:5, 1:1, 9:16), then
  **Save image** (a picture with its name and a QR code, in playback like a photo) or **Show QR code** (on the
  screen, for someone next to you). A phone with [Recipe Lab Studio](https://recipelab.io/studio) adds the recipe by
  scanning the code; anywhere else the link shows the recipe on recipelab.io.
- **Links:** each recipe's link is in `RECIPES/LINKS.TXT` on the card, to copy into a chat or a post. In a QR code or a
  link a recipe's LUT is rounded a little, too little to see; **Sync recipes** sends it exact.
- **Add a shared recipe:** **hold MENU** → **Read Recipe QR Code**, then press the shutter with the code in the frame.
  The photo it takes is deleted once the code is read.
- Each recipe is a small YAML file in `RECIPES` on the card — e.g. `RECIPES/GOLDENHO.YML` — and a copy of it is kept in
  the camera. Formatting the card or deleting a file on a computer does not lose it: the app puts it back on the card
  the next time it opens. Only **Delete** in the app removes a recipe.
- **Export:** connect the camera as *Mass Storage*. Copy the files out.
- **Import:** copy a file into `RECIPES`. Keep its name short: up to 8 letters, then `.YML`. Reopen the app.
- Edit them in any text editor, and save the result under a new name (a new `name:` line and a new file name): a
  recipe the camera already has keeps the camera's version, and the card's file is put back the next time the app opens.
  Each line lists its allowed values:

```yaml
name: "Golden Hour"
style: portrait              # standard vivid neutral portrait …
saturation: -1               # -3 .. +3
white-balance: 5600K         # auto, keep, or 2500K .. 9900K
exposure: +0.7               # -5.0 .. +5.0 in thirds
```

- A file with a bad value is skipped. The app says which and why.
- **Formatting the card deletes them.** Back up `RECIPES` first.

Full file format: [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md#custom-recipes).

## Transfer to phone

Send RAWs, JPEGs and videos from the memory card to your phone over Wi-Fi. No cable, no computer, no router: the camera
makes its own Wi-Fi network.

You need **[Recipe Lab Studio](https://recipelab.io/studio)** on the phone: it lists the photos and videos by their previews and
pulls the ones you want, then develops them with your Recipe Lab looks, film grain and mist. It also sees your custom
recipes in `RECIPES`, and sends its own back: see **Sync recipes** in the [menu](#how-to-use).

1. **Hold MENU → Transfer to phone.** The camera starts its Wi-Fi; after a few seconds the page says **Ready** and
   shows the network's name and password in large type.
2. On the phone, join that Wi-Fi network with that password.
3. In Recipe Lab Studio: **Import → From camera (Wi-Fi) → Already on the camera's Wi-Fi**.
4. Leave the camera on that page while the phone imports. It will not switch itself off.

**MENU** stops it: the transfer ends, the camera's Wi-Fi goes off, auto power-off comes back. Leaving the app any
other way stops it too.

- **Speed:** about **1 MB/s** — roughly 25 s for a 24 MP RAW. Previews are small, so browsing is quick. Pull the full
  RAWs only for the photos you keep.
- **Videos:** XAVC S, MP4 and AVCHD clips. AVCHD clips have no preview from the camera. They are big: about **6 minutes per minute** of
  50 Mbps footage.
- **If it says Error**, the line under the card says why. Check Airplane Mode is off, press MENU and open Transfer to
  phone again.
- **Nothing is changed on the card.** The phone can only read.

## What it changes

Only camera settings you could set by hand: Creative Style and its saturation, contrast and sharpness sliders, white
balance and its fine-tune, exposure compensation, DRO, Picture Effect. No firmware is touched, nothing is unlocked.

The one exception is a recipe with a [picture profile](#picture-profiles). It writes the image processor's tone curve
and colour matrix in memory, and it stops the camera's own code from overwriting them (two instructions, changed in
memory only). Nothing goes to flash: switch the camera off, or pick a recipe without a profile, and it is stock again.
It checks the camera's model, firmware and code first, and does nothing on a camera it does not know.

**Picture Effect recipes** (marked **JPEG only**) behave like the menu item does: the camera ignores Creative Style while one
is on, and it only works with **Quality = JPEG** — set to RAW or RAW+JPEG, the camera drops the effect silently.

**Quality** therefore follows you rather than being dictated by a recipe. The Factory recipe starts as whatever the
camera is set to, and every Creative Style recipe uses that. Change it any time on the **Quality** tab. It offers
RAW+JPG and the JPEG settings, not RAW alone: with no JPEG there is nothing for the look to be applied to. A camera left
on RAW alone is moved to RAW+JPG when you store, after the app asks. Only when a recipe needs JPEG and you are on RAW
or RAW+JPG does the app ask:

```
Quality: RAW+JPG → JPG Fine — JPEG is needed to apply this recipe
```

*Cancel* changes nothing.

## Uninstalling

**Is it permanent?** The look stays until you change it — on purpose, that is what makes it work in every mode
without the app. It is not permanent in the sense of damage. Undo it any time, three ways:

- In the app: pick **Factory** (first in Sony), or **hold TRASH** / **hold MENU → Reset settings** and confirm.
- In the menus: set Creative Style back to *Standard* 0 / 0 / 0 and White Balance to *Auto*.
- Or use the camera's own `Setup → Setting Reset → Camera Settings Reset`.

**Removing the app.** `MENU → Application → Application Management → Manage and Remove → Recipe Lab`. This does
**not** put the colour settings back, so undo the look first and remove the app after.

**Worth knowing:**

- The preview inside the app is temporary; closing the app removes it. Only what you *picked* stays.
- Your custom recipes are kept in the camera and on the memory card, in `RECIPES`. Formatting the card does not lose them
  (the app puts them back); removing the app leaves the card's, and a reinstall reads them back in.
- Built on the A6000 with firmware 3.21. Several other bodies have been reported working — see
  [Compatibility](#compatibility) — but on anything still marked ❔ there, compare what the tabs show with your menus
  before picking a recipe.

## Troubleshooting

The common questions — RAW files, damage, LUTs, newer bodies — are in the **[FAQ](docs/FAQ.md)**.

| what you see | what to do |
|---|---|
| `The key material this operation needs is not set up` | Do step 2 of [Installing](#installing): paste both addresses on the **Overview** page and press **Import** |
| `No camera found` | USB Connection must be *Auto* (on a Mac: *MTP*); card inserted; camera on; try another port, or another cable (some only charge) |
| Stuck at `Waiting for the camera to reconnect in app-install mode…` | Unplug, turn the camera off and on, reconnect, install again |
| `Not written — the camera holds these settings read-only` or `WRITE FAILED` | The camera refused the recipe. Install [OpenMemories-Tweak](https://github.com/ma1co/OpenMemories-Tweak), open **Protection**, tick *Unlock protected settings* until it reads *Protection disabled*, then pick the recipe again |
| Look not applied after picking a recipe | Turn the camera off and on |
| Look gone after a power cycle, or the recipe will not store, with the mode dial on **MR** / **1** / **2** | Memory Recall loads the settings registered to that position at power-on, over whatever the app stored. Turn the dial to P, A, S or M, store the recipe again, and register it to the MR slot from the camera's menu if you want it there ([#59](https://github.com/voxivoid/recipe-lab-sony-pmca/issues/59)) |
| Look right in the app, gone once you leave it, or no look at all | If your camera has a **Picture Profile** menu (the A6000 does not), it must be *Off*: while a Picture Profile runs, the camera ignores Creative Style and its sliders. The app asks to turn it off each time it opens with one on ([#90](https://github.com/voxivoid/recipe-lab-sony-pmca/issues/90)); choose **Turn off**, or set `MENU → Picture Profile` to *Off* yourself, and pick the recipe again. Older recipes that used the colour matrix could switch PP3 on themselves on these bodies ([#38](https://github.com/voxivoid/recipe-lab-sony-pmca/issues/38)); picking any recipe now switches it off |
| `no live preview: ...` in the panel | Something else is holding the camera; close and reopen the app |
| Anything else, or to report a bug | In the app, **hold MENU → Save a bug report**. Connect the camera to a computer (or put the card in a reader) and attach `RECIPLAB/REPORT.TXT` to a [bug report](https://github.com/voxivoid/recipe-lab-sony-pmca/issues/new?template=bug_report.yml) or [compatibility report](https://github.com/voxivoid/recipe-lab-sony-pmca/issues/new?template=compatibility_report.yml). That one file holds everything we need. Step by step: [FAQ](docs/FAQ.md#something-went-wrong) |
| Text shows `Â·` | Old build; install the APK from the [latest release](https://github.com/voxivoid/recipe-lab-sony-pmca/releases/latest) |

## For developers

The reverse-engineering notes — source layout, the settings-store ID map, the exit rule, live-preview
parameters, key scan codes and how to build — live in **[docs/DEVELOPMENT.md](docs/DEVELOPMENT.md)**.

To contribute, read **[docs/CONTRIBUTING.md](docs/CONTRIBUTING.md)** first: branch naming, commit format and the
release flow are all enforced by CI.

## Credits

**Author:** [André Domingues (voxivoid)](https://github.com/voxivoid) — reverse engineering of the A6000 settings
store (backup IDs, PP flag behaviour, colour-matrix measurement), the app, the recipes, the icon.

**Huge thanks to [ma1co](https://github.com/ma1co).** None of this would exist without his years of work reverse
engineering Sony's PlayMemories camera platform:

- [Sony-PMCA-RE](https://github.com/ma1co/Sony-PMCA-RE) — the app-install channel, the updater shell used to dump
  this camera's firmware and settings, and `fwtool`.
- [OpenMemories-Platform](https://github.com/ma1co/OpenMemories-Platform) — the backup driver / OSAL bindings this
  app links against (vendored here as a git submodule).
- [OpenMemories-Tweak](https://github.com/ma1co/OpenMemories-Tweak) and
  [OpenMemories-Framework](https://github.com/ma1co/OpenMemories-Framework) — reference for `Backup_read/write`,
  the `ScalarInput` key codes and the `CameraEx` API.
- The earlier nex-hack community research he built on and kept documented.

Thanks also to [masterflai](https://github.com/masterflai) for
[PMCA-RE RELOADED](https://github.com/masterflai/pmca-re-reloaded), the rewrite of Sony-PMCA-RE that the install guide
uses.

ma1co figured out how these cameras work, documented it openly and licensed it permissively — this project just stands
on that.

**Thanks to [ivica00](https://github.com/ivica00)** and [bionz-x-research](https://github.com/ivica00/bionz-x-research)
(MIT, © 2026 ivica00). The picture-profile work (`jni/rlisp/`, `IspProfiles.java`, [docs/PICTURE-PROFILES.md](docs/PICTURE-PROFILES.md))
follows the approach published there for newer BIONZ X bodies (`mods/arri_isp`): a RAM-only, freestanding helper that
writes the ISP's gamma table and colour matrix straight through `/dev/mem`. The curves and gamuts come from their
published specifications. The A6000 register map, addresses, helper code and safety checks here were re-derived and
tested on an A6000 (see [a6000-qemu](https://github.com/voxivoid/a6000-qemu)), but the idea and the method come from
that work.

**Thanks also to [Veres Deni Alex](https://www.veresdenialex.com/).** His Sony film-simulation recipes and the side-by-side
reference frames on his site were the inspiration and the benchmark for many of the looks here (Kodak, Fuji, Cinestill,
Ilford, Cinema…). The values in this app are re-derived for what the A6000 can store and are not his recipes.

License: [GPL-3.0](LICENSE), © 2026 André Domingues. Releases up to and including v1.7.0 were published under MIT.
OpenMemories-Platform: MIT, © 2017 ma1co.
[bionz-x-research](https://github.com/ivica00/bionz-x-research) (approach for the picture profiles): MIT, © 2026 ivica00.
[QR Code generator](https://www.nayuki.io/page/qr-code-generator-library) (`src/io/nayuki/qrcodegen`): MIT, © Project Nayuki.
[ZXing](https://github.com/zxing/zxing) 3.3.3, the QR code reader subset (`src/com/google/zxing`): Apache-2.0, © ZXing authors
(patched where the camera's Java lacks a call, marked "Recipe Lab:" in the source).
Inter, Archivo and Space Mono, cut for the recipe card (`assets/fonts/Card*.ttf`): SIL OFL 1.1, © their project authors.

Additional term under GPL-3.0 section 7(b): any copy or modified version must preserve the attribution
"Based on Recipe Lab by André Domingues" in its source notices and, where it has an interactive user interface, in
the Appropriate Legal Notices it displays.
