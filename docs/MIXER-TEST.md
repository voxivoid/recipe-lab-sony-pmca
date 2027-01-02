# Testing the mixer on a camera

What a build and the unit tests cannot prove: that a body keeps and shows the mixer, grading and LUT. Run it on a body nobody
has confirmed, and on any body after a change to the keys, the settings store, the 3D LUT or `PROFILES.TXT`.

Which tool (hold MENU, Developer tools, or the app menu for the report):

| The body | Run | It gives |
|---|---|---|
| mixer or picture profile not confirmed | **Colour mixer test**, about 3 minutes, one battery pull | both in one report: the profile in live view and in a photo, the 3D LUT's trigger, whether the mix stays; `RECIPLAB/REPORT.TXT` and the 2 or 3 photos it took |
| anything went wrong | **Save a bug report** | model, firmware, what the image processor holds; `RECIPLAB/REPORT.TXT` |
| mixer on, not confirmed | **Self test, Photo names**, about 3 minutes, one battery pull | whether the look is stored, kept and logged; `RECIPLAB/SELFTEST.TXT` |
| mixer on, colours to be judged | **Self test, Everything**, 8 photos of the chart, two power cycles | the same, every tab walked, and the colours ([below](#everything)) |
| colours off everywhere | **Colour chart shots** | the body's own [colour model](A6000_3D_LUT.md#the-colour-model); `RECIPLAB/CHART.TXT` |

Proved so far: the A6000 3.21 passed both self tests and the Colour mixer test with its picture profile part (2027-01-02). The A6300, A6500 and A7 II passed the Colour mixer test only.

MENU stops a self test. Leaving the app or a crash in the middle: open Recipe Lab again, it puts your settings back. On a body
without the mixer the looks' checks fail with the helper's reason, and the rest is still tested.

**When it asks for the battery**: switch the camera off first and wait 10 seconds. The camera saves its settings and its colour table as it
switches off; a battery pulled before that loses them, and the test does that part once more.

## Photo names

Any subject with colour, single shooting. Three photos; it checks that `PROFILES.TXT` says the right look before each (what
Studio names a photo by), at power-on too, and that the app can read the camera's saved table. It leaves the recipe "Photo test"
on the card: sync it, import the photos, and Studio names those with the look "Photo test" and the last one not. Then delete
the recipe.

## Everything

**Set up**

1. Show the chart (`python3 tools/lut-chart.py chart chart.png`) full screen on a monitor, in a dark room. No night light, no
   HDR, no reflections, and no screen saver.
2. Camera on a tripod or a table, the whole chart in the frame, its four white squares included, a little out of focus (or the
   screen's pixels show). Manual focus.
3. Mode M, fixed ISO, single shooting, no self-timer, Picture Profile off, Color Space sRGB. 1/30 s or slower, so the screen's
   refresh does not band. Expose so the white squares are just not clipped. Battery charged, a card with space for 8 photos.

**Run** it and keep off the keys:

1. It walks the tabs, discards, saves a recipe, stores five looks and takes five photos.
2. It asks: camera off, 10 seconds, on, open Recipe Lab. It takes a photo by itself.
3. It asks: camera off, **battery out** 10 seconds, back in, on. Frame the chart as before, open Recipe Lab.
4. It takes two more photos, with a reset between them, puts your settings back and says how many checks passed.

**Judge**: card in the computer (or USB, Mass Storage), then `python3 tools/selftest-check.py <card>`. It needs Pillow. If anything
failed, keep `RECIPLAB/SELFTEST.TXT`, `RECIPLAB/LOGS/LOG.TXT` and the photos.

**What it cannot see**, so look yourself:

- [ ] Live view shows the mixer, grading and LUT while you change them, without a stutter that bothers.
- [ ] The tabs read well: nothing cut off, the orange dots and sliders are right, the wheel works on them.
- [ ] A short video has the look. Playback works after it.
- [ ] With a look applied, a photo taken without opening the app has it.

## With Recipe Lab Studio

Without a camera: Studio's `tools/phone-test.py` tests its beta app over USB, with this computer as the camera
(`tools/transfer-host-server.sh <folder laid out like a card>`; a copy of a real card works too).

With one:

- [ ] Sync recipes: a recipe with a mixer, one with grading and one with a LUT, each way.
- [ ] Transfer to phone: import a photo taken with a look, and Studio names its recipe.
- [ ] A recipe with a LUT as a QR code: camera to phone, and phone to camera (Read Recipe QR Code).
