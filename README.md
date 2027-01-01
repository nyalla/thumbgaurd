# ThumbGuard AI

An offline, on-device Android app that monitors the front or rear camera in real time to detect when a thumb stays near the mouth and triggers an immediate **sound, vibration, and visual alert**.

All processing runs locally using MediaPipe Vision tasks and CameraX. Network permissions (`INTERNET`, `ACCESS_NETWORK_STATE`) are explicitly stripped from the manifest, and backups are disabled.

---

## Features

- **Real-time thumb-near-mouth detection** — Tracks both hands (`hand_landmarker.task`) and the face (`face_landmarker.task`) on the front camera using MediaPipe Tasks Vision (`0.10.20`).
- **Aspect-ratio–accurate normalized distance** — Measures thumb tip (landmark `4`) to mouth center (midpoint of inner lips `13` and `14`), divided by cheek-to-cheek face width (`234` to `454`) in pixel space so detection stays consistent regardless of camera distance or aspect ratio.
- **Dwell timer with flicker grace period** — Requires the thumb to stay within the threshold for `2.0 s` before firing, with a `350 ms` grace period so brief occlusion or dropped hand landmarks do not reset the timer or double-count an episode.
- **Multi-modal alerts (`AlertManager`)**
  - Looping audio alert from `app/src/main/assets/sos.mp3` (using `USAGE_ALARM` audio attributes).
  - Repeating haptic vibration pattern (API 26+ `VibrationEffect`).
  - Red preview border, status pill (`ALERT`), progress bar, and `"Move thumb away from mouth"` banner overlay.
  - Alerts start once the dwell time is reached and stop automatically when the thumb moves away (after the grace period), monitoring stops, or the app moves to the background.
- **Front / rear camera toggle** — Tap the **Front / Rear** button in the top-right corner of the preview to switch cameras seamlessly (even while monitoring, preserving the event count). Overlay mirroring adjusts automatically (`mirrored` for front, unmirrored for rear), and the choice is persisted.
- **Visual overlay (`OverlayView`)** — Displays DPI-scaled dots for mouth and thumb tip(s) aligned with the active camera preview, a dashed threshold ring around the mouth sized to the active sensitivity, and a connecting line when near or alerting.
- **Live configurable controls (persisted in `SharedPreferences`)**
  - **Sound** toggle chip
  - **Vibrate** toggle chip
  - **Sensitivity** selector (`Tight` `0.10` / `Balanced` `0.16` / `Early` `0.22`) — takes effect immediately without restarting the camera
- **Adaptive app icon** — Vector launcher icon with gradient background, foreground shield mark, and Android 13+ monochrome icon.
- **Foreground-only & privacy-first** — Monitoring stops automatically in `onStop()`; no camera frames are saved or transmitted; `allowBackup="false"`.

---

## How Detection Works

```text
Front Camera (CameraX, 4:3 ~640×480 RGBA)
        │
        ▼
FrameAnalyzer (single background thread, monotonic VIDEO timestamps)
  ├── Rotate frame upright → MediaPipe FaceLandmarker (1 face)
  └── Rotate frame upright → MediaPipe HandLandmarker (up to 2 hands)
        │
        ▼
ThumbDetectionEngine
  ├── d = distance(thumbTip[4], midpoint(lip[13], lip[14])) / distance(cheek[234], cheek[454])
  ├── Near when d < threshold
  ├── Grace window (350 ms) bridges brief landmark flicker
  └── Dwell timer (2000 ms) → active = true, newEvent = true (once per episode)
        │
        ├── OverlayView (mouth ring, connecting line, mirrored dots)
        ├── MainActivity UI (status pill, progress bar, distance/threshold/events, alert banner)
        └── AlertManager (sos.mp3 loop + vibration)
```

### Sensitivity Presets

| Preset | Threshold (`distance / faceWidth`) | Behavior |
|---|---|---|
| **Tight** | `0.10` | Triggers only when the thumb is very close to the center of the lips |
| **Balanced** *(default)* | `0.16` | Good everyday balance for thumb-near-mouth detection |
| **Early** | `0.22` | Triggers sooner as the thumb approaches the mouth area |

Default timing parameters live in `DetectionConfig`:
- `threshold = 0.16f`
- `dwellMs = 2000L` (2 seconds)
- `graceMs = 350L` (350 ms flicker tolerance)
- `usePixels = true` (corrects for non-square frame aspect ratios)

---

## Assets & ML Models

Place assets inside `app/src/main/assets/`:

| File | Status | Notes |
|---|---|---|
| `sos.mp3` | Included in repo | Alert sound played when a thumb-at-mouth event is active (uncompressed via `noCompress`). |
| `face_landmarker.task` | Auto-downloaded at build time | Downloaded from Google MediaPipe if missing during `preBuild`. |
| `hand_landmarker.task` | Auto-downloaded at build time | Downloaded from Google MediaPipe if missing during `preBuild`. |

For **offline builds**, download `face_landmarker.task` and `hand_landmarker.task` manually from the MediaPipe Model Garden into `app/src/main/assets/` before running Gradle.

---

## Project Structure

```text
app/
├── build.gradle.kts                    # SDK 26–35, deps, fetchModels task, noCompress(task, mp3)
└── src/
    ├── main/
    │   ├── AndroidManifest.xml         # CAMERA + VIBRATE, strips INTERNET/ACCESS_NETWORK_STATE
    │   ├── assets/
    │   │   └── sos.mp3                 # Alert audio
    │   ├── java/com/thumbguard/ai/
    │   │   ├── MainActivity.kt         # UI, permissions, preferences, alert/status orchestration
    │   │   ├── OverlayView.kt          # Mirrored mouth ring, connecting line, and landmark dots
    │   │   ├── alert/
    │   │   │   └── AlertManager.kt     # MediaPlayer (sos.mp3) + Vibrator lifecycle wrapper
    │   │   ├── camera/
    │   │   │   ├── CameraManager.kt    # CameraX lifecycle & single-thread analysis executor
    │   │   │   └── FrameAnalyzer.kt    # Bitmap rotation/recycling, MediaPipe inference, result mapping
    │   │   └── detection/
    │   │       ├── Landmarkers.kt      # FaceLandmarker & HandLandmarker VIDEO-mode wrappers
    │   │       └── ThumbDetectionEngine.kt  # Normalized distance, grace period, dwell timer
    │   └── res/
    │       ├── drawable/               # Adaptive icon layers & pill/banner shapes
    │       ├── layout/activity_main.xml
    │       ├── mipmap-anydpi-v26/      # Adaptive launcher icon configs
    │       ├── values/                 # colors.xml, strings.xml, themes.xml
    │       └── xml/data_rules.xml      # Excludes all app data from backup/transfer
    └── test/java/com/thumbguard/ai/
        └── ThumbDetectionEngineTest.kt # Unit tests for distance, dwell, grace, and threshold
```

---

## Build & Run

### Requirements
- **JDK 17**
- **Gradle 8.9** (or Android Studio Ladybug / newer with Android SDK 35)
- **Device**: Android 8.0+ (`minSdk = 26`) with a front-facing camera

### Build locally
```bash
# Run unit tests and assemble debug APK
gradle testDebugUnitTest assembleDebug
```
Output APK:
```text
app/build/outputs/apk/debug/app-debug.apk
```

### Build via GitHub Actions
Every push triggers `.github/workflows/build.yml` (`ubuntu-latest`, Temurin JDK 17, Gradle 8.9), which runs `gradle testDebugUnitTest assembleDebug` and uploads `thumbguard-debug` as a workflow artifact containing `app-debug.apk`.

---

## Testing

Unit tests in `ThumbDetectionEngineTest` cover:
- Holding near mouth fires exactly one event per episode
- Short touches below `dwellMs` are ignored
- Strict exclusive threshold (`distance == threshold` does not trigger)
- Missing face/hand (`null`) handling
- Brief missed frames within `graceMs` keep the timer alive
- Longer missed frames (`>= graceMs`) reset the timer and active state
- `graceMs = 0` resets immediately
- Second episodes fire cleanly after leaving the mouth
- Dwell `progress` tracking (`0f..1f`) and reset
- `normalizedDistance` aspect-free scaling and zero-width protection
- Live `setThreshold` updates

---

## Privacy & Permissions

- `CAMERA` — Required at runtime to analyze the front camera feed in memory.
- `VIBRATE` — Normal permission used for haptic alerts when enabled.
- `INTERNET` and `ACCESS_NETWORK_STATE` — Explicitly removed via `tools:node="remove"`.
- No frames, landmarks, or event logs leave the device or persist after closing the app.

---

## Troubleshooting

- **No face detected:** Ensure the face is well lit and centered in the front camera preview.
- **No sound on alert:** Verify the **Sound** chip is checked and the device **Alarm volume** is turned up (`AlertManager` uses `USAGE_ALARM`).
- **False alarms or missed triggers:** Switch between **Tight** (`0.10`), **Balanced** (`0.16`), and **Early** (`0.22`) sensitivity while watching the dashed target ring around the mouth.
- **Offline build fails on `fetchModels`:** Download `face_landmarker.task` and `hand_landmarker.task` manually into `app/src/main/assets/`.
- **App stops monitoring when minimized:** By design, monitoring is foreground-only and stops in `onStop()`.
