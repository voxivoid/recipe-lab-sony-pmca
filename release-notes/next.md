New
- A6000 (firmware 3.21), A6300 (firmware 2.01), A6500 (firmware 1.06) and A7 II (firmware 4.01): a colour mixer. Press the centre button on the new MIXER chip, near the end of the strip, and a page opens under live view. Left and right pick a colour, and the centre button or up goes to its hue, saturation and luminance. There, left and right or the wheel change the value, and the centre button goes back to the colours. The last tab, Tone, sets blacks, shadows, midtones, highlights and whites. Trash puts a value back, MENU closes the page, and the shutter still takes photos.
- The same cameras: colour grading. The new GRADE chip opens a page like the mixer's, with a tint and a brightness for the shadows, midtones, highlights or the whole picture. Not tried on a camera yet.
- The same cameras: recipes from Recipe Lab Studio can bring a LUT. A LUT chip shows its name, and you set its strength there. Not tried on a camera yet.
- What was tried: mixer colours work on the A6000, and owners' tests on the A6300, A6500 and A7 II showed the mixer changing live view and staying after the battery came out. Those tests covered the mixer only, and the new pages have not been tried on any camera yet.
- Mixer, grading and LUT are kept in custom recipes. These recipes need the latest Recipe Lab Studio to sync. Reset always puts the camera's own colours back.
- Recipes with a mixer or grading can be shared like any other, as a QR code, a picture or a link. A recipe with a LUT is too big for a QR code: copy its link from RECIPES/LINKS.TXT on the card, or use Sync recipes. Whoever opens one needs the latest version of the camera app or Recipe Lab Studio; an older one asks to be updated. Not tried on a camera yet.
- Update Recipe Lab Studio on your phone too: older versions do not connect to this version over Wi-Fi.
- On other cameras, the NEX-5R, 5T and 6 and the RX100 III, IV and V included, none of this shows yet. A new Colour mixer test (hold MENU, Developer tools) finds out how your camera can take it, by asking you a few questions while it changes the blue in live view. On the NEX-5R and 6 (firmware 1.03) and the NEX-5T (firmware 1.01) it also tries a picture profile and takes one photo with it. Not tried on a NEX camera yet.

Fixed
- NEX-5R: Save a bug report (hold MENU) no longer restarts the camera. Very likely the same on the NEX-5T and 6. Not tried on a NEX camera yet.
- Reset to factory settings now takes the recipe list back to All, so scrolling no longer jumps back to the folder you were in. Not tried on a camera yet.
- Read Recipe QR Code now adds a recipe that has the same name and settings as one of yours but another picture profile. It used to say you already had it. Not tried on a camera yet.

Please try
- NEX-5R, 5T and 6: hold MENU and pick Save a bug report first. If the camera stays on, attach RECIPLAB/REPORT.TXT to a GitHub issue, then try the Colour mixer test. Update the camera first: it needs firmware 1.03 on the NEX-5R and 6, and 1.01 on the NEX-5T. Attach the new REPORT.TXT and the photo the test took.
- A6000: open MIXER and GRADE, change a few values and check live view and a photo follow. Apply, leave the app and check the colours stay, before and after turning the camera off and on. Then pick a plain recipe and check the camera's own colours come back.
- Share a recipe with a mixer or grading as a QR code and read it with a phone and with another camera.
- A6300 and A6500: the same, and send a report if the colours don't change or don't stay.
- Any camera other than the A6000, A6300, A6500 and A7 II: point it at something blue, hold MENU, open Developer tools and pick Colour mixer test. Answer its questions; it tells you when to take the battery out. At the end it saves RECIPLAB/REPORT.TXT: attach it to a GitHub issue.
