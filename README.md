# 🪢 HappyJumping

A fun, kid-friendly Android app that helps children practice **jump rope**.
Point the **rear camera** at the child and HappyJumping uses an **on-device,
offline pose model** to detect the jumping motion and **count jumps** in real
time — with goals, stars, and encouraging feedback.

> **Status:** in active development. Core feature: camera + on-device pose
> detection + jump counting.

## Features

- 📷 Real-time jump counting via the camera (no internet required)
- 🧍 On-device pose detection — works fully offline, privacy-friendly
- ⏱️ Session duration and jumps-per-minute
- 🎯 Daily goals, ⭐ stars, and achievements to keep kids motivated
- 🦴 Live skeleton overlay and a gentle "step back so I can see you" prompt

## How it works

CameraX feeds frames to **MediaPipe Pose Landmarker** (Tasks API, `lite` model,
GPU delegate, live-stream mode). A pure-Kotlin pipeline normalizes the body's
vertical position (by torso length), smooths it (EMA), and counts reps with a
**hysteresis state machine** + refractory period. See the
[design spec](docs/superpowers/specs/2026-05-30-happyjumping-design.md) and the
model research summary it links to.

Why this model? It's the only option that is **fully open (Apache-2.0 SDK +
CC-BY model), fully offline, and free of Google Play Services** — ideal for an
open-source, privacy-respecting kids' app.

## Tech stack

Kotlin · Jetpack Compose · CameraX · MediaPipe Tasks Vision · MVVM ·
Navigation3 · Room · DataStore · min SDK 29 (Android 10+).

## Build

```bash
./gradlew assembleDebug          # build debug APK
./gradlew testDebugUnitTest      # run unit tests
./gradlew lintDebug              # static analysis
android run                      # deploy to a connected device/emulator
```

Requires JDK 17 and the Android SDK (compile SDK 36).

## Development

This project is developed test-first (TDD) with the help of AI coding agents.
**[`AGENTS.md`](AGENTS.md)** is the single source of truth for contribution
conventions and harness rules (`CLAUDE.md` / `CODEX.md` symlink to it).

## License

[Apache License 2.0](LICENSE). The bundled pose model is licensed CC-BY 4.0 by
Google — see [`NOTICE`](NOTICE) for attribution.
