New
- Transfer to phone now lists AVCHD videos too, for Recipe Lab Studio to download and turn into MP4. It needs a Studio version that knows AVCHD: an older one leaves these videos out.
- MP4 videos now have a preview picture on the phone.
- Custom recipes are now kept in the camera too, not only on the memory card. After formatting the card, putting in a new one, or deleting a recipe file on a computer, the app puts your recipes back on the card the next time it opens. Only Delete in the app removes a recipe for good.

Changed
- A recipe file changed on a computer no longer replaces the recipe of the same name: the camera keeps its own version. To bring in an edit, give it a new name.

Fixed
- A5100 on firmware 3.10: picture profiles (S-Log2, S-Log3, HLG, ITU709…) were refused with "not supported yet" on some cameras. Both kinds of A5100 seen so far should now work; the new build has not been tried on a camera yet.
- Recipe Lab Studio could match the wrong picture profile to MP4 videos: the camera app now notes where each video falls.
- Developer > Settings diff reported thousands of false changes on some cameras, such as the NEX-5T.

Please try
- Record an AVCHD and an MP4 video, open Transfer to phone, and import both in Recipe Lab Studio. Report on GitHub if one is missing or has the wrong picture profile.
- Save a custom recipe, format the card in the camera, power the camera off and on, then open the app: your recipes should be back in RECIPES. Report on GitHub if any is missing.
- A5100 owners: store S-Log2, then power the camera off and on. Report on GitHub whether the live view and your video still show the log look.
