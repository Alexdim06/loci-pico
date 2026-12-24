# Strange Room in three minutes

Only one minute? Press **Try it in a minute** on the first card. It is the whole game with three objects of the heart room. Then come back for the rest.

1. Install the APK from the [latest release](https://github.com/Alexdim06/loci-pico/releases/latest), open Strange Room and skip the cards.
2. Choose **The Human Heart**. Nine objects stand in front of you. Drag one to another spot.
3. Press **Walk the test**. The names vanish, the objects stay, and the heart lights up the part in question.
4. Answer all nine, then press **Where was it?** The room is empty. Drag each object back to its spot and see how far off you were.
5. Press **Home**. Press the green **Walk again** button: your objects are back where you left them, and the result shows both scores. It is meant for the next day, but it works at once.

| What to check | Where |
| --- | --- |
| The test visits objects along a route, also after you move them | [`WalkTest.kt`](core/src/main/kotlin/loci/quiz/WalkTest.kt), [test](core/src/test/kotlin/loci/quiz/WalkTestTest.kt) |
| How far off an object was put back, and whether it is the right spot | [`Where.kt`](core/src/main/kotlin/loci/quiz/Where.kt), [test](core/src/test/kotlin/loci/quiz/WhereTest.kt) |
| No question names its own idea | [test](core/src/test/kotlin/loci/ai/DemoRoomsTest.kt) |
| Walking a saved room again | [`Recall.kt`](core/src/main/kotlin/loci/quiz/Recall.kt), [test](core/src/test/kotlin/loci/quiz/RecallTest.kt) |
| Panels fit the view and move aside when they collide | [`Geometry.kt`](app/app/src/main/java/io/github/alexdim06/loci/content/Geometry.kt), [test](app/app/src/test/java/io/github/alexdim06/loci/content/GeometryTest.kt) |
| Every screen change is one pure function | [`AppFlow.kt`](core/src/main/kotlin/loci/flow/AppFlow.kt), [test](core/src/test/kotlin/loci/flow/AppFlowTest.kt) |
| A model furnishes the room with our objects (needs your own free key) | [`RoomGenerator.kt`](core/src/main/kotlin/loci/ai/RoomGenerator.kt), [`Props.kt`](core/src/main/kotlin/loci/model/Props.kt), [test](core/src/test/kotlin/loci/ai/RoomGeneratorTest.kt) |
| All 63 models are our own | [`tools/make_models.py`](tools/make_models.py) |

Not measured: whether Strange Room improves learning. Not tested: a real headset. Everything here was run in the official PICO emulator.

Optional: **Use my hands** asks for the hand tracking permission, then lets you pinch an object and move it ([`HandGrab.kt`](core/src/main/kotlin/loci/hands/HandGrab.kt), [test](core/src/test/kotlin/loci/hands/HandGrabTest.kt)). It was tried in the emulator with a simulated hand only. Look and pinch works without it.
