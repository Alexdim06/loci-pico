package loci.qa

import loci.ai.DemoRooms
import loci.ai.FallbackKind
import loci.ai.FileRoomCache
import loci.ai.GenResult
import loci.ai.InMemoryRoomCache
import loci.ai.Providers
import loci.ai.RoomGenerator
import loci.flow.AppEvent.*
import loci.flow.AppState
import loci.flow.Screen
import loci.flow.Strings
import loci.flow.reduce
import loci.layout.layoutRoom
import loci.model.Concept
import loci.model.Room
import loci.model.validateRoom
import loci.quiz.walkOrder
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** QA regression tests: one per round-0 finding, asserting the FIXED behaviour (see qa/QA-REPORT.md). */
class QaRound0Test {
    private fun deg(r: Double) = Math.toDegrees(r)

    // H2/H3: no panel's angular rectangle overlaps another's; seated limits; outer ring readable.
    @Test fun layoutNoOcclusionSeatedReadable() {
        val report = StringBuilder()
        for (room in DemoRooms.all) {
            val ps = layoutRoom(room)
            assertEquals(room.concepts.map { it.id }.toSet(), ps.map { it.conceptId }.toSet())
            data class Box(val id: String, val r: Double, val az0: Double, val az1: Double, val el0: Double, val el1: Double)
            val boxes = ps.map { p ->
                val r = hypot(p.position.x, p.position.z).toDouble()
                val az = deg(atan2(p.position.x, -p.position.z).toDouble())
                val half = deg(atan(0.35 / r))
                val dy = p.position.y - 1.5
                Box(p.conceptId, r, az - half, az + half, deg(atan((dy - 0.225) / r)), deg(atan((dy + 0.225) / r)))
            }
            for (a in boxes) for (b in boxes) if (a !== b) {
                val overlap = a.az0 < b.az1 && b.az0 < a.az1 && a.el0 < b.el1 && b.el0 < a.el1
                assertFalse(overlap, "${room.id}: ${a.id} overlaps ${b.id}")
            }
            val maxYaw = boxes.maxOf { maxOf(abs(it.az0), abs(it.az1)) }
            val maxR = boxes.maxOf { it.r }
            val up = boxes.maxOf { it.el1 }; val down = boxes.minOf { it.el0 }
            report.appendLine("${room.id}: maxEdgeYaw=${"%.0f".format(maxYaw)} maxR=${"%.2f".format(maxR)} el=${"%.0f".format(down)}..${"%.0f".format(up)}")
            assertTrue(boxes.all { abs((it.az0 + it.az1) / 2) <= 60.5 }, "${room.id}: centre beyond ±60°")
            assertTrue(maxR <= 2.01, "${room.id}: maxR=$maxR")
            assertTrue(up <= 25 && down >= -35, "${room.id}: vertical range $down..$up")
        }
        println(report)
    }

    // M7: heart mnemonics no longer claim a left/right side that the layout contradicts.
    @Test fun heartMnemonicsHaveNoSideClaims() {
        val heart = DemoRooms.all.first { it.id == "human_heart" }
        assertTrue(heart.concepts.none { Regex("on your (left|right)").containsMatchIn(it.mnemonic) })
        println("walk order heart: " + walkOrder(heart, layoutRoom(heart)).map { it.id })
    }

    // M6: no third-party brands in demo content.
    @Test fun demoRoomsHaveNoBrands() {
        val text = DemoRooms.all.joinToString(" ") { r -> r.concepts.joinToString(" ") { "${it.title} ${it.summary} ${it.mnemonic} ${it.question} ${it.answer}" } }
        listOf("Intel", "iPhone", "Apple", "Google", "Microsoft", "IBM", "Samsung").forEach { assertFalse(it in text, "brand: $it") }
    }

    // H1: every failure maps to a FallbackKind and the toast is a Strings line, never raw "HTTP 429".
    @Test fun fallbackKindsMapToFriendlyNotices() {
        val friendly = FallbackKind.values().map { Strings.fallbackNotice(it) }
        assertTrue(friendly.none { "HTTP" in it || "Exception" in it })
        fun kindFor(code: Int, body: String = "{}"): GenResult.Fallback =
            assertIs<GenResult.Fallback>(RoomGenerator(Providers.GROQ, "k", { _, _, _ -> code to body }, InMemoryRoomCache(), 8_000, { 0L }).generate("the heart"))
        assertEquals(FallbackKind.KEY, kindFor(401).kind)
        assertEquals(FallbackKind.BUSY, kindFor(429).kind)
        assertEquals(FallbackKind.BUSY, kindFor(503).kind)
        assertEquals(FallbackKind.UNREADABLE, kindFor(200, "<html>").kind)
        val timeout = RoomGenerator(Providers.GROQ, "k", { _, _, _ -> throw java.net.SocketTimeoutException("k") }, InMemoryRoomCache(), 8_000, { 0L }).generate("heart")
        assertEquals(FallbackKind.OFFLINE, (timeout as GenResult.Fallback).kind)
        val r = kindFor(429)
        val s = listOf(Skip, KeySet(true), EnterTopic("the heart"), GenerationDone("the heart", r.room, r.kind)).fold(AppState(), ::reduce)
        assertEquals(Strings.FALLBACK_BUSY, s.notice)
    }

    // L1: a failed (401) call does not start the rate-limit window, so a quick retry shows the real cause.
    @Test fun failedCallDoesNotTriggerBusy() {
        var now = 0L
        val g = RoomGenerator(Providers.GROQ, "k", { _, _, _ -> 401 to "" }, InMemoryRoomCache(), 8_000, { now })
        g.generate("heart"); now = 1_000
        assertEquals(FallbackKind.KEY, (g.generate("heart") as GenResult.Fallback).kind)
    }

    // M5: unrelated topic without a key -> NO_MATCH -> back to Pick with a notice, not a random room.
    @Test fun unrelatedTopicGoesBackToPick() {
        assertNull(DemoRooms.closestDemoOrNull("octopus"))
        val r = RoomGenerator(Providers.GROQ, null).generate("octopus") as GenResult.Fallback
        assertEquals(FallbackKind.NO_MATCH, r.kind)
        val s = listOf(Skip, KeySet(true), EnterTopic("octopus"), GenerationDone("octopus", r.room, r.kind)).fold(AppState(), ::reduce)
        assertEquals(Screen.Pick, s.screen)
        assertEquals(Strings.FALLBACK_NO_MATCH, s.notice)
    }

    // OPEN (N1): stop words match. Strings.TOPIC_HINT itself ("The French Revolution") opens the heart room.
    // Flip these to assertNull once tokens() drops stop words.
    @Test fun stopWordsDoNotMatchDemoRooms() {
        assertEquals(null, DemoRooms.closestDemoOrNull(Strings.TOPIC_HINT.removePrefix("e.g. "))?.id)
        assertEquals(null, DemoRooms.closestDemoOrNull("How do black holes work?")?.id)
        assertEquals("how_vaccines_work", DemoRooms.closestDemoOrNull("vaccines")?.id)
    }

    // OPEN (N2): with a key, a failed call for an unrelated topic still shows a random room as "closest".
    @Test fun keyedFailureNoticeDoesNotClaimClosest() {
        val r = RoomGenerator(Providers.GROQ, "k", { _, _, _ -> 429 to "" }, InMemoryRoomCache(), 8_000, { 0L }).generate("octopus") as GenResult.Fallback
        assertEquals(FallbackKind.BUSY, r.kind)
        assertFalse("closest" in Strings.fallbackNotice(r.kind)) // N2: never claims an unrelated room is the closest
    }

    // M1: a stale GenerationDone for an abandoned topic is dropped.
    @Test fun staleGenerationDoneDropped() {
        val heart = DemoRooms.all.first()
        val s = listOf(Skip, KeySet(true), EnterTopic("cells"), Home, EnterTopic("planets"), GenerationDone("cells", heart)).fold(AppState(), ::reduce)
        assertEquals(Screen.Generating("planets"), s.screen)
    }

    // M3: file cache names never collide for non-Latin or symbol-only topics.
    @Test fun fileCacheNoCollision() {
        val c = FileRoomCache(java.nio.file.Files.createTempDirectory("qa").toFile())
        c.put("сърце", DemoRooms.all.first())
        assertNull(c.get("фотосинтеза"))
        c.put("c++ basics", DemoRooms.all.first())
        assertNull(c.get("c# basics"))
    }

    // M4: an AI room with slightly long summary/answer is clipped, not rejected.
    @Test fun longAiFieldsAreClipped() {
        val long = Concept("a", "A", "word ".repeat(70), "m", "cube", 0, "q?", "answer ".repeat(15))
        val room = Room("x", "X", "x", (1..7).map { long.copy(id = "c$it", title = "C$it") })
        val n = RoomGenerator.normalize(room, "x")
        assertTrue(validateRoom(n).isEmpty(), validateRoom(n).toString())
        assertTrue(n.concepts.all { it.summary.length <= 240 && it.answer.length <= 60 })
    }

    // Scenario (a): no key, no internet -> every demo room goes Pick -> Explore -> Walk test -> Result.
    @Test fun offlineHappyPathAllDemoRooms() {
        for (room in DemoRooms.all) {
            assertTrue(validateRoom(room).isEmpty(), "${room.id}: ${validateRoom(room)}")
            val qs = walkOrder(room, layoutRoom(room))
            assertEquals(room.concepts.toSet(), qs.toSet())
            var s = listOf(Skip, PickDemo(room), PanelMoved, StartTest(qs)).fold(AppState(), ::reduce)
            qs.forEachIndexed { i, _ -> s = reduce(s, Answer(i % 2 == 0)) }
            val res = assertIs<Screen.Result>(s.screen)
            assertEquals(qs.size, res.total)
            assertEquals((qs.size + 1) / 2, res.score)
            assertIs<Screen.WalkTest>(reduce(s, RetryMissed).screen)
            assertEquals(Screen.Pick, reduce(s, Home).screen)
        }
    }
}
