package loci.ai

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import loci.model.Markers
import loci.model.Props
import loci.model.Room
import loci.model.RoomJson
import loci.model.givesAway
import loci.model.parseRoom
import loci.model.validateRoom
import java.io.File
import java.net.HttpURLConnection
import java.net.URI

fun interface Transport {
    fun post(url: String, headers: Map<String, String>, body: String): Pair<Int, String>
}

class HttpTransport(private val timeoutMs: Int = 20_000) : Transport {
    override fun post(url: String, headers: Map<String, String>, body: String): Pair<Int, String> {
        val c = URI(url).toURL().openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"; c.connectTimeout = timeoutMs; c.readTimeout = timeoutMs; c.doOutput = true
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            c.outputStream.use { it.write(body.toByteArray()) }
            val code = c.responseCode
            val text = (if (code < 400) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
            return code to text
        } finally { c.disconnect() }
    }
}

sealed interface GenResult {
    val room: Room
    data class Generated(override val room: Room) : GenResult
    /** [kind] drives the user-facing message; [reason] is technical, log-only text. */
    data class Fallback(override val room: Room, val kind: FallbackKind, val reason: String) : GenResult
}

enum class FallbackKind { NO_KEY, OFFLINE, BUSY, KEY, UNREADABLE, NO_MATCH }

interface RoomCache {
    fun get(key: String): Room?
    fun put(key: String, room: Room)
}

class InMemoryRoomCache : RoomCache {
    private val map = HashMap<String, Room>()
    override fun get(key: String) = map[key]
    override fun put(key: String, room: Room) { map[key] = room }
}

class FileRoomCache(private val dir: File) : RoomCache {
    // SHA-1 so non-Latin and symbol-only keys ("C++" vs "C#") never collide.
    private fun file(key: String) = File(dir, java.security.MessageDigest.getInstance("SHA-1")
        .digest(key.toByteArray()).joinToString("") { "%02x".format(it) } + ".json")
    override fun get(key: String): Room? = file(key).takeIf { it.isFile }?.let { runCatching { parseRoom(it.readText()) }.getOrNull() }
    override fun put(key: String, room: Room) { dir.mkdirs(); file(key).writeText(RoomJson.encodeToString(Room.serializer(), room)) }
}

internal fun normalizeTopic(topic: String) = topic.trim().lowercase().replace(Regex("\\s+"), " ")
internal fun slug(s: String) = s.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifEmpty { "x" }.take(60)

/**
 * Live room generation with the user's own free-tier key. Every failure falls back to the closest
 * offline demo room, so the app always works with no key and no internet.
 */
class RoomGenerator(
    private val provider: ProviderConfig,
    private val apiKey: String?,
    private val transport: Transport = HttpTransport(),
    private val cache: RoomCache = InMemoryRoomCache(),
    private val minIntervalMs: Long = 8_000,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private var lastCallAt: Long? = null

    fun generate(topic: String): GenResult {
        val norm = normalizeTopic(topic)
        val key = "${provider.name}|$norm"
        cache.get(key)?.let { return GenResult.Generated(it) }
        val fallback = { kind: FallbackKind, reason: String ->
            val match = DemoRooms.closestDemoOrNull(topic)
            // Offline (no key) with no matching demo: tell the user the topic has no demo room.
            val k = if (kind == FallbackKind.NO_KEY && match == null) FallbackKind.NO_MATCH else kind
            GenResult.Fallback(match ?: DemoRooms.all.first(), k, scrub(reason))
        }
        if (apiKey.isNullOrBlank()) return fallback(FallbackKind.NO_KEY, "No API key set - showing an offline demo room.")
        if (norm.isEmpty()) return fallback(FallbackKind.NO_MATCH, "Empty topic - showing an offline demo room.")
        val now = clock()
        lastCallAt?.let { if (now - it < minIntervalMs) return fallback(FallbackKind.BUSY, "Too many requests - wait ${(minIntervalMs - (now - it) + 999) / 1000}s (free-tier limit). Showing a demo room.") }

        var reason = ""
        repeat(2) { // models garble a reply now and then: ask once more before giving up
            val (code, body) = try {
                val ask = { model: String -> transport.post(provider.baseUrl, mapOf("Authorization" to "Bearer $apiKey", "Content-Type" to "application/json"), requestBody(topic, model)) }
                val first = ask(provider.model)
                // 404 = the model was retired, 503 = it is overloaded: both can work on the other model.
                if (provider.backup != null && first.first in setOf(404, 503)) ask(provider.backup) else first
            } catch (e: Exception) {
                return fallback(FallbackKind.OFFLINE, "Could not reach ${provider.name} (${e.javaClass.simpleName}). Showing a demo room.")
            }
            if (code in 200..299 || code == 429) lastCallAt = now // only calls that consumed quota count
            when {
                code == 401 || code == 403 -> return fallback(FallbackKind.KEY, "${provider.name} rejected the API key (HTTP $code). Showing a demo room.")
                code == 429 -> return fallback(FallbackKind.BUSY, "${provider.name} free-tier limit reached (HTTP 429). Try again later; showing a demo room.")
                code >= 500 -> return fallback(FallbackKind.BUSY, "${provider.name} is unavailable (HTTP $code). Showing a demo room.")
                code == 400 && "json_validate_failed" in body -> { reason = "The AI reply was not valid JSON. Showing a demo room."; return@repeat }
                code !in 200..299 -> return fallback(FallbackKind.UNREADABLE, "${provider.name} returned HTTP $code. Showing a demo room.")
            }
            val room = try {
                val content = Json.parseToJsonElement(body).jsonObject["choices"]!!.jsonArray[0]
                    .jsonObject["message"]!!.jsonObject["content"]!!.jsonPrimitive.content
                normalize(parseRoom(extractJson(content)), topic)
            } catch (e: Exception) {
                reason = "The AI reply was not a valid room JSON (${e.message?.lineSequence()?.first()?.take(160)}). Showing a demo room."
                return@repeat
            }
            val errors = validateRoom(room) + room.concepts.filter(::givesAway).map { "question of '${it.id}' names the answer" }
            if (errors.isEmpty()) { cache.put(key, room); return GenResult.Generated(room) }
            reason = "The AI room failed checks (${errors.first()}). Showing a demo room."
        }
        return fallback(FallbackKind.UNREADABLE, reason)
    }

    private fun scrub(s: String) = if (apiKey.isNullOrBlank()) s else s.replace(apiKey, "***")

    private fun requestBody(topic: String, model: String): String = buildJsonObject {
        put("model", model)
        put("temperature", 0.7)
        put("reasoning_effort", "low") // long reasoning used up the reply limit and cut the room off
        put("response_format", buildJsonObject { put("type", "json_object") })
        put("max_tokens", 4_000) // Groq's free plan counts this against 8000 tokens a minute
        put("messages", buildJsonArray {
            add(buildJsonObject { put("role", "system"); put("content", systemPrompt(topic)) })
            add(buildJsonObject { put("role", "user"); put("content", "Topic: $topic") })
        })
    }.toString()

    companion object {
        // The list is shuffled by topic: models favour whatever stands first.
        fun systemPrompt(topic: String) = """
            You build a memory palace (method of loci) for a learner. Reply with ONLY one JSON object, no prose, no code fences:
            {"id":"snake_case","title":"...","topic":"...","concepts":[{"id":"snake_case","title":"...","summary":"one factual sentence, at most 95 characters",
            "prop":"one object from the list below, copied exactly","mnemonic":"THAT object acting out the idea, vivid and slightly absurd, at most 65 characters",
            "group":0,"question":"short question whose answer is this concept","answer":"<=60 chars"}],"links":[{"from":"id","to":"id","label":"short relation"}]}
            Rules: 7-10 concepts, unique ids; group 0 = basics, 1 = core, 2 = advanced; links only between existing ids, no self-links; English; be accurate.
            In the test the learner sees only the object, so a question must never contain its concept's title, and the answer is the title or a short form of it.
            The objects are real 3D models standing in the learner's room. Pick the object whose look or action fits the idea best and use each object at most once.
            Objects: ${Props.ALL.keys.shuffled(kotlin.random.Random(normalizeTopic(topic).hashCode())).joinToString("; ")}
        """.trimIndent()

        /** Strips ``` fences and any leading/trailing prose around the outermost JSON object. */
        fun extractJson(text: String): String {
            val start = text.indexOf('{'); val end = text.lastIndexOf('}')
            require(start >= 0 && end > start) { "no JSON object" }
            return text.substring(start, end + 1)
        }

        /** Cuts [s] to at most [max] chars at a word boundary, ending with an ellipsis. */
        fun clip(s: String, max: Int): String {
            if (s.length <= max) return s
            val cut = s.take(max - 1)
            val space = cut.lastIndexOf(' ')
            return (if (space > max / 2) cut.take(space) else cut).trimEnd(' ', ',', ';', '.') + "…"
        }

        /** Slug ids (remapping links), clip summary/answer, clamp group, default unknown markers, drop broken links, force source = "ai". */
        fun normalize(room: Room, topic: String): Room {
            val used = HashSet<String>()
            val idMap = HashMap<String, String>()
            val taken = HashSet<String>() // each 3D object exists once
            val concepts = room.concepts.map { c ->
                var id = slug(c.id.ifBlank { c.title }); var n = 2
                while (!used.add(id)) id = slug(c.id.ifBlank { c.title }) + "_" + n++
                idMap.putIfAbsent(c.id, id)
                val prop = Props.find(c.prop, c.mnemonic)?.takeIf(taken::add) ?: ""
                c.copy(id = id, prop = prop, summary = clip(c.summary.trim(), 240), answer = clip(c.answer.trim(), 60), group = c.group.coerceIn(0, 2), marker = c.marker.lowercase().takeIf { it in Markers.ALL } ?: "sphere")
            }
            val links = room.links.mapNotNull { l ->
                val f = idMap[l.from]; val t = idMap[l.to]
                if (f == null || t == null || f == t) null else l.copy(from = f, to = t)
            }
            return room.copy(id = "ai_" + slug(room.id.ifBlank { topic }), topic = room.topic.ifBlank { topic }, concepts = concepts, links = links, source = "ai")
        }
    }
}
