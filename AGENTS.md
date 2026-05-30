# AGENTS.md

> **Single source of truth for AI coding agents** working in this repository.
> `CLAUDE.md` and `CODEX.md` are symlinks to this file. Edit this file only.

## Project

**HappyJumping** — an Android app that helps **children** practice jump rope.
It uses the **rear camera + an on-device, offline pose model** to detect the
jumping motion and **count jumps** in real time, with kid-friendly gamification.

- Stack: **Kotlin, Jetpack Compose, CameraX, MVVM, Navigation3**.
- Min SDK **29** (Android 10+), compile/target SDK **36**, JDK **17**, AGP 9.
- Pose model: **MediaPipe Pose Landmarker (Tasks API)**, `pose_landmarker_lite`,
  GPU delegate, `LIVE_STREAM`. Apache-2.0 SDK, CC-BY model, **fully offline, no
  Play Services**. Design rationale: `docs/superpowers/specs/2026-05-30-happyjumping-design.md`.

## Architecture (respect these boundaries)

```
CameraX → PoseDetector (MediaPipe wrapper) → PoseSignal (pure) → JumpCounter (pure)
        → JumpSessionViewModel (StateFlow) → Compose UI
        → SessionRepository (Room) + GoalsStore (DataStore)
```

- `JumpCounter` and `PoseSignal` are **pure Kotlin, zero Android imports**. They
  live in `app/src/main/java/.../core/`. This is the TDD core.
- `PoseDetector` is an **interface**; the MediaPipe implementation is one impl.
  ViewModels depend on the interface so they can be tested with a fake.
- **Never** put counting/threshold logic inside camera or Compose code.

## Non-negotiable rules (HARNESS)

1. **TDD is mandatory.** For any feature or bugfix in pure logic: write a
   **failing test first** (red), then the minimum code to pass (green), then
   refactor. Commits that add pure logic without tests will be rejected by the
   pre-stop gate.
2. **Pure logic must be unit-tested.** `core/` classes require JVM unit tests in
   `app/src/test/`. Drive them with synthetic data (sine waves, noise, dropped
   frames), never with real camera input.
3. **Keep the model/camera layer decoupled** from business logic (see
   Architecture). Business rules go in `core/`.
4. **Quality gates must pass before claiming done:**
   `./gradlew testDebugUnitTest lintDebug` must be green.
5. **Don't break offline/open guarantees:** no dependency that requires Google
   Play Services for pose detection; no network call at inference time.
6. **Update this file** when conventions change or you learn something future
   agents need (model quirks, device fps, threshold tuning).

## Commands

```bash
./gradlew testDebugUnitTest        # fast JVM unit tests (the TDD loop)
./gradlew lintDebug                # static analysis (Android Lint)
./gradlew assembleDebug            # build the APK
./gradlew connectedDebugAndroidTest # instrumented tests (needs device/emulator)
```

`android run`, `android screen`, `adb` are available for on-device verification.

## Conventions

- Package root: `com.example.happyjumping`. Sub-packages: `core` (pure logic),
  `pose` (detector interface + MediaPipe impl), `camera`, `ui`, `data`, `theme`.
- 2-space indentation (matches generated scaffold). Compose for all UI.
- UI state via sealed `*UiState` + `StateFlow` (see existing `MainScreen`).
- Kid-friendly UI: large typography, high-contrast bright colors, minimal text,
  immediate positive feedback.
- Licensing: keep `NOTICE` updated for any CC-BY / attribution-required asset
  (the MediaPipe model).

## Build learnings (keep current)

- **No Room/KSP:** KSP has no release matching Kotlin 2.3.20 in this toolchain,
  so Room codegen breaks. Persistence uses **DataStore Preferences +
  kotlinx.serialization** (`DataStoreSessionRepository`). Don't reintroduce Room
  until a matching KSP exists.
- **Pose delegate defaults to CPU.** The GPU (GL) delegate fails inference on
  some GL stacks (emulators, flaky drivers) with `GL_INVALID_ENUM`, and the
  failure surfaces per-frame — not at creation — so a creation-time try/catch
  can't catch it. The Lite model runs real-time on CPU. Pass `preferGpu = true`
  to `MediaPipePoseDetector` to opt in on known-good hardware.
- **CameraX `ProcessCameraProvider.awaitInstance` is not in 1.6.1** here — use
  `getInstance(context)` + `addListener(..., ContextCompat.getMainExecutor())`.
- **ImageAnalysis output is RGBA_8888** so `ImageProxy.toBitmap()` works directly
  for MediaPipe `BitmapImageBuilder`.
- The pose `.task` model is **downloaded at build time** (`downloadPoseModel`
  task) into `assets/`, not committed.
- The skeleton overlay is decorative (no rotation/aspect correction); counting
  relies on the precise normalized signal, not overlay coordinates.
- On-device fps/accuracy must be validated on **real hardware** — unit tests
  cover the pure counting pipeline only.
- **Release versioning:** `versionName`/`versionCode` are overridable via
  `-PversionName=` / `-PversionCode=` (the release workflow injects them from the
  git tag / run number); they fall back to `"1.0"` / `1` for local/CI builds.
- **Release outputs are per-ABI split APKs** (`app-arm64-v8a-release.apk`,
  `app-x86_64-release.apk`) under `app/build/outputs/apk/release/`; no universal
  APK is produced. ABI splits and the `-Pabi` slim-build override are mutually
  exclusive: passing `-Pabi` (e.g. `-Pabi=x86_64`) disables splits and builds a
  single APK via `ndk.abiFilters`, while omitting it enables `splits.abi` to emit
  one APK per ABI. AGP 9 forbids `ndk.abiFilters` and `splits.abi.include` from
  both being set at once.
- **Release signing is conditional:** it activates only when
  `ANDROID_RELEASE_KEYSTORE_PATH` (+ `ANDROID_RELEASE_STORE_PASSWORD` /
  `ANDROID_RELEASE_KEY_PASSWORD`) are set; otherwise the release build is
  unsigned. Secrets live in the GitHub `release` Environment; the keystore comes
  from the `hanklzl/musicfree-android-signing` repo and is never committed.

## Counting algorithm (summary — full detail in the spec)

Normalized hip-vertical signal → EMA smoothing → hysteresis state machine with
adaptive thresholds + refractory period. Gate on landmark visibility; pause and
prompt when the child isn't fully in frame.
