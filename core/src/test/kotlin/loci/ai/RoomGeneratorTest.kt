package loci.ai

import kotlinx.serialization.json.JsonPrimitive
import loci.model.Concept
import loci.model.Link
import loci.model.Props
import loci.model.Room
import loci.model.RoomJson
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class RoomGeneratorTest {
    private val key = "test-key-placeholder"

    private fun concept(i: Int) = Concept("Concept $i", "Concept $i", "Summary $i", "Image $i", "cube", i % 3, "Q$i?", "A$i")
    private val aiRoom = Room("", "Octopuses", "octopus", (1..7).map { concept(it) }, listOf(Link("Concept 1", "Concept 2", "next")), source = "demo")
    private val aiJson = RoomJson.encodeToString(Room.serializer(), aiRoom)

    /** Wraps [content] as an OpenAI-style chat completion reply. */
    private fun reply(content: String) = """{"choices":[{"message":{"role":"assistant","content":${JsonPrimitive(content)}}}]}"""

    private class FakeTransport(var response: () -> Pair<Int, String>) : Transport {
        var calls = 0
        val seen = mutableListOf<Map<String, String>>()
        override fun post(url: String, headers: Map<String, String>, body: String): Pair<Int, String> {
            calls++; seen += headers; return response()
        }
    }

    private var now = 0L
    private fun gen(t: Transport, apiKey: String? = key, cache: RoomCache = InMemoryRoomCache()) =
        RoomGenerator(Providers.GROQ, apiKey, t, cache, minIntervalMs = 8_000, clock = { now })

    private fun fallbackFor(code: Int, kind: FallbackKind, body: String = "{}"): GenResult.Fallback {
        val r = gen(FakeTransport { code to body }).generate("octopus")
        assertIs<GenResult.Fallback>(r)
        assertEquals(kind, r.kind)
        assertEquals("demo", r.room.source)
        assertFalse(key in r.reason, "key leaked: ${r.reason}")
        assertTrue(r.reason.isNotBlank())
        return r
    }

    @Test fun success() {
        val t = FakeTransport { 200 to reply(aiJson) }
        val r = gen(t).generate("Octopus")
        assertIs<GenResult.Generated>(r)
        assertEquals("ai", r.room.source)
        assertEquals("concept_1", r.room.concepts[0].id)
        assertEquals(Link("concept_1", "concept_2", "next"), r.room.links.single())
        assertEquals("Bearer $key", t.seen.single()["Authorization"])
    }

    @Test fun fencedJsonWithLeadingText() =
        assertIs<GenResult.Generated>(gen(FakeTransport { 200 to reply("Sure! Here it is:\n```json\n$aiJson\n```") }).generate("octopus"))

    @Test fun unauthorized() { fallbackFor(401, FallbackKind.KEY); fallbackFor(403, FallbackKind.KEY) }
    @Test fun rateLimited() { assertTrue("429" in fallbackFor(429, FallbackKind.BUSY).reason) }
    @Test fun serverError() { fallbackFor(503, FallbackKind.BUSY) }
    @Test fun retiredOrBusyModelUsesTheBackup() {
        for (code in listOf(404, 503)) {
            val asked = mutableListOf<String>()
            val r = gen({ _, _, body -> asked += body; if (asked.size == 1) code to "{}" else 200 to reply(aiJson) }).generate("octopus")
            assertIs<GenResult.Generated>(r)
            assertTrue(Providers.GROQ.model in asked[0] && Providers.GROQ.backup!! in asked[1])
        }
    }
    @Test fun aGarbledReplyIsAskedForOnceMore() {
        var n = 0
        assertIs<GenResult.Generated>(gen({ _, _, _ -> 200 to reply(if (++n == 1) "{\"id\": oops" else aiJson) }).generate("octopus"))
        n = 0; assertIs<GenResult.Fallback>(gen({ _, _, _ -> n++; 200 to reply("no") }).generate("octopus")); assertEquals(2, n)
    }

    @Test fun eachObjectStandsOnceAndUnknownOnesBecomeShapes() {
        val names = listOf("Llama", "llama", "dragon", "bishop’s\u202fhat", "")
        val r = RoomGenerator.normalize(aiRoom.copy(concepts = names.mapIndexed { i, p -> concept(i).copy(prop = p, mnemonic = if (i == 4) "A Rocket falls." else "Image") }), "x")
        assertEquals(listOf("llama", "", "", "bishop's hat", "rocket"), r.concepts.map { it.prop })
        assertEquals("spanish_greetings_me_llamo", Props.file(r, r.concepts[0]))
        assertEquals("ai_x_concept_1", Props.file(r.copy(id = "ai_x"), r.concepts[1]))
    }

    @Test fun theKeyTellsTheProvider() {
        assertEquals(Providers.GROQ, Providers.forKey(" gsk_abc")); assertEquals(Providers.GEMINI, Providers.forKey("AIzaabc"))
    }

    @Test fun garbage() { fallbackFor(200, FallbackKind.UNREADABLE, reply("I cannot help with that.")) }
    @Test fun garbageEnvelope() { fallbackFor(200, FallbackKind.UNREADABLE, "<html>oops</html>") }
    @Test fun invalidRoom() {
        val bad = RoomJson.encodeToString(Room.serializer(), aiRoom.copy(concepts = aiRoom.concepts.take(2)))
        assertTrue("checks" in fallbackFor(200, FallbackKind.UNREADABLE, reply(bad)).reason)
    }

    @Test fun noKeyNeverCallsTransport() {
        val t = FakeTransport { error("must not be called") }
        assertEquals(FallbackKind.NO_KEY, (gen(t, apiKey = null).generate("heart") as GenResult.Fallback).kind)
        assertEquals(FallbackKind.NO_KEY, (gen(t, apiKey = " ").generate("heart") as GenResult.Fallback).kind)
        val none = gen(t, apiKey = null).generate("medieval jousting") as GenResult.Fallback
        assertEquals(FallbackKind.NO_MATCH, none.kind)
        assertEquals(DemoRooms.all.first(), none.room)
        assertEquals(0, t.calls)
    }

    @Test fun fallbackPicksClosestDemo() =
        assertEquals("human_heart", gen(FakeTransport { 401 to "" }).generate("the heart").room.id)

    @Test fun exceptionReasonNeverContainsKey() {
        val r = gen(FakeTransport { throw java.io.IOException("boom $key") }).generate("octopus")
        assertIs<GenResult.Fallback>(r)
        assertEquals(FallbackKind.OFFLINE, r.kind)
        assertFalse(key in r.reason)
    }

    @Test fun cacheHitSkipsTransport() {
        val t = FakeTransport { 200 to reply(aiJson) }
        val g = gen(t)
        g.generate("Octopus")
        now += 1 // well inside the rate-limit window: a cache hit must still succeed
        val again = g.generate("  octopus ")
        assertIs<GenResult.Generated>(again)
        assertEquals(1, t.calls)
    }

    @Test fun fileCacheRoundTrip() {
        val dir = Files.createTempDirectory("loci-cache").toFile()
        try {
            gen(FakeTransport { 200 to reply(aiJson) }, cache = FileRoomCache(dir)).generate("Octopus")
            val t = FakeTransport { error("must not be called") }
            assertIs<GenResult.Generated>(gen(t, cache = FileRoomCache(dir)).generate("octopus"))
        } finally { dir.deleteRecursively() }
    }

    @Test fun rateLimitBetweenLiveCalls() {
        val t = FakeTransport { 200 to reply(aiJson) }
        val g = gen(t)
        assertIs<GenResult.Generated>(g.generate("octopus"))
        now += 3_000
        val tooSoon = g.generate("squid")
        assertIs<GenResult.Fallback>(tooSoon)
        assertEquals(FallbackKind.BUSY, tooSoon.kind)
        assertTrue("wait 5s" in tooSoon.reason, tooSoon.reason)
        now += 5_000
        assertIs<GenResult.Generated>(g.generate("squid"))
        assertEquals(2, t.calls)
    }

    @Test fun failedCallsDoNotStartRateLimitButQuotaHitsDo() {
        var code = 401
        val t = FakeTransport { code to reply(aiJson) }
        val g = gen(t)
        g.generate("a"); assertEquals(FallbackKind.KEY, (g.generate("b") as GenResult.Fallback).kind) // 401 not counted
        code = 429; g.generate("c")
        assertEquals(FallbackKind.BUSY, (g.generate("d") as GenResult.Fallback).kind)
        assertEquals(3, t.calls)
    }

    @Test fun aQuestionThatNamesItsAnswerIsAskedForAgain() {
        val told = aiRoom.copy(concepts = aiRoom.concepts.mapIndexed { i, c -> if (i == 0) c.copy(question = "What does Concept 1 do?") else c })
        val t = FakeTransport { 200 to reply(aiJson) }
        t.response = { 200 to reply(if (t.calls == 1) RoomJson.encodeToString(Room.serializer(), told) else aiJson) }
        assertIs<GenResult.Generated>(gen(t).generate("octopus"))
        assertEquals(2, t.calls)
    }

    @Test fun fileCacheKeysDoNotCollide() {
        val dir = Files.createTempDirectory("loci-cache").toFile()
        try {
            val c = FileRoomCache(dir)
            val r1 = aiRoom.copy(title = "C++"); val r2 = aiRoom.copy(title = "C#")
            c.put("Groq|c++", r1); c.put("Groq|c#", r2); c.put("Groq|сердце", aiRoom); c.put("Groq|любовь", r1)
            assertEquals("C++", c.get("Groq|c++")?.title)
            assertEquals("C#", c.get("Groq|c#")?.title)
            assertEquals(4, dir.listFiles()!!.size)
        } finally { dir.deleteRecursively() }
    }

    @Test fun normalizeClipsLongTextAtWordBoundary() {
        val long = aiRoom.copy(concepts = aiRoom.concepts.mapIndexed { i, c -> if (i == 0) c.copy(summary = "word ".repeat(80), answer = "answer ".repeat(15)) else c })
        val n = RoomGenerator.normalize(long, "x").concepts[0]
        assertTrue(n.summary.length <= 240 && n.summary.endsWith("word…"), n.summary)
        assertTrue(n.answer.length <= 60 && n.answer.endsWith("answer…"), n.answer)
    }

    @Test fun normalizeFixesMarkersGroupsAndDuplicateIds() {
        val messy = aiRoom.copy(concepts = aiRoom.concepts.mapIndexed { i, c -> if (i == 1) c.copy(id = "Concept 1", marker = "Dragon", group = 7) else c })
        val n = RoomGenerator.normalize(messy, "Octopus")
        assertEquals("concept_1_2", n.concepts[1].id)
        assertEquals("sphere", n.concepts[1].marker)
        assertEquals(2, n.concepts[1].group)
        assertEquals("ai_octopus", n.id)
    }
}
