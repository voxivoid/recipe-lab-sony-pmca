New
- Recipe settings are now on tabs, with the same names and order as in Recipe Lab Studio: Style, Light, Color, Grading, Mixer, Profile and Quality. Go down from the recipe's name to reach them: left and right pick a tab, and down or the centre button goes into it. There, up and down pick a setting (up past the first one comes back out), left and right or the wheel change it, and the centre button or MENU goes back. Numbers are sliders, an orange dot marks each changed setting and its tab, and trash puts a setting back to its default. Apply, Save as new and Discard appear under the recipe's name, over the tabs. Not tried on a camera yet.
- A6000 (firmware 3.21), A6300 (firmware 2.01), A6500 (firmware 1.06) and A7 II (firmware 4.01): a colour mixer. On the Mixer tab, pick one of eight colours and change its hue, saturation and luminance. The Light tab sets blacks, shadows, midtones, highlights and whites.
- The same cameras: colour grading. The Grading tab gives a tint and a brightness to the shadows, midtones, highlights or the whole picture. Not tried on a camera yet.
- The same cameras: recipes from Recipe Lab Studio can bring a LUT. A LUT tab then shows its name, and you set its strength there. Not tried on a camera yet.
- What was tried: mixer colours work on the A6000, and owners' tests on the A6300, A6500 and A7 II showed the mixer changing live view and staying after the battery came out. Those tests covered the mixer only.
- Mixer, grading and LUT are kept in custom recipes. These recipes need the latest Recipe Lab Studio to sync. Reset always puts the camera's own colours back.
- Recipes with a mixer, grading or a LUT can be shared like any other, as a QR code, a picture or a link. The LUT is rounded a little to fit the code, too little to see; Sync recipes sends it exact. A recipe with a LUT has a denser code: hold the phone close and steady. Whoever opens one needs the latest version of the camera app or Recipe Lab Studio; an older one asks to be updated. Not tried on a camera yet.
- The picture you share of a recipe is simpler: its name, a short line and a bigger QR code, instead of a list of settings. Whoever scans it sees every setting on recipelab.io, or gets the recipe in the app. Not tried on a camera yet.
- The card now keeps which mixer, grading or LUT each photo was taken with, so the latest Recipe Lab Studio can show the right recipe for photos you import from the camera. Only for photos taken from this version on. Not tried on a camera yet.
- Update Recipe Lab Studio on your phone too: older versions do not connect to this version over Wi-Fi.
- On other cameras, the NEX-5R, 5T and 6 and the RX100 III, IV and V included, none of this shows yet. A new Colour mixer test (hold MENU, Developer tools) finds out how your camera can take it, by asking you a few questions while it changes the blue in live view. On the NEX-5R and 6 (firmware 1.03) and the NEX-5T (firmware 1.01) live view cannot show the mixer, so there the test takes three photos instead: a plain one, one with a picture profile and one with paler blues.
- NEX-5R (firmware 1.03): picture profiles now work in photos: one owner's came out in S-Log2 and S-Log3. While the app is open, live view shows the profile's tones too, but not its colours. After you leave the app, live view has its normal look and photos keep the profile. Not checked yet: recorded video, and whether the profile comes back after turning the camera off and on.

- The colour mixer, grading and LUT do not work with the camera's Color Space set to AdobeRGB. The app now says so and asks you to set sRGB. Not tried on a camera yet.

Fixed
- NEX-5R: Save a bug report (hold MENU) no longer restarts the camera. Very likely the same on the NEX-5T and 6, not tried there yet.
- Reset to factory settings now takes the recipe list back to All, so scrolling no longer jumps back to the folder you were in. Not tried on a camera yet.
- Read Recipe QR Code now adds a recipe that has the same name and settings as one of yours but another picture profile. It used to say you already had it. Not tried on a camera yet.

Please try
- NEX-5R, 5T and 6: hold MENU and pick Save a bug report first. If the camera stays on, attach RECIPLAB/REPORT.TXT to a GitHub issue, then try the Colour mixer test. Update the camera first: it needs firmware 1.03 on the NEX-5R and 6, and 1.01 on the NEX-5T. Attach the new REPORT.TXT and the three photos the test took.
- NEX-5R (firmware 1.03): pick S-Log2. Live view in the app should turn flat. Take a photo and a short video: both should look flat and pale, with believable colours. Then turn the camera off and on, wait a minute and take another without opening the app. If it hangs or restarts, take the battery out, open the app and pick a recipe without a profile, then tell us.
- A6000: open the Mixer and Grading tabs, change a few values and check live view and a photo follow. Apply, leave the app and check the colours stay, before and after turning the camera off and on. Then pick a plain recipe and check the camera's own colours come back.
- Share a recipe with a mixer or grading, and one with a LUT, as a QR code and read them with a phone and with another camera.
- A6300 and A6500: the same, and send a report if the colours don't change or don't stay.
- Any camera other than the A6000, A6300, A6500 and A7 II: point it at something blue, hold MENU, open Developer tools and pick Colour mixer test. Answer its questions; it tells you when to take the battery out. At the end it saves RECIPLAB/REPORT.TXT: attach it to a GitHub issue.
