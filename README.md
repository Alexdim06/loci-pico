# Strange Room: remember by place

<p align="center"><img src="docs/demo.gif" alt="Strange Room running in the PICO emulator" width="720"></p>

![Kotlin](https://img.shields.io/badge/Kotlin-2.1-7F52FF?logo=kotlin&logoColor=white)
![PICO Spatial SDK](https://img.shields.io/badge/PICO%20Spatial%20SDK-6.3.4-1f6feb)
![Tests](https://img.shields.io/badge/core%20tests-94%20passing-2ea44f)
![License](https://img.shields.io/badge/license-MIT-blue)

**The tricycle is the tricuspid valve. The bishop's hat is the mitral valve. Now try to forget them.**

Strange Room is a memory-palace app for PICO headsets. The memory technique behind it is called the method of loci, which is why the code and the package are named `loci`. Choose a topic and a set of odd little 3D objects appears in front of you, one for each idea: a bouncer swallowing a virus for innate immunity, a karate chop splitting a water drop for photolysis. Drag each object to a spot you will remember. Then walk the test: the text disappears, the objects stay where you put them, and you mark yourself whether you knew each one. Last comes **Where was it?** The room empties, you get one object back at a time and put it where you remember it, and the app shows how many centimetres you were off, seen from your seat (sideways and up or down; depth does not count). In the Human Heart room a beating heart stands beside you, and the part in question lights up.

**Then come back tomorrow.** Strange Room keeps the room exactly as you left it. One button puts every object back in its place, without names, and starts the test again. At the end you see both scores side by side: 7 / 9 a day ago, 8 / 9 now. You mark that score yourself; "Where was it?" is the part the app measures.

Built in Kotlin for the PICO Native Spatial SDK. Runs in the official PICO emulator.

## Try it (no account, no key, no internet)

Six ready-made rooms ship inside the APK, with 54 objects in total: the human heart, photosynthesis, the history of computing, the first ten elements, basic Spanish greetings and how vaccines work. A room you generate for your own topic is furnished with the same objects.

<p align="center"><img src="docs/objects.jpg" alt="All 54 memory objects and the heart" width="720"></p>

<p align="center"><img src="docs/img/where.png" alt="Where was it: the traveller put back 11 cm from its real spot in an empty room" width="560"></p>

1. Download `strange-room-1.5.apk` (35 MB, debug-signed, for testing) from the [latest release](https://github.com/Alexdim06/loci-pico/releases/latest).
2. Install it in the PICO emulator, or on a device: `pico-cli app install strange-room-1.5.apk`.
3. Launch **Strange Room** and press **Try it in a minute**: three objects, the test, and "Where was it?". Or step through the three cards and choose a full room.

Judging? [JUDGES.md](JUDGES.md) is a three-minute path with the proof for each claim.

Optional: **Use my hands** asks for the hand tracking permission. Then you can pinch an object where you see it, even across the room, and it follows your fingers. We tried it in the emulator with a simulated hand, not yet with a real one. Look and pinch works without it.

Optional: **Use my furniture** asks for the room permission. The objects then leave the air and stand on your own bed, table and shelves; drag one and it lands on whatever is under it. The app keeps a mark of the room, so after a restart they are back on the same furniture, and in the test the asked object plays its sound from where it stands. Tried in two virtual rooms of the emulator, not yet in a real one.

## Any topic, furnished by a model

Paste your own free Groq or Gemini key, type a topic, and the model furnishes your room. It does not invent shapes. It gets the list of our 54 objects, gives each idea the object that can act it out, and writes the image and the question around it. For "How volcanoes erupt" the smoking cauldron became the magma chamber, the brass machine the conduit, and the rocket the eruption.

<p align="center"><img src="docs/img/ai-room.png" alt="A room about volcanoes built by a model from one typed topic, in the PICO emulator" width="720"></p>

- The app checks every answer before anything appears: lengths, ids, links, and that each object stands only once. A garbled answer is asked for once more; if that fails too, a ready-made room opens with a friendly note.
- Models are retired without warning. That happened to both of our first choices, so each provider now has a backup model.
- Tested on 2026-12-22 on free plans: in the last round 6 of 6 rooms worked, in about 2 to 4 s on Groq (`openai/gpt-oss-120b`) and 4 to 16 s on Gemini (`gemini-3.5-flash-lite`). One earlier room in the emulator came back garbled, which is why the second try exists. We have not checked every generated fact, so treat a new room as a draft.
- No key is bundled; yours stays on the device. Run the same check yourself: [`LiveRoomTest.kt`](core/src/test/kotlin/loci/ai/LiveRoomTest.kt).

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

- `core/` is pure Kotlin (no Android): room model and validator, layout, walk order, app-flow reducer, room generator with cache, rate limit and fallback. It has 94 unit tests.
- `app/` is the PICO Spatial SDK app: Compose panels attached to a `SpatialView`, 3D memory objects, a beating heart whose parts light up, drag gestures, synthesized sound effects.

## Build and run locally

Requirements: JDK 17, Android SDK (platform 35+), the PICO emulator and `pico-cli`.

```bash
# unit tests of the core
./gradlew :core:test

# build the app
cd app && ./gradlew assembleDebug
```

Install and launch with `pico-cli app install` / `pico-cli app launch` (set `PICO_HOME` to your PICO install folder).

## Why a memory palace in a headset

- Krokos, Plaisant and Varshney found better recall of faces placed in a virtual palace with a headset than on a desktop screen ([Virtual Reality, 2018](https://doi.org/10.1007/s10055-018-0346-3)).
- Legge and colleagues found that a virtual room worked as well as a familiar real one for the method of loci ([Acta Psychologica, 2012](https://doi.org/10.1016/j.actpsy.2012.09.002)).

These studies support the method, not Strange Room itself. Strange Room has been tested only by its developer, in the emulator, and its effect on learning has not been measured.

## Quality

- 107 passing unit tests: 94 for the core, 13 for the app (geometry, layout fit, saved state, a model for every idea).
- All 63 models (54 objects, 9 heart parts) are our own, so there are no third-party model licences. [`tools/make_models.py`](tools/make_models.py) builds them in Blender in under a minute, 14 MB in total. They load room by room after the app opens.
- No object carries the answer to its question as text, with one deliberate exception: the llama with the "ME" tag is the memory hook for *me llamo*. The heart is simplified for learning and is not a medical model.
- Independent QA rounds are recorded in the project notes; secret scans (gitleaks) are clean and no key is stored in the repository or the APK.

## Tech

Kotlin, Jetpack Compose on the PICO Spatial SDK 6.3.4, Gradle, kotlinx.serialization.

## License

MIT. Copyright (c) 2026 Aleksandar Dimitrov.
