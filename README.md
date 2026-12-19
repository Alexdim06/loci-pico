# Loci

A memory-palace app for PICO headsets: type a topic and get a spatial room of connected concepts you can walk through and quiz yourself in. Built in Kotlin for the PICO Native Spatial SDK.

**Status:** work in progress. The core (room model, layout, quiz walk, room generator) is finished and unit-tested without Android. The headset app and demo video are coming soon.

## Works without any key

Six offline demo rooms ship with the app. Optionally you can paste your own free Groq or Gemini key in settings; no key is bundled in the app, and the app falls back to a demo room when a request fails.

## Run the tests

```bash
./gradlew :core:test
```

Needs a JDK 17.

## How it works

```mermaid
flowchart LR
  T[Topic] --> G[Room generator]
  G -->|offline| D[Demo rooms JSON]
  G -->|optional own key| L[Groq / Gemini free tier]
  D --> R[Room model]
  L --> R
  R --> Y[Spatial layout]
  Y --> Q[Walk-through quiz]
```

## License

MIT, Aleksandar Dimitrov.
