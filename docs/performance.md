# PosePilot Performance Log (v3.0 Phase 1)

This log tracks budget-phone performance before and after **v3.0 Phase 1** optimizations (R8 release build, capped preview resolution, race-free reusable analysis bitmap pool, lite 320px analysis mode, adaptive Auto-FPS governor, and lazy TTS startup).

> **Important:** Real-device numbers below (`TBD`) must be measured on a physical **3–4 GB RAM Android phone**. Build-host measurements cannot substitute for physical camera hardware, thermal behavior, or MediaPipe JNI latency.

## Comparison Table (3–4 GB RAM Phone)

| Metric | v2.0.0 Baseline (Debug APK) | v3.0 Phase 1 (R8 Release APK) | Target | Status |
| :--- | :--- | :--- | :--- | :--- |
| APK Size | **76 MB** (measured on build host `.build-outputs/app-debug.apk`) | `TBD` (build via `release-apk.yml`) | Smaller than v2.0.0 | Pending CI release build |
| Camera open → first preview | `TBD — measure on phone` | `TBD — measure on phone` | ≥ 25% faster | Pending phone test |
| Average pose inference time | `TBD — measure on phone` | `TBD — measure on phone` | ≤ baseline | Pending phone test |
| Memory (PSS) after 5 min Camera | `TBD — measure on phone` | `TBD — measure on phone` | ≤ baseline | Pending phone test |
| Signing cert SHA-256 prefix | `76e6932e774f` | `TBD` (verified by `release-apk.yml`) | Must start `76e6932e774f` | Pending CI release build |

## Build-Host Phase 1 Summary

What changed in Phase 1 to speed up budget Android phones:

1. **R8 release build enabled** (`isMinifyEnabled = true`, `isShrinkResources = true`) with strengthened keep rules for MediaPipe, protobuf, Moshi, and Room.
2. **Preview resolution capped separately from ImageCapture**: Preview targets `1440×1080` (4:3) while saved photos stay at `HIGHEST_AVAILABLE_STRATEGY` maximum quality.
3. **Race-free double-buffered analysis bitmap pool**: Replaces two `Bitmap.createBitmap(...)` allocations per analyzed frame with reusable slots tracked by `BitmapSlotTracker`. A slot leased to MediaPipe is never overwritten or recycled until MediaPipe completes reading it.
4. **Adaptive Auto-FPS Governor**: Tracks a rolling 8-frame window of real inference durations alongside thermal state and `PerformanceMode`, stepping down smoothly with hysteresis and displaying a subtle **Lite speed** badge only when throttling is active.
5. **Lite analysis resolution (320px)**: Automatically active in `Battery Saver` and toggleable in Settings (`Lite Analysis Resolution (320px)`).
6. **Lazy TextToSpeech initialization**: Defers Android TTS binder startup until voice guidance is turned on, Settings refreshes voice packs, or speech is requested.

## How to Measure on Your 3–4 GB Phone

1. **Baseline (v2.0.0):**
   - Note the installed APK file size from Settings → Apps → PosePilot (or download size).
   - Cold-launch PosePilot and use a stopwatch (or screen recording) from tapping the Camera button to seeing the live camera preview.
   - Keep Camera open for **5 minutes** in Pose Coach mode (with a pose selected) and note smoothness, warmth, and Settings → Memory (or `adb shell dumpsys meminfo com.aistudio.posepilot.kvrxmp` if connected to a PC).
2. **After installing v3.0 Phase 1 R8 Release APK:**
   - Install **over** v2.0.0 without uninstalling (verifies the signing key matches `76e6932e774f...` and old data stays intact).
   - Repeat the exact same timing and 5-minute Camera check, and record the numbers above.
   - Confirm R8 keep rules on real hardware by testing:
     - Live single-person and couple/group pose detection
     - Tamil voice guidance (Settings → Language + Test Voice + Camera voice toggle)
     - Custom pose photo import and camera save (verifies Moshi JSON save/reload)
     - Gallery opening, burst compare, and Shot Lists
