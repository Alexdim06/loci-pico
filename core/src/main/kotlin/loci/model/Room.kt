package loci.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The one contract shared by demo rooms, LLM output, layout and UI. Change only via the PM. */
@Serializable
data class Room(
    val id: String,
    val title: String,
    val topic: String,
    val concepts: List<Concept>,
    val links: List<Link> = emptyList(),
    val source: String = "demo", // demo | ai | user
)

@Serializable
data class Concept(
    val id: String,
    val title: String,
    val summary: String,        // <= 240 chars, shown on the panel
    val mnemonic: String,       // the vivid image that anchors it in space
    val marker: String = "sphere", // plain 3D shape when there is no object, see Markers
    val group: Int = 0,         // ring/level index; 0 = closest to the user
    val question: String,       // walk-test question
    val answer: String,         // short expected answer
    val prop: String = "",      // object chosen by the AI, see Props
)

@Serializable
data class Link(val from: String, val to: String, val label: String = "")

object Markers {
    val ALL = setOf("cube", "sphere", "pyramid", "torus", "cylinder", "star", "book", "key")
}

val RoomJson = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }

fun parseRoom(text: String): Room = RoomJson.decodeFromString(Room.serializer(), text)
