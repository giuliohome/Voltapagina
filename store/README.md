# The Google Play listing

`it-IT/` and `en-US/` have the texts and the images of the listing, with the names
[fastlane](https://docs.fastlane.tools/actions/supply/) uses. `alt.txt` has the alternative text of each image.

The images are drawn by `boards.html`, with the app's fonts and icon, around the real screenshots in `raw/`. If a headline
changes, draw them again:

```powershell
python store\render.py
```

If the app changes, take the screenshots again too, on an emulator with a 1080 × 1636 screen at density 320. A video takes
the place of the camera: here it shows the first pages of *Pinocchio* and *Alice*, which are in the public domain.

```powershell
emulator -avd <name> -camera-back videofile:<file.mp4>
adb shell wm size 1080x1636
adb shell wm density 320
adb shell screencap -p /sdcard/page.png
adb pull /sdcard/page.png store\raw\en-US\page.png
```

Those for tablets, in `images/tenInchScreenshots/`, are used as they are: 2560 × 1440 at density 320, with no transparency.
