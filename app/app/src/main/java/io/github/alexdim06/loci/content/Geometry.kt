package io.github.alexdim06.loci.content

import loci.layout.Vec3
import kotlin.math.cos
import kotlin.math.sin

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

/** True if any two panels overlap in the view from the eye (angular rectangles, small gap included). */
fun overlaps(ps: List<loci.layout.Placement>, scales: List<Float>, gapDeg: Double = 1.0): Boolean {
    fun d(p: loci.layout.Placement) = kotlin.math.sqrt((p.position.x * p.position.x + (p.position.y - EYE) * (p.position.y - EYE) + p.position.z * p.position.z).toDouble())
    fun el(p: loci.layout.Placement) = Math.toDegrees(kotlin.math.asin((p.position.y - EYE) / d(p)))
    fun az(p: loci.layout.Placement) = Math.toDegrees(kotlin.math.atan2(p.position.x.toDouble(), -p.position.z.toDouble()))
    fun hw(i: Int) = Math.toDegrees(kotlin.math.atan(PANEL_W / 2 * scales[i] / d(ps[i])))
    fun hh(i: Int) = Math.toDegrees(kotlin.math.atan(PANEL_H / 2 * scales[i] / d(ps[i])))
    for (i in ps.indices) for (j in i + 1 until ps.size) {
        val dx = kotlin.math.abs(az(ps[i]) - az(ps[j])) * kotlin.math.cos(Math.toRadians(el(ps[i])))
        val dy = kotlin.math.abs(el(ps[i]) - el(ps[j]))
        if (dx < hw(i) + hw(j) + gapDeg && dy < hh(i) + hh(j) + gapDeg) return true
    }
    return false
}

/** N1: is [pt] (room frame) inside the rectangle of a panel at [pos]/[yawDeg]/[scale]? Used to keep link dots off text. */
fun insidePanel(pt: Vec3, pos: Vec3, yawDeg: Float, scale: Float): Boolean {
    val a = Math.toRadians(yawDeg.toDouble())
    val dx = pt.x - pos.x; val dz = pt.z - pos.z
    val lx = dx * cos(a) - dz * sin(a) // inverse of localToRoom's rotation
    return kotlin.math.abs(lx) < PANEL_W / 2 * scale * 1.05 && kotlin.math.abs(pt.y - pos.y) < PANEL_H / 2 * scale * 1.05
}
