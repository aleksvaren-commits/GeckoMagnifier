# Gecko Magnifier 0.3.2 — Capture Feedback Fix

This build tests a capture-feedback workaround for the floating lens. The lens overlay is no longer marked `FLAG_SECURE` (which caused Android to replace its entire rectangular window region with black pixels in MediaProjection output). Instead, the service drops a frame captured while the lens is visible, hides the lens window, renders the next capture frame while the window is hidden, and then shows the lens again.

**Device validation required:** this is a timing-based workaround. Depending on the panel compositor and capture cadence, the lens may flicker or the next frame may still contain stale overlay pixels. Test on the Geckotouch SL 14 before treating it as fixed. It is not yet a zero-copy GPU implementation.

# Gecko Magnifier 0.3.1 — Floating Lens Prototype

**Target:** Geckotouch SL 14 series, Android 14, landscape / 4K display  
**Application ID:** `com.geckotouch.magnifier.capturetest` (kept stable for in-place upgrade from 0.3.0)

## What changed from 0.3.0

- MediaProjection frames are now used as image content, not only counted.
- A real floating magnifier window is rendered above normal app windows.
- Tap the lens to switch between circular and rounded-rectangle shapes.
- Drag the lens to change the magnified screen center.
- In-app controls adjust magnification from 2.0× to 5.0× in 0.5× steps.
- The lens window uses `FLAG_SECURE` as a first attempt to prevent feedback capture. This must be verified on the target firmware; do not assume all overlay/compositor paths are excluded.
- Capture and overlay remain independent of Accessibility Service.

## Rendering implementation and deliberate limits

This is a functional rendering baseline, **not yet the final GPU implementation**. MediaProjection feeds an `ImageReader` in `RGBA_8888`. The service samples a 360×360 crop from the latest frame and updates the floating lens at a maximum of 12.5 fps. It uses a bounded latest-frame policy and drops intermediate frames rather than building a queue.

The path is intentionally conservative for first hardware validation. It performs CPU-side pixel sampling and is not expected to deliver 4K/60 magnification. The next performance step is a measured GLES external-texture pipeline, after verifying the Amlogic driver behavior. No 4K/60 or latency guarantee is made at this stage.

## Device test

1. Install the debug APK (same application ID as 0.3.0, so it should update that prototype).
2. Open the app and grant Overlay permission if needed.
3. Press **ЗАПРОСИТЬ ЗАХВАТ ЭКРАНА** and accept the Android MediaProjection prompt.
4. Confirm the lens shows live content, not a static placeholder.
5. Tap the lens: circular ↔ rounded rectangle.
6. Drag the lens across the screen; confirm its center follows the intended screen area.
7. Use the +0.5× / −0.5× controls and verify the scale changes from 2× to 5×.
8. Open another app and check whether the lens remains live and whether it recursively captures itself. Test system dialogs and video separately.
9. Stop capture and confirm the lens disappears and the foreground notification is removed.
10. Observe frame smoothness, heat and stability for at least 10 minutes.

## Known limitations / acceptance criteria

- CPU RGBA sampling is capped at 12.5 lens refreshes per second. It is a functional prototype, not a production-performance renderer.
- The MediaProjection consent prompt is required for every new capture session on Android 14.
- `FLAG_SECURE` feedback exclusion is a hypothesis to validate on the Geckotouch firmware. If the lens appears recursively in itself, this must be solved before proceeding.
- DRM, `FLAG_SECURE` app content, lock screen and certain system surfaces may be unavailable.
- Global IR remote control is not included in this milestone.
- The app requires the Overlay permission and MediaProjection consent. It does not require Accessibility Service.

## Build

GitHub Actions workflow: `.github/workflows/android.yml` (JDK 17, Gradle 8.9, Android SDK 35). Run manually with **Actions → Build Gecko Magnifier APK → Run workflow** or push the source to `main` / `master`.

The source archive itself is not a compiled APK. Device validation is required before calling this version stable.
