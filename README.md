# PosePilot — AI Photography Director

PosePilot is a **free, offline-first, privacy-focused** native Android photography assistant built with **Kotlin, Jetpack Compose, CameraX, MediaPipe Pose Landmarker Lite, Room, and DataStore**.

## Key Principles
- **100% Free** — No ads, subscriptions, payments, donations, watermarks, or accounts.
- **Privacy-First & Offline** — All camera frames, pose matching, custom pose imports, and photos stay strictly on your device.
- **Geometry Only** — Evaluates pose alignment and camera composition, never beauty or appearance.

## Architecture Overview
- **Domain Engines** (pure Kotlin, independently unit-testable):
  - `PoseValidator` — Validates 33-point MediaPipe geometry for all 36 starter poses and custom imports.
  - `CoordMapper` — Centralizes sensor rotation (`0°/90°/180°/270°`), `PreviewView` `FILL_CENTER`/`FIT_CENTER` crop scaling, front-camera mirroring, and user overlay transforms.
  - `PoseMatcher` — Visibility gating, torso-centered translation & scale normalization, joint angle comparison, relative limb vectors, body orientation proxy, left/right mirroring, and EMA temporal smoothing.
  - `CoachEngine` — Single prioritized instruction with hysteresis and TTS cooldown.
  - `AutoCaptureController` — Sustained readiness stability countdown with cancel & duplicate-shot lock.
  - `RecommendationEngine` — Local rule-based environment pose ranking.
  - `CompositionAnalyzer` & `HorizonMath` — Framing, headroom, feet-cutoff, luminance, and sensor horizon roll.
  - `BestShotEvaluator` — Technical-only Laplacian sharpness, exposure balance, and framing scoring.
- **On-Device AI & Camera**:
  - Bundled `app/src/main/assets/pose_landmarker_lite.task` (5,777,746 bytes, SHA-256 verified at runtime by `ModelVerifier`).
  - `PoseDetectorEngine` prioritizes single-person live tracking (`numPoses = 1`), supports static-image custom pose import (`IMAGE`), thermal-aware throttling (`PowerManager`), and experimental multi-person Group Mode (`numPoses = 4`).
  - `CameraManager` uses CameraX `CAPTURE_MODE_MAXIMIZE_QUALITY` at native 4:3 highest available resolution with EXIF intact and overlays kept strictly separate from saved JPEGs.
- **Local Storage**:
  - Room DB (`posepilot_local.db`) for custom poses, favourites, recents, and photo metadata (including actual upright dimensions & technical scores).
  - DataStore for onboarding and all settings preferences.
  - App-private JPEG storage with `StatFs` low-storage guard, `MediaStore` export, and `FileProvider` sharing.

## Build & Run
1. Open the project in Android Studio (or run `./gradlew assembleDebug` from the project root).
2. Run JVM unit tests: `./gradlew :app:testDebugUnitTest`.
3. Install on an Android 7.0+ (API 24+) device.
4. No API keys, cloud configuration, or sign-in are required.
5. Publishing a GitHub Release builds a debug-signed APK and attaches it to the release. It is not signed with a production release key.

## Real-Device Verification Checklist (Release Gate)
1. **Offline Operation**: Enable Airplane Mode → verify splash, onboarding, 36 poses, live camera, and `Settings -> Verify AI Model` succeed.
2. **Camera Quality & Overlay Separation**: Capture a portrait & landscape photo with overlay visible → open Gallery fullscreen info → confirm actual full sensor resolution and zero overlay pixels in the saved JPEG.
3. **Front vs Rear Mirroring**: Toggle lenses with Skeleton & Silhouette guides → confirm overlay and live detected skeleton mirror accurately without inverted left/right coaching cues.
4. **Low Light & Partial Framing**: Cover part of the frame or dim room lighting → confirm low-light/partial-body cue replaces bogus scores.
5. **Permissions & Storage**: Deny camera permission → verify rationale and App Settings recovery flow. Confirm Photo Picker import needs zero storage permissions.
6. **Thermal & Budget Devices**: Switch to *Battery Saver* mode (~7 fps) and leave camera running 2–3 minutes → verify smooth preview and background resource release.
7. **Experimental Group Mode**: Test with 2–4 people in landscape → confirm bounding boxes and edge-clipping warnings work accurately without fabricated detections.
