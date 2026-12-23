package io.github.alexdim06.loci.content

import com.pico.spatial.core.annotation.RequiredFullSpace
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.sense.base.SemanticLabelType.*
import com.pico.spatial.sense.plane.PlaneOrientation
import com.pico.spatial.sense.plane.PlaneTrackingManager
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.sense.world.WorldAnchor
import com.pico.spatial.sense.world.WorldTrackingManager
import com.pico.spatial.sense.world.WorldTrackingResult
import java.util.UUID
import kotlin.math.atan2
import kotlinx.coroutines.delay
import loci.layout.Surface
import loci.layout.Vec3
import loci.quiz.Seat

const val ROOM_PERMISSION = "com.picovr.permission.SPATIAL_DATA"

// The emulator calls the top of a table HORIZONTAL_DOWNWARD, so the kind of furniture decides, not the direction.
private val FLAT = setOf(PlaneOrientation.HORIZONTAL_UPWARD, PlaneOrientation.HORIZONTAL_DOWNWARD)
// An unknown plane counts when it is as long as a shelf; vases and lamps are unknown too.
private val TOPS = setOf(FLOOR, TABLE, CABINET, BED, SOFA, CHAIR, REFRIGERATOR, WASHING_MACHINE)

/** One look at the real room's flat tops, in [root]'s frame. Nothing is stored or sent. Empty if nothing was found in 6 seconds. */
@RequiredFullSpace
suspend fun scanRoom(root: Entity): List<Surface> {
    val probe = Entity().also { root.addChild(it) }
    val updates = PlaneTrackingManager.subscribeAnchorUpdate { } // without a subscriber the manager delivers nothing
    try {
        PlaneTrackingManager.start()
        var seen = 0
        repeat(12) {
            delay(500)
            val planes = PlaneTrackingManager.loadAllAnchors()
            if (planes.isNotEmpty() && planes.size == seen) return planes.filter { it.planeOrientation in FLAT && (it.semantics in TOPS || (it.semantics == UNKNOWN && maxOf(it.boundingBoxSize.x, it.boundingBoxSize.y) > 0.5f)) && it.indices.size >= 3 }.map { p ->
                probe.components[TransformComponent::class.java]!!.apply {
                    setPosition(root.convertPositionFrom(p.transform.position, null)); setQuaternion(root.convertRotationFrom(p.transform.quaternion, null))
                }
                val corners = p.vertices.map { v -> root.convertPositionFrom(v, probe).let { Vec3(it.x, it.y, it.z) } }
                Surface(p.semantics.name, p.indices.chunked(3).filter { it.size == 3 }.map { t -> t.map(corners::get) })
            }.also { s -> android.util.Log.i("Loci", "room: ${planes.size} planes, tops: " + s.joinToString { "${it.kind} %.2f".format(it.y) }) }
            seen = planes.size
        }
        return emptyList()
    } finally {
        updates.cancel(); PlaneTrackingManager.stop(); root.removeChild(probe); probe.destroy()
    }
}

/** Marks this room, so the places can be found again another day. Old marks no saved walk needs are removed. Null if the headset refuses. */
@RequiredFullSpace
suspend fun markRoom(root: Entity, keep: Set<String>): Seat? {
    (WorldTrackingManager.loadAnchor() as? WorldTrackingResult.Success)?.data?.filter { it.name == MARK && it.anchorUUID.toString() !in keep }?.forEach { WorldTrackingManager.removeAnchor(it.anchorUUID) }
    val made = WorldTrackingManager.createAnchor(root.convertPositionTo(Vector3(0f, 0f, 0f), null), EulerAngles(0f, 0f, 0f), MARK)
    return (made as? WorldTrackingResult.Success)?.data?.let { seatOf(it, root) }
}

/** The mark [id] as it stands now, or null if this is another room. */
@RequiredFullSpace
suspend fun findMark(id: String, root: Entity): Seat? {
    if (id.isEmpty()) return null
    val found = WorldTrackingManager.loadAnchor(arrayOf(UUID.fromString(id))) as? WorldTrackingResult.Success
    return found?.data?.firstOrNull { it.anchorUUID.toString() == id }?.let { seatOf(it, root) }
}

private const val MARK = "strange-room"

private fun seatOf(a: WorldAnchor, root: Entity): Seat {
    val p = root.convertPositionFrom(a.transform.position, null)
    val q = root.convertRotationFrom(a.transform.quaternion, null)
    return Seat(a.anchorUUID.toString(), p.x, p.y, p.z, Math.toDegrees(2.0 * atan2(q.y, q.w)).toFloat())
}
