package loci.quiz

import kotlinx.serialization.Serializable
import loci.model.Room

const val DAY_MS = 86_400_000L

/** One finished full walk: the room, where the user had put each object (x, y, z offsets) and how it went. */
@Serializable
data class PastWalk(val room: Room, val offsets: Map<String, List<Float>>, val score: Int, val total: Int, val at: Long)

/** The walk to offer again: the longest-waiting one that is at least a day old, else the latest. */
fun nextRecall(walks: Collection<PastWalk>, now: Long): PastWalk? =
    walks.filter { now - it.at >= DAY_MS }.minByOrNull { it.at } ?: walks.maxByOrNull { it.at }

/** "7 / 9, yesterday". A clock set back counts as just now. */
fun pastScore(w: PastWalk, now: Long): String {
    val ms = maxOf(0, now - w.at)
    val hours = ms / 3_600_000L
    val ago = when {
        hours < 1 -> "just now"
        hours < 24 -> if (hours == 1L) "1 hour ago" else "$hours hours ago"
        hours < 48 -> "a day ago"
        else -> "${hours / 24} days ago"
    }
    return "${w.score} / ${w.total}, $ago"
}
