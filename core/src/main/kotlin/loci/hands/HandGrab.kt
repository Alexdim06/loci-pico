package loci.hands

import loci.layout.Vec3
import kotlin.math.acos
import kotlin.math.sqrt

private const val CLOSED = 0.020f // thumb tip to index tip, metres
private const val OPEN = 0.035f   // wider than CLOSED, so a shaky pinch does not drop the object
private const val START = 0.012f  // the hand must travel this far before anything moves
private const val AIM_DEG = 7f

private operator fun Vec3.minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
private operator fun Vec3.times(k: Float) = Vec3(x * k, y * k, z * k)
private fun Vec3.len() = sqrt(x * x + y * y + z * z)

/** The object the hand covers as seen from [head], if any. */
fun aimedAt(head: Vec3, hand: Vec3, targets: Map<String, Vec3>): String? {
    val h = hand - head
    if (h.len() < 0.12f) return null
    fun deg(t: Vec3): Float { val v = t - head; return Math.toDegrees(acos(((v.x * h.x + v.y * h.y + v.z * h.z) / (v.len() * h.len())).coerceIn(-1f, 1f)).toDouble()).toFloat() }
    return targets.entries.filter { (it.value - head).len() > 0.05f }.minByOrNull { deg(it.value) }?.takeIf { deg(it.value) <= AIM_DEG }?.key
}

/**
 * One hand. Pinch an object where you see it, even across the room, and it follows the fingers.
 * The movement grows with the distance, so the object stays between the fingers from the player's view.
 */
class HandGrab {
    var id: String? = null
        private set
    /** The object under an open hand, for a highlight. */
    var aim: String? = null
        private set
    private var closed = true // a hand that appears already pinched grabs nothing until it opens
    private var moving = false
    private var gain = 1f
    private var last = Vec3(0f, 0f, 0f)

    /** Call every frame. [thumb] and [index] are the fingertips, null when the hand is not seen. Returns how far the held object moves. */
    fun update(head: Vec3, thumb: Vec3?, index: Vec3?, targets: Map<String, Vec3>): Vec3? {
        if (thumb == null || index == null) { id = null; aim = null; closed = true; return null }
        val gap = (thumb - index).len()
        val hand = Vec3((thumb.x + index.x) / 2, (thumb.y + index.y) / 2, (thumb.z + index.z) / 2)
        val wasClosed = closed
        closed = gap < if (closed) OPEN else CLOSED
        if (!closed) { id = null; aim = aimedAt(head, hand, targets); return null }
        aim = null
        if (!wasClosed) {
            id = aimedAt(head, hand, targets)?.also { gain = ((targets.getValue(it) - head).len() / (hand - head).len()).coerceIn(1f, 6f) }
            last = hand; moving = false
        }
        if (id !in targets) { id = null; return null } // the screen changed under the hand
        val d = hand - last
        if (!moving && d.len() < START) return null
        moving = true; last = hand
        return d * gain
    }
}
