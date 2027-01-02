# Testing the mixer before its release

Temporary: goes with the tools it uses ([RELEASING.md](RELEASING.md#before-the-mixer-release)). Three parts, about an hour:
the camera by itself, the phone by itself with this computer as its camera, then the two together.

## 1. Camera: the self test

**Set up**

1. Install the test APK. Camera on, USB Connection on Mass Storage: `~/code/pmca-scripts/install-to-camera.sh <apk>`.
2. Show the chart (`python3 tools/lut-chart.py chart chart.png`) full screen on a monitor, in a dark room. No night light, no
   HDR, no reflections, and no screen saver.
3. Camera on a tripod or a table, the whole chart in the frame, its four white squares included, a little out of focus (or the
   screen's pixels show). Manual focus.
4. Mode M, fixed ISO, single shooting, no self-timer, Picture Profile off. 1/30 s or slower, so the screen's refresh does not
   band. Expose so the white squares are just not clipped. Battery charged, a card with space for 8 photos.

**Run**: hold MENU, Developer tools, Self test, Everything. Keep off the keys. MENU stops it.

1. It walks the tabs, discards, saves a recipe, stores five looks and takes five photos.
2. It asks: camera off, 10 seconds, on, open Recipe Lab. It takes a photo by itself.
3. It asks: camera off, **battery out** 10 seconds, back in, on. Frame the chart as before, open Recipe Lab.
4. It takes two more photos, with a reset between them, puts your settings back and says how many checks passed.

Leaving the app or a crash in the middle: open Recipe Lab again, it puts your settings back.

**The short one**, about 3 minutes, any subject with colour: pick **Photo names** instead. Three photos and one battery pull; it
checks that `PROFILES.TXT` says the right 3D LUT look before each (what Studio names a photo by), at power-on too, and that
the app can read the camera's saved table. It leaves the recipe "Photo test" on the card: sync it, import the three photos,
and Studio names the first two "Photo test" and not the third. Then delete the recipe.

**Judge**: card in the computer (or USB, Mass Storage), then `python3 tools/selftest-check.py <card>`. It needs Pillow. If anything
failed, keep `RECIPLAB/SELFTEST.TXT`, `RECIPLAB/LOGS/LOG.TXT` and the photos.

**Pass**: "Everything passed". What it cannot see, so look yourself:

- [ ] Live view shows the mixer, grading and LUT while you change them, without a stutter that bothers.
- [ ] The tabs read well: nothing cut off, the orange dots and sliders are right, the wheel works on them.
- [ ] Your own recipe is back, highlighted as before the test.
- [ ] A short video has the look. Playback works after it.
- [ ] With a look applied, a photo taken without opening the app has it.

## 2. Phone: this computer as the camera

In the Studio repo. Phone unlocked, USB debugging on, cable in; accept the question on its screen. Only the beta app is touched.

1. `tools/phone-test.py card`, then `tools/phone-test.py serve` in its own terminal.
2. `tools/phone-test.py install`, then `tools/phone-test.py run`: start, two recipe links, recipe sync both ways, crashes.
3. By hand, or with `tap`, `texts` and `shot`: Import, Wi-Fi, address `127.0.0.1:18080`, import `DSC00001.ARW` and a JPEG, open one.
   - [ ] The camera recipe's mixer, grading and LUT show on the photo and can be edited.
   - [ ] Export gives the same picture.
   - [ ] An imported MP4 from the camera plays with a look, and exports.
4. Delete the test's recipes in the app: "Mixer max", "LUT zeros", "Card LUT", "Card LOG".

## 3. Both together

- [ ] Camera: Sync recipes. Phone: on its Wi-Fi, sync. A recipe with a mixer, one with grading and one with a LUT, each way.
- [ ] Camera: Transfer to phone. Import a photo taken with the mixer: Studio recognises the recipe.
- [ ] Camera: share a recipe with a LUT as a QR code, read it with the phone. The site opens until its update is out: that is
      expected without the app, the app itself has to add it.
- [ ] Phone: show a recipe with a LUT as a QR code, read it with the camera (Read Recipe QR Code).
- [ ] The store's Studio (1.26.0) against this camera app says to update, and does not hang.
- [ ] iPhone, TestFlight build only: the same sync and QR.
