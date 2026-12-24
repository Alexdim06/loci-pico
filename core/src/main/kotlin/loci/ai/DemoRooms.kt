package loci.ai

import loci.model.Room
import loci.model.RoomJson
import loci.model.parseRoom
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer

/** Offline demo rooms bundled under resources/rooms/ (listed in index.json). */
object DemoRooms {
    val all: List<Room> by lazy {
        val names = RoomJson.decodeFromString(ListSerializer(String.serializer()), read("index.json"))
        names.map { parseRoom(read(it)) }
    }

    /** Three objects of the heart room in one row: the whole game in about a minute. */
    val taste: Room by lazy {
        val heart = all.first { it.id == "human_heart" }
        heart.copy(source = TASTE, links = emptyList(), concepts = listOf("tricuspid", "left_ventricle", "mitral").map { id -> heart.concepts.first { it.id == id }.copy(group = 0) })
    }
    const val TASTE = "taste"

    // Class loader lookup works for JVM and Android (java resources are packed into the APK).
    private fun read(name: String): String =
        (DemoRooms::class.java.classLoader.getResourceAsStream("rooms/$name")
            ?: error("missing demo room resource rooms/$name")).bufferedReader().use { it.readText() }

    /** Demo room sharing the most words with [topic] (earliest wins ties), or null if none shares any. */
    fun closestDemoOrNull(topic: String): Room? {
        val words = tokens(topic)
        val scored = all.map { r -> r to tokens("${r.title} ${r.topic} " + r.concepts.joinToString(" ") { it.title }).count { it in words } }
        return scored.maxBy { it.second }.takeIf { it.second > 0 }?.first
    }

    /** Like [closestDemoOrNull] but falls back to the first demo room. */
    fun closestDemo(topic: String): Room = closestDemoOrNull(topic) ?: all.first()

    // Filler words would otherwise "match" unrelated rooms (QA N1: "How do black holes work?" -> vaccines).
    private val STOP = setOf("the", "and", "for", "how", "what", "why", "who", "does", "work", "works", "with", "from", "into", "about", "basic", "basics", "first", "intro", "introduction")

    private fun tokens(s: String): Set<String> =
        s.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length > 2 && it !in STOP }.toSet()
}
