package io.github.alexdim06.loci.content

import loci.layout.Vec3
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

/** [n] evenly spaced points strictly between [a] and [b]; a link is drawn as this dotted line. */
fun linkDots(a: Vec3, b: Vec3, n: Int): List<Vec3> =
    (1..n).map { i ->
        val t = i / (n + 1f)
        Vec3(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, a.z + (b.z - a.z) * t)
    }

/** Placements squeezed into the visible cone, plus the scale to apply to every panel/marker so they do not overlap. */
class Fit(val placements: List<loci.layout.Placement>, val scales: List<Float>)

private const val EYE = 1.5f

/**
 * core's layout spans about +-60 deg by 50 deg, wider than a headset (or the emulator) shows at once. Keep every panel's
 * direction order but compress the angles into [topDeg - height, topDeg] elevation and +-[azMaxDeg] azimuth, shrinking
 * panels by the same factor so neighbours keep their gaps. Distances from the eye are unchanged.
 */
fun fitToView(ps: List<loci.layout.Placement>, topDeg: Float = 16f, maxHeightDeg: Float = 40f, azMaxDeg: Float = 30f): Fit {
    if (ps.isEmpty()) return Fit(ps, emptyList())
    fun el(p: loci.layout.Placement) = Math.toDegrees(kotlin.math.atan2((p.position.y - EYE).toDouble(), kotlin.math.hypot(p.position.x.toDouble(), p.position.z.toDouble())))
    fun az(p: loci.layout.Placement) = Math.toDegrees(kotlin.math.atan2(p.position.x.toDouble(), -p.position.z.toDouble()))
    val elMax = ps.maxOf(::el); val elMin = ps.minOf(::el)
    // panels are ~20 deg tall at the nearest ring, so add that to the centre span
    val span = (elMax - elMin) + 20.0
    val f = minOf(1.0, maxHeightDeg / span)
    val maxAz = ps.maxOf { kotlin.math.abs(az(it)) } + 12.0
    val g = minOf(1.0, azMaxDeg / maxAz)
    val height = span * f
    val top = minOf(topDeg.toDouble(), -6.0 + height / 2) - 10.0 * f // top is the panel's upper edge; centres sit half a panel lower
    val out = ps.map { p ->
        val d = kotlin.math.sqrt((p.position.x * p.position.x + (p.position.y - EYE) * (p.position.y - EYE) + p.position.z * p.position.z).toDouble())
        val e = Math.toRadians(top - (elMax - el(p)) * f)
        val a = Math.toRadians(az(p) * g)
        loci.layout.Placement(p.conceptId, Vec3((d * kotlin.math.cos(e) * kotlin.math.sin(a)).toFloat(), (EYE + d * kotlin.math.sin(e)).toFloat(), (-d * kotlin.math.cos(e) * kotlin.math.cos(a)).toFloat()), (-Math.toDegrees(a)).toFloat())
    }
    // Same apparent size for every ring: a panel's physical size grows with its distance (1.65 m = reference ring).
    val k = maxOf(0.6, minOf(f, g)).toFloat()
    val scales = ps.map { p ->
        val d = kotlin.math.sqrt((p.position.x * p.position.x + (p.position.y - EYE) * (p.position.y - EYE) + p.position.z * p.position.z)) / 1.65f
        k * d * 0.92f
    }
    // N3: shrink every panel together until no two overlap as seen from the eye (never below half size).
    var sc = scales
    while (sc.any { it > 0.5f } && overlaps(out, sc)) sc = sc.map { it * 0.97f }
    return Fit(out, sc)
}

const val PANEL_W = 0.70f // physical size of a concept panel at scale 1
const val PANEL_H = 0.46f

private fun distOf(p: Vec3) = kotlin.math.sqrt((p.x * p.x + (p.y - EYE) * (p.y - EYE) + p.z * p.z).toDouble())
private fun azOf(p: Vec3) = Math.toDegrees(kotlin.math.atan2(p.x.toDouble(), -p.z.toDouble()))
private fun elOf(p: Vec3) = Math.toDegrees(kotlin.math.asin((p.y - EYE) / distOf(p)))
private fun fromAngles(az: Double, el: Double, d: Double): Vec3 {
    val e = Math.toRadians(el); val a = Math.toRadians(az)
    return Vec3((d * cos(e) * sin(a)).toFloat(), (EYE + d * sin(e)).toFloat(), (-d * cos(e) * cos(a)).toFloat())
}

/** Do two panels (centres [a], [b], scales [sa], [sb]) overlap in the view from the eye (angular rectangles + gap)? */
fun panelsOverlap(a: Vec3, sa: Float, b: Vec3, sb: Float, gapDeg: Double = 1.0): Boolean {
    fun hw(p: Vec3, s: Float) = Math.toDegrees(kotlin.math.atan(PANEL_W / 2 * s / distOf(p)))
    fun hh(p: Vec3, s: Float) = Math.toDegrees(kotlin.math.atan(PANEL_H / 2 * s / distOf(p)))
    val dx = kotlin.math.abs(azOf(a) - azOf(b)) * cos(Math.toRadians(elOf(a)))
    val dy = kotlin.math.abs(elOf(a) - elOf(b))
    return dx < hw(a, sa) + hw(b, sb) + gapDeg && dy < hh(a, sa) + hh(b, sb) + gapDeg
}

/** True if any two panels overlap in the view from the eye. */
fun overlaps(ps: List<loci.layout.Placement>, scales: List<Float>, gapDeg: Double = 1.0): Boolean {
    for (i in ps.indices) for (j in i + 1 until ps.size)
        if (panelsOverlap(ps[i].position, scales[i], ps[j].position, scales[j], gapDeg)) return true
    return false
}

/**
 * After a drag: if panel [id] (placement + its offset) overlaps another panel, return the offset that moves it the
 * smallest angular distance to a free spot inside the view cone; otherwise (or if no free spot exists) its offset unchanged.
 */
fun nudgeFree(ps: List<loci.layout.Placement>, scales: List<Float>, offsets: Map<String, Vec3>, id: String): Vec3 {
    val zero = Vec3(0f, 0f, 0f)
    fun pos(i: Int): Vec3 { val o = offsets[ps[i].conceptId] ?: zero; val p = ps[i].position; return Vec3(p.x + o.x, p.y + o.y, p.z + o.z) }
    val k = ps.indexOfFirst { it.conceptId == id }
    if (k < 0) return zero
    val cur = offsets[id] ?: zero
    fun free(c: Vec3) = ps.indices.none { it != k && panelsOverlap(c, scales[k], pos(it), scales[it]) }
    val here = pos(k)
    if (free(here)) return cur
    val base = ps[k].position
    val az = azOf(here); val el = elOf(here); val d = distOf(here)
    for (r in 1..45) for (t in 0 until 16) {
        val a = az + r * cos(Math.PI * t / 8); val e = el + r * sin(Math.PI * t / 8)
        if (kotlin.math.abs(a) > 33 || e > 11 || e < -24) continue
        val c = fromAngles(a, e, d)
        if (free(c)) return Vec3(c.x - base.x, c.y - base.y, c.z - base.z)
    }
    return cur
}

/** N1: is [pt] (room frame) inside the rectangle of a panel at [pos]/[yawDeg]/[scale]? Used to keep link dots off text. */
fun insidePanel(pt: Vec3, pos: Vec3, yawDeg: Float, scale: Float): Boolean {
    val a = Math.toRadians(yawDeg.toDouble())
    val dx = pt.x - pos.x; val dz = pt.z - pos.z
    val lx = dx * cos(a) - dz * sin(a) // inverse of localToRoom's rotation
    return kotlin.math.abs(lx) < PANEL_W / 2 * scale * 1.05 && kotlin.math.abs(pt.y - pos.y) < PANEL_H / 2 * scale * 1.05
}

/** On furniture the object stands under its card: the card's centre is this far above the surface. */
const val SEAT = 0.34f
fun seatOver(p: Vec3) = Vec3(p.x, p.y + SEAT * loci.layout.growth(p), p.z)
operator fun Vec3.minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
operator fun Vec3.plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
/** The yaw that turns a card at [p] toward the seat. */
fun facing(p: Vec3) = Math.toDegrees(kotlin.math.atan2(-p.x, -p.z).toDouble()).toFloat()
