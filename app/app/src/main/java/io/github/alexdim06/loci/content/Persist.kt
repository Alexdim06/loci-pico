package io.github.alexdim06.loci.content

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import loci.flow.AppState
import loci.flow.Screen
import loci.layout.Vec3
import loci.model.Concept
import loci.model.Room
import loci.model.RoomJson

/** Minimal resume-after-process-death snapshot: where the user is, the room, walk progress and moved panels. No secrets. */
object Persist {
    private val json = Json { ignoreUnknownKeys = true }

    fun encode(app: AppState, offsets: Map<String, Vec3>): String = buildJsonObject {
        fun room(r: Room) = put("room", RoomJson.encodeToString(Room.serializer(), r))
        fun ids(key: String, cs: List<Concept>) = put(key, JsonArray(cs.map { JsonPrimitive(it.id) }))
        when (val s = app.screen) {
            is Screen.Welcome -> { put("screen", "welcome"); put("step", s.step) }
            is Screen.Pick, is Screen.Generating -> put("screen", "pick")
            is Screen.Exploring -> { put("screen", "explore"); room(s.room); put("moved", s.movedCount) }
            is Screen.WalkTest -> {
                put("screen", "walk"); room(s.room); ids("questions", s.questions); ids("missed", s.missed)
                put("index", s.index); put("correct", s.correct)
            }
            is Screen.Result -> { put("screen", "result"); room(s.room); ids("missed", s.missed); put("score", s.score); put("total", s.total) }
        }
        put("offsets", JsonObject(offsets.mapValues { (_, v) -> JsonArray(listOf(JsonPrimitive(v.x), JsonPrimitive(v.y), JsonPrimitive(v.z))) }))
    }.toString()

    /** Null if [text] is unreadable or inconsistent; the caller then starts fresh. */
    fun decode(text: String, hasKey: Boolean): Pair<AppState, Map<String, Vec3>>? = runCatching {
        val o = json.parseToJsonElement(text).jsonObject
        fun room() = loci.model.parseRoom(o.getValue("room").jsonPrimitive.content)
        fun pick(r: Room, key: String) = o.getValue(key).jsonArray.map { e -> r.concepts.first { it.id == e.jsonPrimitive.content } }
        val screen: Screen = when (o.getValue("screen").jsonPrimitive.content) {
            "welcome" -> Screen.Welcome(o.getValue("step").jsonPrimitive.int.coerceIn(0, 2))
            "pick" -> Screen.Pick
            "explore" -> Screen.Exploring(room(), o.getValue("moved").jsonPrimitive.int)
            "walk" -> {
                val r = room(); val q = pick(r, "questions"); val i = o.getValue("index").jsonPrimitive.int
                require(i in q.indices)
                Screen.WalkTest(r, q, i, o.getValue("correct").jsonPrimitive.int, pick(r, "missed"))
            }
            "result" -> { val r = room(); Screen.Result(r, o.getValue("score").jsonPrimitive.int, o.getValue("total").jsonPrimitive.int, pick(r, "missed")) }
            else -> return null
        }
        val offsets = o["offsets"]?.jsonObject.orEmpty().mapValues { (_, v) -> v.jsonArray.map { it.jsonPrimitive.content.toFloat() }.let { Vec3(it[0], it[1], it[2]) } }
        AppState(screen = screen, hasKey = hasKey) to offsets
    }.getOrNull()
}
