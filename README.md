<a id="s0"></a>

<p align="center">
  <img src="docs/slide-00-cover.svg" alt="PosePilot. Pose better, capture better. A free, offline pose coach for Android." width="100%">
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-7.0%2B-3DDC84?logo=android&logoColor=white" alt="Android 7.0+">
  <img src="https://img.shields.io/badge/Kotlin-2.4-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin 2.4">
  <img src="https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4?logo=jetpackcompose&logoColor=white" alt="Jetpack Compose">
  <img src="https://img.shields.io/badge/AI-MediaPipe%20on--device-0097A7" alt="MediaPipe on-device">
  <img src="https://img.shields.io/badge/license-Apache%202.0-blue" alt="Apache License 2.0">
  <img src="https://img.shields.io/badge/version-2.0.0-brightgreen" alt="Version 2.0.0">
</p>

<a id="agenda"></a>

<p align="center">
  <a href="#s1">How to use it</a> 路
  <a href="#s2">Features</a> 路
  <a href="#s3">First launch</a> 路
  <a href="#s4">Inside the app</a> 路
  <a href="#s5">Pose library</a> 路
  <a href="#s6">Pipeline</a><br>
  <a href="#s7">Detection checks</a> 路
  <a href="#s8">Scoring</a> 路
  <a href="#s9">Camera modes</a> 路
  <a href="#s10">Performance</a> 路
  <a href="#s11">Privacy</a> 路
  <a href="#s12">Get started</a> 路
  <a href="#appendix">Developer appendix</a>
</p>

---

<a id="s1"></a>

<p align="center">
  <img src="docs/slide-01-how.svg" alt="Three steps: pick a pose, match it with live coaching, then capture." width="100%">
</p>

<details>
<summary><b>Speaker notes</b></summary>

1. Open **Poses**, choose a guide and tap **Try This Pose**.
2. Line yourself up and follow the one cue on screen.
3. Tap the shutter, set a timer, or turn on **Auto** and hold still.

</details>

<p align="center">
  <a href="#s0">鈼€ Previous</a> &nbsp;&nbsp; <a href="#agenda">Agenda</a> &nbsp;&nbsp; <a href="#s2">Next 鈻�</a>
</p>

---

<a id="s2"></a>

<p align="center">
  <img src="docs/slide-02-features.svg" alt="Features: live coaching, 36 poses, custom poses, hands-free capture, camera controls, couple and group scoring, voice guidance in 6 languages, private gallery, Shot Lists and photographer assist." width="100%">
</p>

<details>
<summary><b>Speaker notes</b></summary>

| Area | Detail |
|---|---|
| Guide overlay | Skeleton, silhouette or joint points; drag, resize, mirror and fade |
| Camera controls | Tap-to-focus, exposure slider (when supported), `4:3` / `16:9` / `1:1` mask + center crop, Quick Pose Carousel |
| Auto-capture & gesture | Threshold 65鈥�95% (default 82), hold 0.8鈥�4.0 s (default 1.6); optional raised-wrist hand trigger (1.5 s hold, off for raised-wrist poses) |
| Timer | 3, 5, 10 s or custom up to 30 s, cancellable mid-countdown |
| Multi-person scoring | Left-to-right pairing, corner brackets, per-person `%` pills and one tip at a time for **Close Shoulder Lean (2)**, **Hand-in-Hand Lead (2)**, **Staggered Friends Triangle (3)** and **Celebration Huddle (3)** |
| Save Pose & Shot Lists | Capture custom guides directly from the live camera; plan offline **Shot Lists** with progress tracking and **Reset shoot** (Room v2 migration from v1) |
| Burst Picker & Compare | Collapse bursts by group ID, **Mark Best** transactionally, bulk-delete runner-ups, and compare photos side-by-side against the pose guide |
| Multilingual voice | Offline cues in `en-US`, `en-GB`, `en-IN`, `ta-IN`, `hi-IN`, `es-ES`, `fr-FR` and `de-DE`, direct TTS voice-pack download launcher, and coordinated English text + voice fallback |
| Appearance | Dark, light or system theme with three accent colours |

</details>

<p align="center">
  <a href="#s1">鈼€ Previous</a> &nbsp;&nbsp; <a href="#agenda">Agenda</a> &nbsp;&nbsp; <a href="#s3">Next 鈻�</a>
</p>

---

<a id="s3"></a>

<p align="center">
  <img src="docs/slide-03-welcome.png" alt="Onboarding screens: discover poses, get live guidance, capture better photos." width="100%">
</p>

<details>
<summary><b>Speaker notes</b></summary>

A three-screen introduction covers pose discovery, live guidance and capture. It can be skipped.

</details>

<p align="center">
  <a href="#s2">鈼€ Previous</a> &nbsp;&nbsp; <a href="#agenda">Agenda</a> &nbsp;&nbsp; <a href="#s4">Next 鈻�</a>
</p>

---

<a id="s4"></a>

<p align="center">
  <img src="docs/slide-04-app.png" alt="App screens: home, smart recommendations and pose categories." width="100%">
</p>

<details>
<summary><b>Speaker notes</b></summary>

Home brings together the camera, favourites, recents, custom poses, the gallery and recommendations for your setting. The library adds search and filters.

</details>

<p align="center">
  <a href="#s3">鈼€ Previous</a> &nbsp;&nbsp; <a href="#agenda">Agenda</a> &nbsp;&nbsp; <a href="#s5">Next 鈻�</a>
</p>

---

<a id="s5"></a>

<p align="center">
  <img src="docs/slide-05-library.svg" alt="The pose library: 36 starter poses, two in each of 18 categories." width="100%">
</p>

<details>
<summary><b>All 36 poses</b></summary>

| Category | Poses |
|---|---|
| Casual | Relaxed Pocket Stand, Easy Cross-Arm Chill |
| Cinematic | Over-the-Shoulder Glance, Horizon Look-Away |
| Street | Jacket Collar Adjust, Crosswalk Confident Stance |
| Fashion | Editorial Hip Pop, High-Fashion Double Frame |
| Portrait | Soft Hand-Near-Chin, Classic Three-Quarter |
| Sitting | Cafe Forward Lean, Bench Side-Crossed Sit |
| Standing | Triangle Arm Stand, Crossed-Ankle Poise |
| Walking | Natural Mid-Stride, Walk & Look Back |
| Travel | Open Arms Vista, Scenic Explorer |
| Nature | Sunbeam Reach, Quiet Trail Pause |
| Beach | Shoreline Breeze Stand, Coastal Carefree Step |
| Traditional Indian | Graceful Namaste, Festive Drape Hold |
| Couple | Close Shoulder Lean, Hand-in-Hand Lead |
| Group | Staggered Friends Triangle, Celebration Huddle |
| Selfie | Elevated Classic Selfie, Playful Peace Sign |
| Professional | Executive Headshot, Confident Founder Pose |
| Creative | Hand Frame Portrait, Dynamic Diagonal Reach |
| Night | Neon Side Profile, Evening City Stillness |

</details>

<p align="center">
  <a href="#s4">鈼€ Previous</a> &nbsp;&nbsp; <a href="#agenda">Agenda</a> &nbsp;&nbsp; <a href="#s6">Next 鈻�</a>
</p>

---

<a id="s6"></a>

<p align="center">
  <img src="docs/slide-06-pipeline.svg" alt="Pipeline: CameraX frame, frame gate, rotate and downscale, MediaPipe, human check, temporal confirmation, mode routing and coaching." width="100%">
</p>

<details>
<summary><b>Speaker notes</b></summary>

- Analysis frames are capped at 480 px, with only one inference in flight.
- The bundled Pose Landmarker Lite model (5.8 MB) is SHA-256 checked before use.
- Live confidence thresholds: detection 0.70, presence 0.70, tracking 0.65.

</details>

<p align="center">
  <a href="#s5">鈼€ Previous</a> &nbsp;&nbsp; <a href="#agenda">Agenda</a> &nbsp;&nbsp; <a href="#s7">Next 鈻�</a>
</p>

---

<a id="s7"></a>

<p align="center">
  <img src="docs/slide-07-validation.svg" alt="Human presence checks: landmark confidence of at least 0.55, both shoulders, plausible anatomy and 2 to 3 stable frames." width="100%">
</p>

<details>
<summary><b>Speaker notes</b></summary>

- A landmark counts only if `min(visibility, presence) 鈮� 0.55`.
- Mean confidence must reach 0.62, or 0.68 on the close-up head-and-shoulders path.
- Three consecutive frames are needed (two at 7 FPS or lower). The skeleton clears as soon as tracking is lost.

</details>

<p align="center">
  <a href="#s6">鈼€ Previous</a> &nbsp;&nbsp; <a href="#agenda">Agenda</a> &nbsp;&nbsp; <a href="#s8">Next 鈻�</a>
</p>

---

<a id="s8"></a>

<p align="center">
  <img src="docs/slide-08-scoring.svg" alt="Pose score: joint angles 58 percent, relative positions 28 percent, body orientation 14 percent. Capture is ready at 82 by default." width="100%">
</p>

<details>
<summary><b>Speaker notes</b></summary>

- Detected landmarks are converted to square pixel units first, so the frame's aspect ratio does not skew angles.
- The score is smoothed over time, and a mirrored match is accepted where the pose allows it.
- **Ready to capture** also needs every required landmark and enough light.

</details>

<p align="center">
  <a href="#s7">鈼€ Previous</a> &nbsp;&nbsp; <a href="#agenda">Agenda</a> &nbsp;&nbsp; <a href="#s9">Next 鈻�</a>
</p>

---

<a id="s9"></a>

<p align="center">
  <img src="docs/slide-09-modes.svg" alt="Camera modes: Pose Coach, Photographer, Self Timer, and experimental Group mode that scores authored poses or checks framing." width="100%">
</p>

<details>
<summary><b>Speaker notes</b></summary>

| Mode | What it does |
|---|---|
| Pose Coach | Live single- or multi-person score and feedback against a reference pose |
| Photographer | Preview-aligned framing box, head and feet warnings, brightness, and a horizon level that handles a flat phone |
| Self Timer | 5 s timer by default, countdown ring, ticks, cancel button, and optional raised-wrist gesture trigger |
| Group (experimental) | For poses with authored figures, scores each person left-to-right; otherwise keeps framing-only 2鈥�4 person boxes and edge warnings |

</details>

<p align="center">
  <a href="#s8">鈼€ Previous</a> &nbsp;&nbsp; <a href="#agenda">Agenda</a> &nbsp;&nbsp; <a href="#s10">Next 鈻�</a>
</p>

---

<a id="s10"></a>

<p align="center">
  <img src="docs/slide-10-performance.svg" alt="Frame-rate caps: Performance 24, 10, 6. Balanced 14, 10, 6. Battery Saver 7, 7, 6 for normal, warm and hot." width="100%">
</p>

<details>
<summary><b>Speaker notes</b></summary>

| Setting | Normal | Warm | Hot |
|---|---:|---:|---:|
| Performance | 24 | 10 | 6 |
| Balanced (default) | 14 | 10 | 6 |
| Battery Saver | 7 | 7 | 6 |

These are upper limits, not guarantees. Multi-person scoring additionally caps frame rate at **12 FPS** (2 people) and **9 FPS** (3+ people) to stay cooler on budget phones. Thermal throttling needs Android 10 or newer. Inference uses the CPU for driver stability.

</details>

<p align="center">
  <a href="#s9">鈼€ Previous</a> &nbsp;&nbsp; <a href="#agenda">Agenda</a> &nbsp;&nbsp; <a href="#s11">Next 鈻�</a>
</p>

---

<a id="s11"></a>

<p align="center">
  <img src="docs/slide-11-privacy.svg" alt="Privacy: on-device AI, no account or uploads, minimal permissions, and in-app photos excluded from cloud backup." width="100%">
</p>

<details>
<summary><b>Speaker notes</b></summary>

- The manifest requests camera access, plus storage write access on Android 7鈥�9 only, for gallery export. No `INTERNET` permission is declared.
- A `<queries>` entry for `TTS_SERVICE` lets Settings detect installed offline voices; network-required TTS voices are skipped so coaching works in Airplane Mode.
- Photos stay in app-private storage until you export or share them.
- The `photos/` folder is excluded from automatic cloud backup. Settings and the database are still backed up.

</details>

<p align="center">
  <a href="#s10">鈼€ Previous</a> &nbsp;&nbsp; <a href="#agenda">Agenda</a> &nbsp;&nbsp; <a href="#s12">Next 鈻�</a>
</p>

---

<a id="s12"></a>

<p align="center">
  <img src="docs/slide-12-outro.svg" alt="Pose better. Capture better. Get PosePilot from Releases." width="100%">
</p>

<p align="center">
  <a href="#s11">鈼€ Previous</a> &nbsp;&nbsp; <a href="#agenda">Agenda</a> &nbsp;&nbsp; <a href="#s0">Start again 鈫�</a>
</p>

---

<a id="appendix"></a>

## Developer appendix

### Install

1. Download `app-debug.apk` from [**Releases**](https://github.com/2009skvgamerz/Posepilot-AI/releases).
2. Open it on an Android 7.0 or newer phone and allow installation from that source.
3. Launch PosePilot and grant camera access.

> [!IMPORTANT]
> Upgrading from **1.0.0** needs a one-time uninstall, because it was signed with a temporary key. Export your photos first: uninstalling deletes the in-app gallery, custom poses and favourites. From **2.0.0** onwards, updates install normally.

### Build from source

You need JDK 17 and Android SDK 37.

```bash
git clone https://github.com/2009skvgamerz/Posepilot-AI.git
cd Posepilot-AI

# one-time local debug key (git-ignored, never commit it)
keytool -genkeypair -keystore debug.keystore \
  -storepass android -keypass android -alias androiddebugkey \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -dname "CN=Android Debug,O=Android,C=US"

./gradlew :app:assembleDebug        # build the APK
./gradlew :app:testDebugUnitTest    # run the tests
```

No API key or `.env` file is required.

<details>
<summary><b>Signing a release build</b></summary>

Set `KEYSTORE_PATH`, `STORE_PASSWORD` and `KEY_PASSWORD`, with a key alias of `upload`, then run `./gradlew :app:assembleRelease`. Keep the keystore backed up and outside the repository.

</details>

### Publish an APK

Open **Actions 鈫� Build and publish APK 鈫� Run workflow**. Leave `release_tag` empty for a downloadable artifact. With a tag, the workflow builds **the code at that tag** and attaches the APK to its release, so tag the commit you want to ship.

Configure the persistent signing key and GitHub Actions settings once by following [Android APK signing setup](docs/android-apk-signing.md). The workflow keeps the existing `posepilot-debug-apk` artifact and verifies the APK's signer on every build.

### Project structure

```text
app/src/main/java/com/example/
鈹溾攢鈹€ ai/          Detector engine, model verification, voice coach
鈹溾攢鈹€ camera/      CameraX preview, capture and analysis
鈹溾攢鈹€ core/        App configuration and dependency container
鈹溾攢鈹€ data/        Room, DataStore, repositories, starter poses
鈹溾攢鈹€ domain/
鈹�   鈹溾攢鈹€ coaching/        Instructions and auto-capture
鈹�   鈹溾攢鈹€ gallery/         Best-shot scoring
鈹�   鈹溾攢鈹€ matching/        Validation, matching, coordinate mapping
鈹�   鈹溾攢鈹€ model/           Shared models
鈹�   鈹溾攢鈹€ photography/     Composition, horizon, group framing
鈹�   鈹斺攢鈹€ recommendation/  Pose suggestions
鈹斺攢鈹€ ui/          Compose screens, components, theme, ViewModels
```

### Tech stack

| Layer | Technology |
|---|---|
| Language and UI | Kotlin 2.4.21, Jetpack Compose, Material 3, Navigation Compose |
| Camera | CameraX 1.5.0 |
| AI | MediaPipe Tasks Vision 0.10.35 |
| Storage | Room 2.7.0, DataStore, Moshi |
| Images | Coil 2.7.0 |
| Build | Android Gradle Plugin 9.1.1, Gradle 9.3.1, compile/target SDK 37, min SDK 24 |

### Testing

The repository contains 98 unit and Robolectric tests across 16 suites (including a Room v1 鈫� v2 schema migration test). Before each release, also check on real phones:

- [ ] Installing over the previous release keeps photos, custom poses, favourites and Shot Lists
- [ ] Everything works in Airplane Mode, including offline voice coaching and countdown cues
- [ ] Tap-to-focus, exposure slider, and `4:3` / `16:9` / `1:1` saved crops match the viewfinder mask on front and rear cameras
- [ ] Raised-wrist gesture shutter stays off on raised-wrist poses (Sunbeam Reach, Celebration Huddle, Hand Frame Portrait, Dynamic Diagonal Reach)
- [ ] Burst Picker marks only one best photo per burst and Compare hides cleanly when a pose is deleted
- [ ] Live-camera Save Pose and Shot Lists work offline, including Reset shoot
- [ ] Couple (2) and Group (3) poses track left-to-right on front and rear cameras without overheating
- [ ] Language selector shows accurate Ready / Download status and opens Android TTS voice downloads

### Known limitations

- Spoken coaching and short camera cues are localized in 6 base languages (`en`, `ta`, `hi`, `es`, `fr`, `de`); non-English phrasing still needs native-speaker review. Full app UI remains English.
- Custom poses captured from the camera or imported from photos are single-person guides.
- Version 1.0.0 was signed with a temporary key, so upgrading from it needs a one-time reinstall.
- Several camera, import, TTS voice-pack, and export behaviours still need verification on physical devices (see the checklist above).

### Contributing

Issues and pull requests are welcome. Run the tests first, and do not attach photos of people to the repository.

### License

Copyright 2026 Keerthivasan. Licensed under the [Apache License 2.0](LICENSE). Bundled fonts and other components are listed in [third-party notices](THIRD_PARTY_NOTICES.md).

