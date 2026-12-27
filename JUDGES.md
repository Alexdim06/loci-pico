# Strange Room in three minutes

Only one minute? Press **Try it in a minute** on the first card. It is the whole game with three objects of the heart room. Then come back for the rest.

1. Install the APK from the [latest release](https://github.com/Alexdim06/loci-pico/releases/latest), open Strange Room and skip the cards.
2. Choose **The Human Heart**. Nine objects stand all around you. Turn once and look at them: each says its name. Drag one to another spot.
3. Press **Walk the test**. Everything turns to stone and the heart stops. Read the question, turn to the object that answers it and tap it. Each right answer wakes the object and one part of the heart.
4. Wake all nine (**Retry the ones I missed** asks only for the rest). The heart beats again, and the blood goes round the room through you.
5. Press **Where was it?** The room is empty and the object follows your eyes. Turn to its spot, leave it there and see how far off you were.
6. Press **Home**. Press the green **Walk again** button: your objects are back where you left them, and the result shows both scores. It is meant for the next day, but it works at once.

| What to check | Where |
| --- | --- |
| The objects stand around you, in the order of the story | [`Layout.kt`](core/src/main/kotlin/loci/layout/Layout.kt), [test](core/src/test/kotlin/loci/layout/LayoutTest.kt) |
| Only pointing at the right object wakes it | [`AppFlow.kt`](core/src/main/kotlin/loci/flow/AppFlow.kt), [test](core/src/test/kotlin/loci/flow/AppFlowTest.kt) |
| How far off an object was put back, and whether it is the right spot | [`Where.kt`](core/src/main/kotlin/loci/quiz/Where.kt), [test](core/src/test/kotlin/loci/quiz/WhereTest.kt) |
| No question names its own idea | [test](core/src/test/kotlin/loci/ai/DemoRoomsTest.kt) |
| Walking a saved room again, and how many days to wait | [`Recall.kt`](core/src/main/kotlin/loci/quiz/Recall.kt), [test](core/src/test/kotlin/loci/quiz/RecallTest.kt) |
| Panels move aside when they collide | [`Geometry.kt`](app/app/src/main/java/io/github/alexdim06/loci/content/Geometry.kt), [test](app/app/src/test/java/io/github/alexdim06/loci/content/GeometryTest.kt) |
| Every screen change is one pure function | [`AppFlow.kt`](core/src/main/kotlin/loci/flow/AppFlow.kt), [test](core/src/test/kotlin/loci/flow/AppFlowTest.kt) |
| A model furnishes the room with our objects (needs your own free key) | [`RoomGenerator.kt`](core/src/main/kotlin/loci/ai/RoomGenerator.kt), [`Props.kt`](core/src/main/kotlin/loci/model/Props.kt), [test](core/src/test/kotlin/loci/ai/RoomGeneratorTest.kt) |
| All 71 models are our own | [`tools/make_models.py`](tools/make_models.py) |

Not measured: whether Strange Room improves learning. Not tested: a real headset. Everything here was run in the official PICO emulator.

Optional: **Use my hands** asks for the hand tracking permission, then lets you pinch an object and move it ([`HandGrab.kt`](core/src/main/kotlin/loci/hands/HandGrab.kt), [test](core/src/test/kotlin/loci/hands/HandGrabTest.kt)). It was tried in the emulator with a simulated hand only. Look and pinch works without it.
