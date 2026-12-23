package loci.quiz

import kotlinx.serialization.Serializable
import loci.layout.Vec3
import loci.model.Room
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

const val DAY_MS = 86_400_000L

/** Objects stand on real furniture. [anchor] is the headset's own mark in that room; the numbers say where it was, in metres and degrees, when the places were saved. */
@Serializable
data class Seat(val anchor: String, val x: Float = 0f, val y: Float = 0f, val z: Float = 0f, val yaw: Float = 0f)

/** Where a place saved with [from] is now that the same anchor is found at [to]. */
fun carry(p: Vec3, from: Seat, to: Seat): Vec3 {
    val a = (to.yaw - from.yaw) * PI.toFloat() / 180
    val dx = p.x - from.x; val dz = p.z - from.z
    return Vec3(to.x + dx * cos(a) + dz * sin(a), to.y + p.y - from.y, to.z - dx * sin(a) + dz * cos(a))
}

/** One finished full walk: the room, where the user had put each object (x, y, z offsets) and how it went. */
@Serializable
data class PastWalk(val room: Room, val offsets: Map<String, List<Float>>, val score: Int, val total: Int, val at: Long, val seat: Seat? = null)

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
