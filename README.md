# PosePilot

PosePilot is a **free, offline-first, privacy-focused** Android photography coach built with **Kotlin, Jetpack Compose, CameraX, MediaPipe Pose Landmarker Lite, Room, and DataStore**.

Everything runs strictly on-device—no accounts, no cloud uploads, no ads, no subscriptions, and no API keys required.

## Highlights

- **Offline On-Device Pose Coaching:** Real-time 33-point pose matching against 36 validated starter poses across 18 categories, plus custom pose import via the zero-permission Android Photo Picker.
- **Four Camera Modes:** `Pose Coach`, `Self Timer`, `Photographer` (framing, headroom, feet-cutoff, luminance, and sensor horizon level), and experimental `Group (Exp.)` (up to 4 people).
- **Clean Max-Quality Capture:** Uses CameraX `CAPTURE_MODE_MAXIMIZE_QUALITY` at native `4:3` resolution with EXIF intact. Guide overlays and live skeletons are never burned into saved JPEGs.
- **False-Positive Rejection & Presence Gating:** Filters non-human detections (blankets, books, furniture, border clutter) using both MediaPipe `visibility` and `presence` confidence, anatomical geometry validation, close-up selfie support, and temporal frame confirmation. Displays `"No person detected"` and disables scoring, voice coaching, and auto-capture whenever tracking is invalid or lost.
- **Thermal- & Performance-Aware Pipeline:** Lock-free pre-decode frame gating (`FrameGate`), zero-bitmap 64×64 strided luminance/sharpness sampling, isolated high-frequency Compose state (`LivePoseUiState`), `SurfaceView` preview (`PERFORMANCE`), and tiered thermal throttling (`10 fps` moderate, `6 fps` severe).
- **Private Local Gallery:** Stores JPEGs in app-private storage with `StatFs` low-storage checks, canonical-path safety guards, burst best-shot technical evaluation (sharpness, exposure, framing), `MediaStore` export, and `FileProvider` sharing.

## Tech Stack

- **UI:** Jetpack Compose, Material 3, Navigation Compose
- **Camera:** CameraX (`camera2`, `core`, `lifecycle`, `view`) with `DisplayManager` rotation sync
- **AI:** MediaPipe Tasks Vision (`pose_landmarker_lite.task` bundled offline, CPU delegate, SHA-256 verified at runtime)
- **Persistence:** Room (`posepilot_local.db`), DataStore Preferences, Moshi
- **Min / Target SDK:** Android 7.0 (`minSdk 24`) / `targetSdk 37`

## Project Structure

```text
app/src/main/java/com/example/
├── ai/          # PoseDetectorEngine, FrameGate, ThermalLevel, ModelVerifier
├── camera/      # CameraManager (Preview, ImageCapture, strided ImageAnalysis)
├── core/        # AppConfig, AppContainer
├── data/        # Room DB, repositories, LandmarkSerializer, 36 StarterPoses
├── domain/
│   ├── coaching/        # CoachEngine, AutoCaptureController
│   ├── gallery/         # BestShotEvaluator
│   ├── matching/        # HumanPresenceValidator, HumanPresenceTracker, PoseMatcher, PoseValidator, CoordMapper
│   ├── model/           # PoseLandmark, PoseDefinition, CameraMode, UI models
│   ├── photography/     # CompositionAnalyzer, HorizonMath
│   └── recommendation/  # RecommendationEngine
└── ui/          # Compose screens, isolated camera overlays, theme, ViewModels
```

## Detection & Tracking Pipeline

- **Model:** Bundled `app/src/main/assets/pose_landmarker_lite.task` (`Delegate.CPU`, strictly synchronized native lifecycle and single in-flight backpressure).
- **MediaPipe Thresholds:**
  - Live stream: `0.70` detection, `0.70` presence, `0.65` tracking
  - Static image import: `0.60` detection, `0.60` presence
- **Human-Presence Validation (`HumanPresenceValidator`):**
  - Evaluates `min(visibility, presence) >= 0.55` per landmark (missing signals default to `0f`).
  - Validates core landmark count, bounding scale, border clustering, shoulder/torso/hip proportions, twisted/folded torso checks, and limb segment ratios.
  - Supports **upper-body**, **rear-view**, **sideways**, **group**, and **close-up head-and-shoulders selfies** (requiring nose + both shoulders + ≥2 eyes/ears, stricter `0.68` mean confidence, and rotation-invariant eye/nose/shoulder geometry).
- **Temporal Confirmation (`HumanPresenceTracker`):**
  - Requires `3` consecutive valid frames at normal FPS (`>= 10 fps`) or `2` frames at low/throttled FPS (`<= 7 fps`) before showing a skeleton.
  - Clears landmarks **immediately** (zero grace frames) on tracking loss, lens switch, mode switch, or pause.
- **No-Person Gating:** Top status pill shows `"No person detected"` while the bottom banner displays actionable context (dim/backlit lighting, stepping back for full-body guides, or framing cues). Voice coaching remains silent and pose scoring/auto-capture remain disabled.

## Build, Test & Release

### Local Build & Tests
```bash
# Build debug APK
./gradlew :app:assembleDebug

# Run JVM unit tests (domain, performance, storage, human-presence)
./gradlew :app:testDebugUnitTest
```

### GitHub Actions APK Workflow (Manual)
`.github/workflows/release-apk.yml` is configured with **`workflow_dispatch` only** so builds never trigger automatically on commits.

1. Open **Actions → Build and publish APK → Run workflow** in GitHub.
2. Leave `release_tag` empty to download `posepilot-debug-apk` from the workflow artifacts, or provide an existing release tag to attach `app-debug.apk` to that release.
3. APKs built by this workflow are **debug-signed** for testing and are not signed with a production release keystore.

## Privacy Note

Chat media attachments under `public/assets/aistudio/` are ignored via `.gitignore` so personal test screenshots and videos are not committed to the repository.

## Real-Device Verification Checklist

- [ ] **Offline Mode:** Enable Airplane Mode and confirm onboarding, all 36 poses, live camera, and model verification work offline.
- [ ] **False-Positive Rejection:** Point the camera at blankets, bedsheets, pillows, books, and furniture—confirm `"No person detected"` with no skeleton lock-on.
- [ ] **Close-Up & Full-Body Framing:** Test upright/sideways close-up selfies, waist-up portraits, rear-view poses, and full-body mirror shots.
- [ ] **Mirroring & Capture Quality:** Compare front vs. rear lenses and inspect saved JPEGs in Gallery to verify full resolution and zero overlay pixels.
- [ ] **Thermal Responsiveness:** Watch behavior under `Warm device` (`10 fps`) and `Cooling active` (`6 fps`) states during movement and low-light scenes.
- [ ] **Modes & Recovery:** Verify `Photographer`, `Self Timer`, `Group (Exp.)`, voice coaching, auto-capture cancellation, permission denial recovery, and low-storage guard.
