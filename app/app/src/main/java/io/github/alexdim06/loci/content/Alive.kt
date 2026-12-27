package io.github.alexdim06.loci.content

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** How an awake object moves, in its own frame: metres, degrees and size factors. */
data class Pose(val dx: Float = 0f, val dy: Float = 0f, val yaw: Float = 0f, val roll: Float = 0f, val wide: Float = 1f, val tall: Float = 1f)

enum class Motion { SWAY, HOP, PUMP, RIDE, TURN }

private val MOTIONS = mapOf(
    Motion.HOP to listOf("human_heart_sa_node", "photosynthesis_photolysis", "how_vaccines_work_vaccine", "how_vaccines_work_t_cells", "how_vaccines_work_herd", "how_vaccines_work_booster", "history_of_computing_smartphone", "spanish_greetings_buenos_dias", "spanish_greetings_me_llamo", "spanish_greetings_mucho_gusto", "first_ten_elements_nitrogen"),
    Motion.PUMP to listOf("human_heart_left_ventricle", "human_heart_right_ventricle", "human_heart_lungs", "how_vaccines_work_innate", "how_vaccines_work_pathogen", "photosynthesis_equation", "photosynthesis_stomata", "first_ten_elements_hydrogen", "first_ten_elements_boron", "spare_soda", "spare_popcorn", "spare_ice_cream"),
    Motion.RIDE to listOf("human_heart_tricuspid", "how_vaccines_work_b_cells", "first_ten_elements_fluorine", "first_ten_elements_carbon"),
    Motion.TURN to listOf("photosynthesis_calvin", "history_of_computing_analytical_engine", "history_of_computing_microprocessor", "first_ten_elements_beryllium"),
).flatMap { (m, files) -> files.map { it to m } }.toMap()

/** Size of an object [t] seconds after its stone broke: it springs up and settles within a second. */
fun spring(t: Double): Float = if (t !in 0.0..1.2) 1f else (1 + 0.38 * kotlin.math.exp(-4.5 * t) * kotlin.math.cos(15 * t)).toFloat()

/** Degrees an object leans [t] seconds after a wrong answer: it shakes its head. */
fun shake(t: Double): Float = if (t !in 0.0..1.0) 0f else (16 * kotlin.math.exp(-3.5 * t) * sin(26 * t)).toFloat()

fun motionOf(file: String) = MOTIONS[file] ?: Motion.SWAY

/** Everything moves on the same pulse of 70 beats a minute; [phase] (0..1) keeps neighbours from moving as one. */
fun pose(m: Motion, seconds: Double, phase: Float): Pose {
    val p = seconds * 70 / 60 + phase
    fun wave(period: Double) = sin(2 * PI * p / period).toFloat()
    return when (m) {
        Motion.SWAY -> Pose(dy = 0.012f * wave(4.0), yaw = 14 * wave(6.0), roll = 4 * wave(4.0))
        Motion.HOP -> Pose(dy = 0.06f * abs(wave(2.0)), yaw = 10 * wave(4.0), roll = 7 * wave(2.0))
        Motion.PUMP -> (beat(p * 60 / 70) - 1).let { Pose(yaw = 10 * wave(8.0), wide = 1 + it * 2.2f, tall = 1 - it * 0.7f) }
        Motion.RIDE -> Pose(dx = 0.035f * wave(5.0), yaw = 25 * wave(5.0), roll = 3 * wave(1.0))
        Motion.TURN -> Pose(dy = 0.012f * wave(4.0), yaw = (p * 24 % 360).toFloat())
    }
}
