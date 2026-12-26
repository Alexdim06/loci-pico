package loci.layout

import loci.model.Room
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

data class Vec3(val x: Float, val y: Float, val z: Float)

/** yawDeg: rotation about +Y; 0 means the panel's front faces +Z (toward a user at origin looking -Z). */
data class Placement(val conceptId: String, val position: Vec3, val yawDeg: Float)

const val RING_RADIUS = 1.75f
const val CARD_Y = 1.06f       // the card hangs under its object, which floats near eye level
private const val FULL_RING = 6 // fewer objects stand in an arc in front, so nobody turns round for nothing
private const val ARC_STEP = 36f

/** Direction from the seat in degrees: 0 is straight ahead, positive is to the right. */
fun heading(p: Vec3): Float = (atan2(p.x, -p.z) * 180 / PI).toFloat()

/** How far to turn from [from] to [to], the short way: positive is to the right. */
fun turn(from: Float, to: Float): Float = ((to - from) % 360 + 540) % 360 - 180

/** Point [deg] to the right of straight ahead, [r] metres from the seat. */
fun around(deg: Float, r: Float, y: Float): Vec3 = (deg * PI / 180).let { Vec3((r * sin(it)).toFloat(), y, (-r * cos(it)).toFloat()) }

/** Does the walk close into a full circle round the player? */
fun closes(room: Room) = room.concepts.size >= FULL_RING

/** The player stands in the middle: ideas go round clockwise in the order of the room, starting straight ahead. */
fun layoutRoom(room: Room): List<Placement> {
    val n = room.concepts.size
    val step = if (closes(room)) 360f / n else ARC_STEP
    val first = if (closes(room)) 0f else -ARC_STEP * (n - 1) / 2
    return room.concepts.mapIndexed { i, c -> (first + i * step).let { Placement(c.id, around(it, RING_RADIUS, CARD_Y), -it) } }
}

/** Point [t] (0..1) of the way from [a] to [b], walking round the player and never through them. */
fun arcBetween(a: Vec3, b: Vec3, t: Float): Vec3 {
    val ra = hypot(a.x, a.z); val rb = hypot(b.x, b.z)
    return around(heading(a) + turn(heading(a), heading(b)) * t, ra + (rb - ra) * t, a.y + (b.y - a.y) * t)
}
