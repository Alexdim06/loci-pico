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
