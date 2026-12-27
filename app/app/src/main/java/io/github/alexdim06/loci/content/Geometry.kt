package io.github.alexdim06.loci.content

import loci.layout.Vec3
import loci.layout.around
import loci.layout.heading
import loci.layout.turn
import kotlin.math.cos
import kotlin.math.sin

/** Size factor of a beating heart at [t] seconds: a strong beat and a softer echo, 70 times a minute. */
fun beat(t: Double): Float {
    val p = t * 70 / 60 % 1.0
    fun bump(at: Double, h: Double) = h * kotlin.math.exp(-((p - at) * (p - at)) / 0.0032)
    return (1 + bump(0.15, 0.07) + bump(0.40, 0.035)).toFloat()
}

/** Point [off] in a panel's local frame -> room frame (panel at [p], rotated [yawDeg] about +Y). */
fun localToRoom(p: Vec3, yawDeg: Float, off: Vec3): Vec3 {
    val a = Math.toRadians(yawDeg.toDouble())
    val c = cos(a).toFloat()
    val s = sin(a).toFloat()
    return Vec3(p.x + off.x * c + off.z * s, p.y + off.y, p.z - off.x * s + off.z * c)
}

const val EYE = 1.5f

private const val PANEL_W = 0.70f // a card with its object above it, at scale 1
private const val PANEL_H = 1.1f

private fun distOf(p: Vec3) = kotlin.math.sqrt((p.x * p.x + (p.y - EYE) * (p.y - EYE) + p.z * p.z).toDouble())
private fun elOf(p: Vec3) = Math.toDegrees(kotlin.math.asin((p.y - EYE) / distOf(p)))
private fun fromAngles(az: Double, el: Double, d: Double): Vec3 {
    val e = Math.toRadians(el); val a = Math.toRadians(az)
    return Vec3((d * cos(e) * sin(a)).toFloat(), (EYE + d * sin(e)).toFloat(), (-d * cos(e) * cos(a)).toFloat())
}

/** Do two panels (centres [a], [b], scales [sa], [sb]) overlap in the view from the eye (angular rectangles + gap)? */
fun panelsOverlap(a: Vec3, sa: Float, b: Vec3, sb: Float, gapDeg: Double = 1.0): Boolean {
    fun hw(p: Vec3, s: Float) = Math.toDegrees(kotlin.math.atan(PANEL_W / 2 * s / distOf(p)))
    fun hh(p: Vec3, s: Float) = Math.toDegrees(kotlin.math.atan(PANEL_H / 2 * s / distOf(p)))
    val dx = kotlin.math.abs(turn(heading(a), heading(b))) * cos(Math.toRadians(elOf(a)))
    val dy = kotlin.math.abs(elOf(a) - elOf(b))
    return dx < hw(a, sa) + hw(b, sb) + gapDeg && dy < hh(a, sa) + hh(b, sb) + gapDeg
}

/**
 * After a drag: if panel [id] (placement + its offset) overlaps another panel, return the offset that moves it the
 * smallest angular distance to a free spot at a comfortable height; otherwise (or if no free spot exists) its offset unchanged.
 */
fun nudgeFree(ps: List<loci.layout.Placement>, scale: Float, offsets: Map<String, Vec3>, id: String): Vec3 {
    val zero = Vec3(0f, 0f, 0f)
    fun pos(i: Int): Vec3 { val o = offsets[ps[i].conceptId] ?: zero; val p = ps[i].position; return Vec3(p.x + o.x, p.y + o.y, p.z + o.z) }
    val k = ps.indexOfFirst { it.conceptId == id }
    if (k < 0) return zero
    val cur = offsets[id] ?: zero
    fun free(c: Vec3) = ps.indices.none { it != k && panelsOverlap(c, scale, pos(it), scale) }
    val here = pos(k)
    if (free(here)) return cur
    val base = ps[k].position
    val az = heading(here); val el = elOf(here); val d = distOf(here)
    for (r in 1..45) for (t in 0 until 16) {
        val a = az + r * cos(Math.PI * t / 8); val e = el + r * sin(Math.PI * t / 8)
        if (e > 11 || e < -35) continue
        val c = fromAngles(a, e, d)
        if (free(c)) return Vec3(c.x - base.x, c.y - base.y, c.z - base.z)
    }
    return cur
}

/** On furniture the object stands under its card: the card's centre is this far above the surface. */
const val SEAT = 0.34f
fun seatOver(p: Vec3) = Vec3(p.x, p.y + SEAT * loci.layout.growth(p), p.z)
operator fun Vec3.minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
operator fun Vec3.plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
/** Where an object flying from [a] to [b] is at [t] (0..1, may run over), and how much of the way it has made. */
fun flight(a: Vec3, b: Vec3, t: Float): Pair<Vec3, Float> {
    val u = t.coerceIn(0f, 1f); val e = u * u * (3 - 2 * u)
    return Vec3(a.x + (b.x - a.x) * e, a.y + (b.y - a.y) * e + 0.35f * sin(Math.PI * e).toFloat(), a.z + (b.z - a.z) * e) to e
}
/** The yaw that turns a card at [p] toward the seat. */
fun facing(p: Vec3) = Math.toDegrees(kotlin.math.atan2(-p.x, -p.z).toDouble()).toFloat()
/** [p] turned [deg] to the right round the seat; works for a movement too. */
fun spin(p: Vec3, deg: Float) = around(heading(p) + deg, kotlin.math.hypot(p.x, p.z), p.y)
