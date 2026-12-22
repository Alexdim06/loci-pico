package loci.quiz

import loci.layout.Vec3
import kotlin.math.acos
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** How close the player put an object: [cm] off, and whether its own spot was the nearest one. */
data class Landing(val cm: Int, val right: Boolean)

private const val EYE = 1.5f

/** Only the direction from the seat counts, measured at the real spot's distance: depth is hard to judge with a pinch. */
fun landing(id: String, guess: Vec3, spots: Map<String, Vec3>): Landing {
    fun len(v: Vec3) = sqrt(v.x * v.x + (v.y - EYE) * (v.y - EYE) + v.z * v.z)
    fun angle(v: Vec3) = acos(((guess.x * v.x + (guess.y - EYE) * (v.y - EYE) + guess.z * v.z) / (len(guess) * len(v))).coerceIn(-1f, 1f))
    val own = spots.getValue(id)
    return Landing((angle(own) * len(own) * 100).roundToInt(), spots.minBy { angle(it.value) }.key == id)
}
