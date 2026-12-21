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
fun fitToView(ps: List<loci.layout.Placement>, topDeg: Float = 16f, maxHeightDeg: Float = 34f, azMaxDeg: Float = 32f): Fit {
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
    return Fit(out, scales)
}
