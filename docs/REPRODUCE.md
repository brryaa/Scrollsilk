# A repeatable scrolling test

The [fixture](../fixture/src/main/java/app/scrollsilk/fixture/Swatches.java) is a separate, launch-by-command Android app. It draws synthetic rows numbered 01–36. Its title and footer cover the viewport. It contains no account data.

## Reproduce

Build and install both debug packages on a spare device or emulator. The sample has no launcher icon.

```sh
./gradlew :app:assembleDebug :fixture:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r fixture/build/outputs/apk/debug/fixture-debug.apk
adb shell am start -S -n app.scrollsilk.fixture/.Swatches
```

Enable ScrollSilk in Accessibility and bring up its [Frame button](frame.png). With the sample in the foreground, tap Frame, leave both bars inside the selection and choose Auto. Verify rows 01 through 36, with a single header and footer. Save the result.

Run the second command below only after saving the plain list.

```sh
adb shell am start -S -n app.scrollsilk.fixture/.Swatches --ez plain true
adb shell am start -S -n app.scrollsilk.fixture/.Swatches --ez long true
```

Repeat the same capture for each. The plain list omits the bars. The long variant has 150 rows and is intended to hit a capture limit. A warning is expected. Turn off the service when finished.

## Recorded results

Android 16 emulator · 720 × 1600 · 300 dpi · ScrollSilk 0.2.0-preview

- Fixed bars included, 720 × 5100. The 139 px header and 101 px footer appear once.
- Plain list, 720 × 4860. All 36 rows occupy 135 px each.
- A second clean build produced the same pixels on the fixed-bar test.
- The longer fixture stopped at 720 × 13673 and showed [There may be more](partial.png). Hitting a limit alone does not tell us whether specific pixels were discarded.
- The app passed 17 JVM tests covering overlap and preview notices. Android Lint reported zero errors, eight app warnings and one sample icon warning. The installed Android Gradle plugin reports that SDK 37 is newer than its tested range. Physical phones have not been verified.

With Python 3 and Pillow, run `python3 docs/verify.py` to compare the **included** PNGs. This checks the two recorded outputs, not the device you are currently using. For a different screen density, use the dimensions on your own device.
