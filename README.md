# Gecko Magnifier 0.2.2

Gecko Magnifier is an Android accessibility-based screen magnifier prototype for Geckotouch interactive displays.

## What's new in 0.2.2
- Fixed overlay panel width to 352dp so Russian labels no longer wrap into narrow columns.
- Increased button heights and typography for readability.
- The floating mascot is hidden while the control panel is expanded; a close control collapses the panel.
- The panel and mascot are mutually exclusive, eliminating duplicate floating controls.
- New Gecko detective launcher icon, matching the approved mascot direction.
- Refreshed landscape start screen with cream / pale-green surfaces, stronger typography and clearer service status.
- Redesigned floating control panel: compact footprint, larger readable labels, distinct primary zoom action, +/- scale controls and reset.
- Keeps the Android native fullscreen accessibility magnification engine from 0.1.2.
- GitHub Actions artifact is named `GeckoMagnifier-0.2.2-debug`.

## Current behavior
- Android Accessibility Magnification is used as the image engine.
- The floating detective-gecko icon opens the control panel directly.
- Zoom range: 2.0x–5.0x in 0.5x steps.
- D-pad arrows move the magnification center.
- Enter / OK toggles zoom; Plus / Minus changes scale; Back / Escape resets.

## Important limitation
This version still uses Android's native fullscreen magnification. It does **not** implement an independent circular or rectangular lens window. This must be treated as a separate rendering feature and validated on the target Geckotouch firmware.

## Build
GitHub Actions: Actions → Build Gecko Magnifier APK → Run workflow. Download `GeckoMagnifier-0.2.2-debug` from Artifacts.

Local build requirements: JDK 17, Android SDK Platform 35, Android Build Tools 35.0.0, Gradle 8.9.

## Validation on emulator / panel
1. Install the debug APK.
2. Open Gecko Magnifier and use the accessibility settings button.
3. Enable Gecko Magnifier under Android Accessibility settings.
4. Return to the home screen and open the floating detective-gecko panel.
5. Test zoom, scale changes, reset, app switching and key events.
6. On target hardware, additionally test HDMI / wireless casting, touch, USB HID remote, 4K rendering, latency and thermal behavior.

## Brand direction
Uses the Geckotouch palette: SGBUS Green `#60D812`, Office Green `#067D06`, Outer Space `#474747`, White `#FFFFFF`. The approved detective-gecko artwork is used for launcher branding.


## 0.2.1 UI update
- The floating detective gecko icon is now the only entry point to the controls.
- Tapping the gecko opens/closes the control panel directly.
- Removed the secondary green G button and duplicate mascot from the expanded panel header.
