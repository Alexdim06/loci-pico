package loci.layout

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.hypot

/** A flat top the headset found in the real room: its own word for it, and its triangles (each three corners, in metres). */
data class Surface(val kind: String, val triangles: List<List<Vec3>>) {
    val y: Float = triangles.flatten().map { it.y }.average().toFloat()

    fun covers(x: Float, z: Float) = triangles.any { (a, b, c) ->
        fun side(p: Vec3, q: Vec3) = (q.x - p.x) * (z - p.z) - (q.z - p.z) * (x - p.x)
        val s = listOf(side(a, b), side(b, c), side(c, a))
        s.all { it >= -1e-6f } || s.all { it <= 1e-6f }
    }

    /** The edge of the top, side by side: every triangle side no other triangle shares. */
    fun outline(): List<Pair<Vec3, Vec3>> {
        val sides = triangles.flatMap { (a, b, c) -> listOf(a to b, b to c, c to a) }
        val shared = sides.groupingBy { setOf(it.first, it.second) }.eachCount()
        return sides.filter { shared.getValue(setOf(it.first, it.second)) == 1 }
    }

    /** Points where an object stands fully on top, not over the edge. */
    fun spots(): List<Vec3> {
        val all = triangles.flatten()
        fun steps(from: Float, to: Float) = ceil((to - from) / STEP).toInt().coerceIn(1, 80).let { n -> (0..n).map { from + (to - from) * it / n } }
        return steps(all.minOf { it.x }, all.maxOf { it.x }).flatMap { x -> steps(all.minOf { it.z }, all.maxOf { it.z }).map { z -> Vec3(x, y, z) } }
            .filter { p -> covers(p.x, p.z) && listOf(EDGE to 0f, -EDGE to 0f, 0f to EDGE, 0f to -EDGE).all { (dx, dz) -> covers(p.x + dx, p.z + dz) } }
    }
}

private const val STEP = 0.1f
private const val EDGE = 0.08f
private const val HEADROOM = 0.5f     // an object and its card need this much air above the surface
private const val TOP = 1.4f          // above the floor; higher shelves are out of a seated reach
private val REACH = 0.7f..5.5f        // from the seat: not in the lap, not too far to read
private const val EYE = 1.5f
private const val WIDE = 0.42f        // an object with its card, as large as it is drawn
private const val HIGH = 0.40f
private val AIR = listOf(2f, 1.6f, 1.3f, 1.1f, 1f)

/** Things farther away are shown larger, so they stay readable from the seat. */
fun growth(p: Vec3) = (hypot(p.x, p.z) / 2f).coerceIn(1f, 1.6f)

/** Would two objects cover each other as seen from the seat, with [air] times the needed room between them? */
fun hides(a: Vec3, b: Vec3, air: Float = 1f): Boolean {
    fun away(p: Vec3) = hypot(hypot(p.x, p.z), p.y - EYE)
    val size = (growth(a) / away(a) + growth(b) / away(b)) / 2 * air
    val turn = kotlin.math.abs(atan2(a.x, -a.z) - atan2(b.x, -b.z)).let { minOf(it, 2 * PI.toFloat() - it) }
    val tilt = kotlin.math.abs(atan2(a.y - EYE, hypot(a.x, a.z)) - atan2(b.y - EYE, hypot(b.x, b.z)))
    return turn < WIDE * size && tilt < HIGH * size
}

/**
 * Up to [n] places for objects on real [surfaces], as wide apart as [n] of them can be: on furniture in front of the
 * seat, then also on free floor there, and only then behind the player. Nothing goes under a mattress or a low shelf. May return fewer than [n].
 */
fun furnish(surfaces: List<Surface>, n: Int): List<Vec3> {
    val ground = surfaces.minOfOrNull { it.y } ?: return emptyList()
    val spots = surfaces.filter { it.y < ground + TOP }.flatMap { s ->
        s.spots().filter { p -> hypot(p.x, p.z) in REACH && surfaces.none { it.y > s.y + 0.02f && (s.kind == "FLOOR" || it.y < s.y + HEADROOM) && it.covers(p.x, p.z) } }.map { s to it }
    }
    val (floor, furniture) = spots.partition { it.first.kind == "FLOOR" }.let { (a, b) -> a.map { it.second } to b.map { it.second } }
    // 42 degrees to each side and no more than 35 down, so nobody has to look at their feet
    fun front(p: Vec3) = p.z < -0.3f && kotlin.math.abs(p.x) < -p.z * 0.9f && EYE - p.y < 0.7f * hypot(p.x, p.z)
    fun List<Vec3>.nearFirst() = sortedBy { hypot(it.x, it.z + 2f) }
    val ahead = furniture.filter(::front).nearFirst()
    val rug = floor.filter(::front).nearFirst()
    val pools = listOf(ahead, ahead + rug, furniture.nearFirst() + rug)
    var best = emptyList<Vec3>()
    for (pool in pools) for (air in AIR) {
        val out = ArrayList<Vec3>()
        for (p in pool) if (out.none { hides(it, p, air) }) out += p
        if (out.size >= n) return out.take(n)
        if (out.size > best.size) best = out
    }
    return best
}

/** Where an object let go at [p] lands: on the highest surface under it, or null over nothing. */
fun landsOn(surfaces: List<Surface>, p: Vec3): Vec3? =
    surfaces.filter { it.y <= p.y + 0.15f && it.covers(p.x, p.z) }.maxByOrNull { it.y }?.let { Vec3(p.x, it.y, p.z) }
