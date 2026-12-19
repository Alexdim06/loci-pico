package loci.layout

import loci.model.Concept
import loci.model.Room
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

data class Vec3(val x: Float, val y: Float, val z: Float)

/** yawDeg: rotation about +Y; 0 means the panel's front faces +Z (toward a user at origin looking -Z). */
data class Placement(val conceptId: String, val position: Vec3, val yawDeg: Float)

data class LayoutConfig(
    val baseRadius: Float = 1.3f,
    val ringGap: Float = 0.35f,
    val maxRadius: Float = 2.0f,
    val eyeHeight: Float = 1.5f,
    val arcDeg: Float = 120f,          // seated mode: centres within ±60° yaw
    val panelWidth: Float = 0.7f,
    val panelHeight: Float = 0.45f,
    val minGap: Float = 0.25f,
    val rowGapDeg: Float = 1.5f,       // vertical angular gap between rows
    val centerElevationDeg: Float = -5f, // the whole stack sits slightly below eye level
)

/**
 * Seated layout: group k -> ring k (clamped so radius <= maxRadius); a full ring spills outward, and the
 * outermost ring gets extra height tiers instead of going farther. Rows (ring, tier) are stacked like stadium seating, inner rows lowest, each row
 * in its own elevation band, so no panel hides another from the user's eye. Deterministic.
 */
fun layoutRoom(room: Room, cfg: LayoutConfig = LayoutConfig()): List<Placement> {
    val ringCount = ((cfg.maxRadius - cfg.baseRadius) / cfg.ringGap + 1e-4f).toInt() + 1
    val byRing = room.concepts.groupBy { it.group.coerceIn(0, ringCount - 1) }
    data class Row(val r: Float, val step: Double, val items: List<Concept>)
    val rows = mutableListOf<Row>()
    var queue = emptyList<Concept>()
    for (ring in 0 until ringCount) {
        queue = chainByLinks(queue + byRing[ring].orEmpty(), room)
        val r = cfg.baseRadius + ring * cfg.ringGap
        val step = 2 * asin((cfg.panelWidth + cfg.minGap) / (2.0 * r)) * 180 / PI // min centre spacing, deg
        val cap = (cfg.arcDeg / step).toInt() + 1
        // A full ring spills into the next one; the outermost ring stacks height tiers instead of going farther.
        val take = if (ring == ringCount - 1) queue.size else minOf(cap, queue.size)
        queue.take(take).chunked(cap).forEach { rows += Row(r, step, it) }
        queue = queue.drop(take)
    }
    val total = rows.sumOf { 2 * atan(cfg.panelHeight / 2.0 / it.r) * 180 / PI + cfg.rowGapDeg } - cfg.rowGapDeg
    var bottomDeg = cfg.centerElevationDeg - total / 2
    return rows.flatMapIndexed { rowIdx, row ->
        val yBottom = cfg.eyeHeight + row.r * tan(bottomDeg * PI / 180)
        val y = (yBottom + cfg.panelHeight / 2).toFloat()
        bottomDeg = atan((yBottom + cfg.panelHeight - cfg.eyeHeight) / row.r) * 180 / PI + cfg.rowGapDeg
        val n = row.items.size
        val span = (n - 1) * row.step
        // Odd rows shift by half a step when the arc has room, so outer markers peek between inner panels.
        val shift = if (rowIdx % 2 == 1 && span / 2 + row.step / 2 <= cfg.arcDeg / 2) row.step / 2 else 0.0
        row.items.mapIndexed { i, c ->
            val deg = -span / 2 + i * row.step + shift // negative = left of forward
            val a = deg * PI / 180
            Placement(c.id, Vec3((row.r * sin(a)).toFloat(), y, (-row.r * cos(a)).toFloat()), (-deg).toFloat())
        }
    }
}

/** Greedy: keep input order, but pull a linked concept right after its neighbour when one is waiting. */
private fun chainByLinks(concepts: List<Concept>, room: Room): List<Concept> {
    val left = concepts.toMutableList()
    val out = mutableListOf<Concept>()
    while (left.isNotEmpty()) {
        val last = out.lastOrNull()
        val next = last?.let { l ->
            left.firstOrNull { c -> room.links.any { (it.from == l.id && it.to == c.id) || (it.to == l.id && it.from == c.id) } }
        } ?: left.first()
        out += next
        left -= next
    }
    return out
}
