# HappyJumping — Kids' Jump Rope Counter (Design Spec)

**Date:** 2026-05-30
**Status:** Approved (autonomous goal-driven build)

## 1. Purpose

An Android app that helps children practice jump rope (skipping). It uses the
device camera plus an **on-device, offline** pose model to detect the jumping
motion and count jumps in real time. Designed to be fun and encouraging for
kids (gamification), and shipped as a standard open-source project.

## 2. Scope (agreed)

- **Functionality:** counting **+ gamification** — real-time count, session
  duration/rate, history, daily goals, stars/achievements.
- **Min SDK:** API 29 (Android 10+); `targetSdk`/`compileSdk` 36.
- **Camera:** **rear camera primary**, front camera as an optional toggle.
- **Model approach:** decided by research (below).
- **Development method:** **TDD** throughout.
- **Language/stack:** Kotlin, Jetpack Compose, CameraX, MVVM, Navigation3.

## 3. Model research conclusion

Surveyed open/free on-device options (ML Kit Pose, MediaPipe Pose Landmarker,
MoveNet TFLite, BlazePose standalone, RepNet / rep-counting models).

**Decision: MediaPipe Pose Landmarker (Tasks API), `pose_landmarker_lite`
model, GPU delegate, `LIVE_STREAM` mode, fed by CameraX.**

Rationale:
- **Fully open + offline:** SDK is Apache-2.0, model is CC-BY 4.0, bundled in
  `assets/`. No proprietary binary, **no Google Play Services dependency**.
  This is the decisive advantage over ML Kit (free but closed-source, beta).
- **Robust for the use case:** BlazePose GHUM is trained for full-body fitness;
  handles partial-frame and motion well. 33 landmarks give signal redundancy.
- **Real-time on API-29 mid-range:** Lite model ~3 MB, ~25–30 fps with GPU.
- **Good integration path:** official CameraX Android sample to adapt.

Secondary / fallback: **MoveNet Lightning TFLite** (Apache-2.0, 17 keypoints,
leanest) if MediaPipe proves problematic on target devices.

Not adopted: ML Kit Pose (closed-source/beta), RepNet (no real-time on-device
build). **No pretrained "jump-rope model" exists worth adopting** — the proven
pattern is *pose model + vertical-oscillation counting algorithm*.

Model URL:
`https://storage.googleapis.com/mediapipe-models/pose_landmarker/pose_landmarker_lite/float16/latest/pose_landmarker_lite.task`

Gradle: `com.google.mediapipe:tasks-vision` (Maven Central) + CameraX
(`camera-camera2`, `camera-lifecycle`, `camera-view`).

## 4. Counting algorithm

Track a **smoothed, normalized vertical body position** and count reps with a
**hysteresis state machine** (not naive peak detection).

- **Signal:** vertical center from left+right hip landmarks (MediaPipe indices
  23, 24), optionally blended with shoulders (11, 12).
- **Normalization:** divide by torso length (shoulder↔hip distance) so the
  signal is invariant to the child's height and camera distance. (Image y grows
  downward; "up" = decreasing y.)
- **Smoothing:** exponential moving average (α ≈ 0.3–0.5).
- **State machine:** adaptive rolling min/max define an amplitude band; two
  thresholds with a gap (hysteresis) — rise past the upper threshold → `HIGH`,
  fall past the lower threshold → `LOW`. Count **one rep per completed cycle**
  (on the chosen transition). Require minimum amplitude (≈0.3 × torso height) to
  "arm" counting so standing still is ignored.
- **Refractory period:** lock out ~150–250 ms between counts (jumps cap ≈3–4 Hz)
  to kill high-frequency noise.
- **Robustness:** gate on landmark visibility; if hips are not visible for N
  frames, pause counting and prompt the child to step back into frame.

## 5. Architecture

```
CameraX (rear, toggle front)
  → PoseDetector            (MediaPipe wrapper, LIVE_STREAM callback)   [Android]
  → JumpCounter             (pure Kotlin state machine)                 [pure — TDD core]
  → JumpSessionViewModel    (StateFlow: count / duration / status)      [Android]
  → Compose UI              (preview + big counter + skeleton + feedback)
  → SessionRepository       (Room: history)  +  GoalsStore (DataStore)  [Android]
```

**Module boundaries (key for testability):**
- `JumpCounter` consumes only *(normalized signal value, visibility)* per frame
  and emits *(count, state)*. No Android dependency → unit-tested by feeding
  synthetic signal sequences (sine waves, noise, dropouts) and asserting counts.
- `PoseDetector` is behind an interface so the ViewModel can be tested with a
  fake emitter.
- Signal extraction/normalization (`PoseSignal`) is pure Kotlin and unit-tested.

## 6. Features (counting + gamification)

- Real-time count, session duration and jumps/min, skeleton overlay on preview.
- "Step back" prompt when the body isn't fully in frame.
- History (Room): per session count/duration/date, plus simple stats.
- Gamification: daily goal, stars/achievements on reaching goals, big kid-
  friendly typography, bright feedback, optional sound.

## 7. Engineering & AI-coding standards

- Standard OSS Android project: Gradle Kotlin DSL + version catalog, `LICENSE`
  (Apache-2.0), `NOTICE` (MediaPipe model CC-BY attribution), `README`,
  `.gitignore`, GitHub Actions CI (build + unit test + detekt).
- **`AGENTS.md` is the single source of truth** for AI coding agents.
  `CLAUDE.md` and `CODEX.md` are **symlinks** to `AGENTS.md`.
- **Harness constraints** (in `AGENTS.md` + `.claude/settings.json` hooks):
  - TDD mandatory: write a failing test before implementation code.
  - Pure logic (`JumpCounter`, `PoseSignal`, stats) MUST have unit tests.
  - Keep model/camera code decoupled from business logic.
  - `./gradlew test` and detekt must pass before work is considered done.

## 8. Testing strategy (TDD)

- **Unit (JVM, fast):** `JumpCounter`, `PoseSignal` normalization, smoothing,
  stats, gamification rules. Drive with synthetic data.
- **ViewModel:** with a fake `PoseDetector` emitting scripted landmark streams.
- **Instrumented (later/optional):** Compose UI smoke tests; camera/model paths
  validated manually on device (fps, accuracy) since they need real hardware.

## 9. Out of scope (YAGNI)

Multi-person, cloud sync/accounts, leaderboards, video recording/export,
wearable companion. Can revisit after core feature is proven.
