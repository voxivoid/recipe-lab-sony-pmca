Fixed
- NEX-5T: contrast, saturation and sharpness from a recipe did not reach the camera, which kept its own My Style values. The app now stores them in the style the recipe picks, and shows that style's values when it opens. Not tried on a NEX-5T yet.
- NEX-5R: the camera restarted a few seconds after opening the app, or when saving a custom recipe, from version 1.8.0. Tried on a NEX-5R on its latest firmware, where the app now stays open. On an older firmware it still restarted: update the camera's firmware first.
- If the camera still restarts while the app saves a file to the memory card, after the second time the app stops creating files on that card and says so. Your custom recipes are then kept in the camera. Delete the RECIPLAB/NOFILES folder on a computer to let the app try again.

Please try
- NEX-5T: store a recipe, leave the app and check My Style shows the recipe's contrast, saturation and sharpness, before and after turning the camera off and on.
- NEX-5R and other older cameras that restarted when opening Recipe Lab: open the app, save a custom recipe, then power the camera off and on. Report on GitHub whether it stayed open and the recipe is still there.
