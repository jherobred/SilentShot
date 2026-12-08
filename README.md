# SilentShot

Silent floating screenshot button for Android and HyperOS that saves PNGs directly to `DCIM/Screenshots` without shutter sound, flash, or SystemUI previews.

## Features

- Captures `Display.DEFAULT_DISPLAY` via `AccessibilityService.takeScreenshot` (API 30+) without `GLOBAL_ACTION_TAKE_SCREENSHOT` or `MediaProjection` prompts.
- Draggable 56 dp floating shutter overlay (`TYPE_ACCESSIBILITY_OVERLAY`) with saved screen position and rotation clamping.
- Hides the floating button before compositor capture and on the lock screen, with a 3-second timeout fallback so the button always returns.
- Writes lossless PNG screenshots atomically to `DCIM/Screenshots` using `MediaStore` (`IS_PENDING`).
- Requests no `INTERNET` or `WRITE_EXTERNAL_STORAGE` permissions and disables window content inspection (`canRetrieveWindowContent="false"`).
- Setup screen surfaces live binding status (`Active`, `Enabled (not bound yet)`, or `Not enabled`), a floating button toggle, and last capture diagnostics.

## Install on Xiaomi Pad 6S Pro / HyperOS

1. Download the APK from [GitHub Releases](https://github.com/jherobred/SilentShot/releases) and install it.
2. **Allow restricted settings:** Open App Info for SilentShot, tap the top-right menu (or scroll to the bottom on newer HyperOS builds), and enable **Allow restricted settings**.
3. **Enable Accessibility service:** Open **Settings > Additional settings > Accessibility > Downloaded apps > SilentShot** and turn it on. You can also jump there from the **Open Accessibility Settings** button inside SilentShot.
4. **Keep alive on HyperOS:** In App Info, set **Battery saver** to **No restrictions**, and lock SilentShot in Recent Apps so HyperOS does not kill the background service.

## Limitations

- **Protected screens (`FLAG_SECURE`):** Unrooted Android blocks `AccessibilityService.takeScreenshot` on DRM video, banking apps, and incognito tabs (`ERROR_TAKE_SCREENSHOT_SECURE_WINDOW`).
- **Capture cooldown:** Android enforces roughly a 333 ms to 1 s cooldown between consecutive screenshot calls (`ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT`).

## Build from source

Requires JDK 17+ and Android SDK (`compileSdk = release(37) { minorApiLevel = 2 }`, `minSdk = 30`, `targetSdk = 36`).

```bash
./gradlew assembleRelease
```

To run unit tests and lint checks:

```bash
./gradlew testDebugUnitTest lintDebug
```

## Stack & License

- Kotlin `2.4.20`, Jetpack Compose Material 3 (`Compose BOM 2026.09.00`), Android Gradle Plugin `9.4.1`, Kotlinx Coroutines `1.11.0`
- Android `AccessibilityService` (`takeScreenshot`), `WindowManager` overlay, `MediaStore`
- [MIT License](LICENSE)
