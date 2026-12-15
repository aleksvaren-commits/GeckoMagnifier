# Gecko Magnifier 0.3.0 — Capture Prototype

**Target device:** Geckotouch SL 14 series, Android 14, landscape, 3840×2160 @ 60 Hz  
**Reported hardware:** CVTE 311D2 / Amlogic A311D2, 8 GB RAM, 128 GB storage  
**Application ID:** `com.geckotouch.magnifier.capturetest` (separate install; keeps 0.2.3 installed)  
**Version:** 0.3.0 (versionCode 8)

## Purpose

This is a separate engineering prototype that tests two Android capabilities without using an Accessibility Service:

1. Screen capture through `MediaProjection` and a `mediaProjection` Foreground Service.
2. A floating test window through `SYSTEM_ALERT_WINDOW` / `TYPE_APPLICATION_OVERLAY`.

The previous 0.2.3 source is retained separately. This prototype does not declare or start the old Accessibility Service.

## What is implemented

- A test screen identifying the target device configuration.
- A button that requests Android's system MediaProjection consent dialog.
- A Foreground Service with `foregroundServiceType="mediaProjection"`.
- A `VirtualDisplay` at the current physical display dimensions.
- An `ImageReader` (`RGBA_8888`) that acquires and closes incoming frames and reports the received frame count approximately once per second.
- A stop-capture action.
- A button to open the special overlay permission screen.
- A small test overlay window, shown only after `Settings.canDrawOverlays()` returns true.
- Status persistence in SharedPreferences and status broadcasts to the Activity.

## What is NOT implemented yet

- No magnifier lens or zoom shader.
- No circle/rectangle switching.
- No GPU/OpenGL rendering pipeline.
- No mascot/control panel overlay beyond the small diagnostic overlay.
- No global IR remote handling.
- No guarantee that protected/DRM surfaces, secure windows, lock screen or all system surfaces can be captured.
- No exclusion of the diagnostic overlay from MediaProjection capture yet.

The current milestone is deliberately limited to proving that MediaProjection can start and deliver frames on the Geckotouch firmware, and whether overlay permission can be granted and used.

## Device test procedure

1. Build the `debug` APK with GitHub Actions artifact `GeckoMagnifier-0.3.0-capture-prototype`.
2. Install it on the Geckotouch SL 14 panel.
3. Open Gecko Magnifier 0.3.0.
4. Tap **REQUEST SCREEN CAPTURE** (Russian UI: **ЗАПРОСИТЬ ЗАХВАТ ЭКРАНА**).
5. Approve the Android screen-capture prompt. If Android shows a whole-screen sharing choice, select the whole screen and confirm.
6. Return to the app. Wait up to 5 seconds.
7. Record the status text. Success is indicated by a message containing the display dimensions and a growing frame count.
8. Tap **STOP CAPTURE**.
9. Tap **OPEN OVERLAY SETTINGS**. If the Settings app crashes, record that separately; do not repeatedly retry.
10. If the permission page opens, grant display-over-other-apps permission, return to Gecko Magnifier and tap **SHOW / HIDE TEST OVERLAY**.
11. Verify whether the green test badge appears above the app.
12. Send screenshots of the MediaProjection prompt, final capture status, overlay permission result and overlay test.

## Important Android 14 constraints

- Each new MediaProjection session requires fresh user consent.
- The consent result is used to create one MediaProjection session and one VirtualDisplay in this prototype.
- The service runs as a foreground service with the `mediaProjection` type and the corresponding Android 14 permission.
- Screen capture is stopped when Android stops the projection or the user taps Stop.
- `SYSTEM_ALERT_WINDOW` is a separate special access. It is not replaced by MediaProjection consent.

## Build

Open in Android Studio with JDK 17 and Android SDK Platform 35, or use the included GitHub Actions workflow. The local execution environment used to prepare this archive does not have Android SDK/Gradle available, so Kotlin/Gradle compilation has not been run here. XML parsing and ZIP integrity are checked before delivery; GitHub Actions must confirm compilation.

## Next milestone after device validation

If capture and overlay both work:

1. Add an OpenGL ES 3.0 rendering surface.
2. Sample a crop around the selected screen coordinate.
3. Implement circle and rectangle fragment-shader masks.
4. Add zoom 2.0×–5.0× and move/resize controls.
5. Measure FPS, latency, memory bandwidth and thermal load on the actual panel.

If MediaProjection works but overlay permission fails, ask Geckotouch firmware engineering to investigate the Settings special-access screen or provide an OEM overlay privilege. If MediaProjection itself fails, collect `logcat` or OEM diagnostics before proceeding to GPU work.
