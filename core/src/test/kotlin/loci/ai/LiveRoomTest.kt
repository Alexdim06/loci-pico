package loci.ai

import loci.model.Room
import loci.model.RoomJson
import java.io.File
import kotlin.test.Test
import kotlin.test.fail

/** Real free-tier calls. Does nothing unless LOCI_LIVE_GROQ or LOCI_LIVE_GEMINI holds your own key. */
class LiveRoomTest {
    private val topics = (System.getenv("LOCI_LIVE_TOPICS") ?: "How a black hole forms|The French Revolution|How bees make honey").split("|")

    private fun run(provider: ProviderConfig, key: String?) {
        if (key.isNullOrBlank()) return
        val out = File("build/live").apply { mkdirs() }
        var status = ""
        val real = HttpTransport(timeoutMs = 60_000)
        val logged = Transport { u, h, b -> real.post(u, h, b).also { status += "${it.first} "; File(out, "${provider.name}.raw.txt").writeText(it.second) } }
        val g = RoomGenerator(provider, key, logged, minIntervalMs = 0)
        val failed = topics.filter { topic ->
            status = ""; val t = System.currentTimeMillis(); val r = g.generate(topic)
            val line = "${provider.name} | $topic | http $status| ${System.currentTimeMillis() - t} ms | " +
                if (r is GenResult.Fallback) "FALLBACK ${r.kind}: ${r.reason}" else "${r.room.concepts.size} ideas, ${r.room.links.size} links"
            File(out, "${provider.name}.log").appendText(line + "\n")
            if (r is GenResult.Generated) File(out, "${provider.name}-${slug(topic)}.json").writeText(RoomJson.encodeToString(Room.serializer(), r.room))
            Thread.sleep(if (topic == topics.last()) 0 else 20_000)
            r is GenResult.Fallback
        }
        if (failed.isNotEmpty()) fail("${provider.name} fell back for: $failed")
    }

    @Test fun groq() = run(Providers.GROQ, System.getenv("LOCI_LIVE_GROQ"))
    @Test fun gemini() = run(Providers.GEMINI, System.getenv("LOCI_LIVE_GEMINI"))
}
