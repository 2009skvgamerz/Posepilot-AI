<p align="center">
  <img src="docs/banner.svg" alt="PosePilot: Pose better. Capture better." width="100%">
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-7.0%2B-3DDC84?logo=android&logoColor=white" alt="Android 7.0+">
  <img src="https://img.shields.io/badge/Kotlin-2.4-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin 2.4">
  <img src="https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4?logo=jetpackcompose&logoColor=white" alt="Jetpack Compose">
  <img src="https://img.shields.io/badge/AI-MediaPipe%20on--device-0097A7" alt="MediaPipe on-device">
  <img src="https://img.shields.io/badge/version-1.0.0%20pre--release-orange" alt="Version 1.0.0 pre-release">
</p>

<p align="center">
  <b>A free, offline pose and photography coach for Android.</b><br>
  Pick a pose, follow the live guide, and take the shot. No account, ads or API key.
</p>

<p align="center">
  <a href="#features">Features</a> ·
  <a href="#install">Install</a> ·
  <a href="#how-it-works">How it works</a> ·
  <a href="#build-from-source">Build</a> ·
  <a href="#privacy">Privacy</a> ·
  <a href="#known-limitations">Limitations</a>
</p>

---

## Features

| Area | What you get |
|---|---|
| **Live coaching** | 33-point pose tracking, an alignment score, and one correction at a time |
| **Pose library** | 36 starter poses in 18 categories, with search, filters, favourites and recents |
| **Tutorials** | Step-by-step guidance for each pose |
| **Custom poses** | Turn a reference photo into a guide using the Android Photo Picker |
| **Guide overlay** | Skeleton, silhouette or joint points; drag, resize, mirror and fade |
| **Hands-free capture** | Auto-capture when you hold a matching pose, or a timer of up to 30 s |
| **Voice guidance** | Android text-to-speech in English (US, UK, India) |
| **Gallery** | Private storage, 3-shot burst, export and share |
| **Appearance** | Dark, light or system theme with three accent colours |

### Camera modes

| Mode | Purpose |
|---|---|
| **Pose Coach** | Match a reference pose with live feedback |
| **Photographer** | Preview-aligned framing box, headroom/feet edge warnings, flat-safe horizon level and brightness |
| **Self Timer** | Auto-enabled 5 s default timer, high-contrast countdown ring and audible ticks |
| **Group (Experimental)** | Choose 2–4 people, preview-aligned boxes and edge warnings; does not score poses |

## Install

1. Download `app-debug.apk` from [**Releases**](https://github.com/2009skvgamerz/Posepilot-AI/releases).
2. Open it on an Android 7.0 or newer phone and allow installation from that source.
3. Launch PosePilot and grant camera access.

> [!IMPORTANT]
> Current builds are debug-signed pre-releases. If an update refuses to install, export your photos **before** uninstalling: uninstalling deletes the in-app gallery.

## Quick start

1. Choose a pose from **Poses**, then tap **Try This Pose**.
2. Line yourself up with the guide and follow the on-screen cue.
3. Tap the shutter, or turn on **Auto** and hold still.

## How it works

```mermaid
flowchart TD
    A["CameraX frame"] --> B{"FrameGate<br/>FPS, heat, one in flight"}
    B -- skip --> X["Drop frame"]
    B -- accept --> C["Rotate and downscale<br/>to 480 px max"]
    C --> D["MediaPipe<br/>Pose Landmarker Lite"]
    D --> E["HumanPresenceValidator"]
    E --> F["HumanPresenceTracker<br/>2 or 3 frame confirmation"]
    F --> G{"Camera mode"}
    G --> H["PoseMatcher, CoachEngine,<br/>AutoCaptureController"]
    G --> I["CompositionAnalyzer"]
    G --> J["Group framing"]
```

### Human-presence validation

Raw detections are filtered before anything is drawn or scored, to reject false positives on bedding, books and furniture.

- A landmark counts only if `min(visibility, presence) ≥ 0.55`.
- Both shoulders are required, followed by size, proportion and limb-length checks.
- Close-up head-and-shoulders shots use a separate, stricter path (mean confidence `≥ 0.68`).
- A person must appear in 3 consecutive frames (2 at 7 FPS or lower). Tracking clears as soon as they are lost.

### Pose scoring

| Signal | Weight | Measures |
|---|---:|---|
| Joint angles | 58% | Elbows and shoulders, plus hips and knees for full-body poses |
| Relative positions | 28% | Key points after centring on the hips and scaling by torso length |
| Body orientation | 14% | Spine tilt and shoulder-to-torso ratio |

The score is smoothed over time, landmarks are normalized for frame aspect ratio before scoring, and a mirrored match is accepted where the pose allows it. Auto-capture needs a score at or above your threshold (65–95%, default 82%), no missing landmarks and enough light, held for 0.8–4.0 s (default 1.6 s).

### Performance

| Setting | Normal | Warm device | Hot device |
|---|---:|---:|---:|
| Performance | 24 FPS | 10 FPS | 6 FPS |
| Balanced (default) | 14 FPS | 10 FPS | 6 FPS |
| Battery Saver | 7 FPS | 7 FPS | 6 FPS |

These are upper limits on analysis rate, not guarantees. Thermal throttling needs Android 10 or newer. Inference runs on the CPU for driver stability.

## Project structure

```text
app/src/main/java/com/example/
├── ai/          Detector engine, model verification, voice coach
├── camera/      CameraX preview, capture and analysis
├── core/        App configuration and manual dependency container
├── data/        Room, DataStore, repositories and starter poses
├── domain/
│   ├── coaching/        Instructions and auto-capture
│   ├── gallery/         Best-shot scoring
│   ├── matching/        Validation, matching and coordinate mapping
│   ├── model/           Shared models
│   ├── photography/     Composition and horizon
│   └── recommendation/  Pose suggestions
└── ui/          Compose screens, components, theme and ViewModels
```

## Tech stack

| Layer | Technology |
|---|---|
| Language and UI | Kotlin 2.4.21, Jetpack Compose, Material 3, Navigation Compose |
| Camera | CameraX 1.5.0 |
| On-device AI | MediaPipe Tasks Vision 0.10.35, Pose Landmarker Lite (5.8 MB, SHA-256 verified) |
| Storage | Room 2.7.0, DataStore, Moshi |
| Images | Coil 2.7.0 |
| Build | Android Gradle Plugin 9.1.1, Gradle 9.3.1, compile/target SDK 37, min SDK 24 |

## Build from source

**You need** JDK 17 and Android SDK 37.

```bash
git clone https://github.com/2009skvgamerz/Posepilot-AI.git
cd Posepilot-AI
```

Create a local debug key once. It is git-ignored and should never be committed.

```bash
keytool -genkeypair -keystore debug.keystore \
  -storepass android -keypass android -alias androiddebugkey \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -dname "CN=Android Debug,O=Android,C=US"
```

Then build and test:

```bash
./gradlew :app:assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:testDebugUnitTest    # JVM unit tests
```

No API key or `.env` file is required.

<details>
<summary><b>Signing a release build</b></summary>

Set `KEYSTORE_PATH`, `STORE_PASSWORD` and `KEY_PASSWORD`, with a key alias of `upload`, then run `./gradlew :app:assembleRelease`. Keep the keystore backed up and out of the repository.

</details>

## Releases (CI)

The workflow in `.github/workflows/release-apk.yml` runs only when started manually.

1. Open **Actions → Build and publish APK → Run workflow**.
2. Leave `release_tag` empty to get a workflow artifact, or enter an existing tag to build it and attach the APK to that release.

## Testing

The project has 53 JVM and Robolectric tests covering presence validation, pose matching, aspect-ratio normalization, EXIF transforms, horizon and composition math, group framing, best-shot burst ranking, frame gating, storage guards and camera helpers. Before a release, also check on a real device:

- [ ] Everything works in Airplane Mode
- [ ] Blankets, books and furniture show "No person detected"
- [ ] Close-up, waist-up, sideways and full-body shots are tracked
- [ ] Front and rear captures are correct and contain no overlays
- [ ] Horizon level (portrait, landscape, flat), custom pose import and 3-style preview behave correctly
- [ ] Group mode (2–4 people) and 3-shot burst best-shot ranking work smoothly on budget hardware
- [ ] Heat warnings and frame-rate reduction behave correctly
- [ ] Export works on both old and new Android versions

## Privacy

- The app manifest requests **Camera** access, plus legacy **Storage** write permission strictly on Android 7–9 (`maxSdkVersion="28"`) for exporting photos to the device gallery.
- Pose detection and photo import run on the device. The app has no upload feature.
- Photos stay in app-private storage until you export or share them.
- The private `photos/` directory is excluded from automatic Android cloud backups (app settings and database remain backed up).

## Known limitations

- **Couple and group poses:** experimental mode tracks framing and edge clipping for 2–4 people; only one person is pose-scored.
- **Updates:** CI generates a new debug key on every run, so a new APK cannot install over an older one.
- **Physical-device verification:** real photo-picker imports, horizon/flat-phone accuracy, front/rear framing boxes, 3-shot burst best-shot ranking, Android 7–9 export permission prompts, and close-up/thermal tracking still need testing on real phones.

## Contributing

Issues and pull requests are welcome. Please run the unit tests first, and do not attach photos of people to the repository.

## License

No license has been added yet, so all rights are reserved by the author.
