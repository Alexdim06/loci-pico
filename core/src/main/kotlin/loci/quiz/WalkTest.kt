package loci.quiz

import loci.layout.Placement
import loci.layout.Vec3
import loci.model.Concept
import loci.model.Room
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Route row by row (inner ring first, lower tier first), snaking left->right then right->left. Unplaced go last.
 *  Rows come from the original layout; [now] holds current positions, so an object moved left is visited as left. */
fun walkOrder(room: Room, placements: List<Placement>, now: Map<String, Vec3> = emptyMap()): List<Concept> {
    val byId = placements.associateBy { it.conceptId }
    val (placed, unplaced) = room.concepts.partition { it.id in byId }
    fun rowKey(c: Concept) = byId.getValue(c.id).position.let { p ->
        (sqrt(p.x * p.x + p.z * p.z) * 100).roundToInt() to (p.y * 100).roundToInt()
    }
    fun azimuth(c: Concept) = (now[c.id] ?: byId.getValue(c.id).position).let { atan2(it.x, -it.z) }
    val rows = placed.groupBy(::rowKey).toSortedMap(compareBy<Pair<Int, Int>> { it.first }.thenBy { it.second })
    return rows.values.flatMapIndexed { i, row ->
        row.sortedBy(::azimuth).let { if (i % 2 == 0) it else it.reversed() }
    } + unplaced
}
