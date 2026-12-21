# Loci: remember by place

<p align="center"><img src="docs/demo.gif" alt="Loci running in the PICO emulator" width="720"></p>

![Kotlin](https://img.shields.io/badge/Kotlin-2.1-7F52FF?logo=kotlin&logoColor=white)
![PICO Spatial SDK](https://img.shields.io/badge/PICO%20Spatial%20SDK-6.3.4-1f6feb)
![Tests](https://img.shields.io/badge/core%20tests-68%20passing-2ea44f)
![License](https://img.shields.io/badge/license-MIT-blue)

Loci is a memory-palace app for PICO headsets. Pick a topic and its concepts float around you as panels with 3D markers, linked to related ideas. Look around, grab a marker to move its panel somewhere memorable, then take a **walk-through quiz** that visits the concepts in the order of a physical route.

Built in Kotlin for the PICO Native Spatial SDK. Runs in the official PICO emulator.

## Try it (no account, no key, no internet)

Six ready-made rooms ship inside the APK: the human heart, photosynthesis, the history of computing, the first ten elements, basic Spanish greetings and how vaccines work.

1. Download `app-release.apk` (debug-signed, for testing) from the latest GitHub release (link added at release time).
2. Install it in the PICO emulator, or on a device: `pico-cli app install app-release.apk`.
3. Launch **Loci**, step through the three onboarding cards, choose a room.

**Optional live mode:** paste your own free Groq or Gemini key under "Use my own free key", type any topic and Loci builds a room. No key is bundled in the app; the key stays on the device. If the request fails, Loci falls back to a ready-made room with a friendly note.

## How it works

```mermaid
flowchart LR
  T[Topic] --> G[Room generator]
  G -->|offline default| D[Demo rooms JSON]
  G -->|optional own key| L[Groq / Gemini free tier]
  D --> R[Room model + validator]
  L --> R
  R --> Y[Spatial layout: rings in front of you]
  Y --> S[Spatial scene: panels, markers, links]
  S --> Q[Walk-through quiz]
  F[App flow reducer] --- S
  F --- Q
```

- `core/` is pure Kotlin (no Android): room model and validator, layout, walk order, app-flow reducer, room generator with cache, rate limit and fallback. It has 68 unit tests.
- `app/` is the PICO Spatial SDK app: Compose panels attached to a `SpatialView`, primitive 3D markers, drag gestures, synthesized sound effects.

## Build and run locally

Requirements: JDK 17, Android SDK (platform 35+), the PICO emulator and `pico-cli`.

```bash
# unit tests of the core
./gradlew :core:test

# build the app
cd app && ./gradlew assembleDebug
```

Install and launch with `pico-cli app install` / `pico-cli app launch` (set `PICO_HOME` to your PICO install folder).

## Quality

- Core: 68 passing unit tests; app: unit tests for the geometry and layout fit.
- Independent QA rounds are recorded in the project notes; secret scans (gitleaks) are clean and no key is stored in the repository or the APK.

## Tech

Kotlin, Jetpack Compose on the PICO Spatial SDK 6.3.4, Gradle, kotlinx.serialization.

## License

MIT. Copyright (c) 2026 Aleksandar Dimitrov.
