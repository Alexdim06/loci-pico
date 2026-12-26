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
import loci.model.Concept
import loci.model.Room
import loci.model.validateRoom
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** QA regression tests: one per round-0 finding, asserting the FIXED behaviour (see qa/QA-REPORT.md). */
class QaRound0Test {
    // M7: heart mnemonics no longer claim a left/right side that the layout contradicts.
    @Test fun heartMnemonicsHaveNoSideClaims() {
        val heart = DemoRooms.all.first { it.id == "human_heart" }
        assertTrue(heart.concepts.none { Regex("on your (left|right)").containsMatchIn(it.mnemonic) })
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
            val qs = room.concepts
            var s = listOf(Skip, PickDemo(room), PanelMoved, StartTest(qs)).fold(AppState(), ::reduce)
            qs.forEachIndexed { i, q -> s = reduce(reduce(s, Pick(if (i % 2 == 0) q.id else "")), Next) }
            val res = assertIs<Screen.Result>(s.screen)
            assertEquals(qs.size, res.total)
            assertEquals((qs.size + 1) / 2, res.score)
            assertIs<Screen.WalkTest>(reduce(s, RetryMissed).screen)
            assertEquals(Screen.Pick, reduce(s, Home).screen)
        }
    }
}
