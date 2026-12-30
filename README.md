![ScrollSilk — overlapping lists become one screenshot](docs/cover.svg)

# ScrollSilk · 一卷长图

**Scroll through an Android app and save a single PNG.** ScrollSilk matches the moving part of the page so sticky headers and bottom bars can stay at the ends. You can scroll by hand, adjust the frame and check the last line before saving.

[Download APK](https://github.com/brryaa/Scrollsilk/releases/tag/v0.2.0-preview) · [简体中文](README.zh-CN.md) · [See the full 720 × 5100 capture](docs/with-bars.png) · [Reproduce the test](docs/REPRODUCE.md)

<p align="center">
  <img width="30%" alt="ScrollSilk home screen" src="docs/home-en.png">
  <img width="30%" alt="Drag the crop boundaries or start automatic scrolling" src="docs/crop.png">
  <img width="30%" alt="Preview of a stitched list at the end of the page" src="docs/preview.png">
</p>

## Try it

Android 14 or newer · Portrait · English and Simplified Chinese · Preview build

1. Install the preview APK from [Releases](https://github.com/brryaa/Scrollsilk/releases/tag/v0.2.0-preview), or build the app below. Open **ScrollSilk** and enable its accessibility service if you are comfortable with the access described below.
2. Tap **Show frame button**, open the target page and tap **Frame**. Drag the top and bottom edges to exclude anything you do not want.
3. Tap **Auto**, or use **Manual** and swipe slowly by half a screen. If the overlap is lost, scroll back a little.
4. Tap **Done** to finish, or let Auto detect the end. Check the preview and **Save** to `Pictures/ScrollSilk` or **Share**. Hold Done to cancel.

After setup, tapping the launcher icon shows the floating button. Long-press the icon for Home or Settings. Optional hold and double-tap shortcuts use the volume keys while the screen is unlocked.

## Does it skip lines?

The repository includes a separate, synthetic [36-row test app](fixture). On an Android 16 emulator, we captured the same list with and without fixed bars.

| Capture | PNG size |
| --- | --- |
| [Header and footer](docs/with-bars.png) | 720 × 5100 |
| [Plain list](docs/plain.png) | 720 × 4860 |

All **3,499,200 body pixels** matched after excluding the 139-pixel header and 101-pixel footer. This is one reproducible case. It does not establish compatibility with every app or device.

Video, changing ads, blank regions and repeated rows can confuse matching. Protected windows cannot be captured. Capture stops on a window change, after 90 seconds or when the frame or image limit is reached. [There may be more](docs/partial.png) means the end is uncertain. **Partial capture** means the last strip was cut to fit. Always check the last line.

## Access and storage

The [accessibility service](app/src/main/res/xml/capture_service.xml) can inspect window layout, take screenshots and perform scroll gestures. Volume shortcuts optionally listen for key events. Enable it only if you trust the build. Disable it in Android Accessibility settings when you are done.

The app does not request the Internet permission. It stitches and encodes images locally. Previews use the app cache. Shared previews can remain there for the receiving app. A later capture attempts to remove previews older than 24 hours. Saved files go to your gallery, where your own backup settings apply. Sharing grants the selected recipient access to the image.

## Build and test

Use a JDK compatible with the included Gradle wrapper, install Android SDK Platform 37 and set `ANDROID_HOME`. The app targets API 37 and supports API 34 and up.

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The optional test target builds with `./gradlew :fixture:assembleDebug`. It is separate from the app. See [verification notes](docs/REPRODUCE.md) for device details and known warnings.

**Found a bad seam?** Tell us the phone model, Android version, capture mode and first duplicated or missing row. Try the sample first so you can report the problem without posting a private screenshot.
