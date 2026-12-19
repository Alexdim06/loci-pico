package loci.layout

import loci.ai.DemoRooms
import loci.model.Concept
import loci.model.Link
import loci.model.Room
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

fun concept(id: String, group: Int = 0) = Concept(id, id, "s", "m", "cube", group, "q?", "a")

fun room(concepts: List<Concept>, links: List<Link> = emptyList()) = Room("r", "R", "t", concepts, links)

class LayoutTest {
    private val cfg = LayoutConfig()
    private val mixed = room((0 until 4).map { concept("g0_$it") } + (0 until 5).map { concept("g1_$it", 1) } + listOf(concept("g3", 3)))
    private val twelve = room((0 until 12).map { concept("c$it") })
    private val rooms = DemoRooms.all + mixed + twelve + room((0 until 12).map { concept("o$it", 2) })

    private fun radius(p: Placement) = hypot(p.position.x, p.position.z)
    private fun azimuthDeg(p: Placement) = Math.toDegrees(atan2(p.position.x, -p.position.z).toDouble())
    private fun elevDeg(y: Float, r: Float) = Math.toDegrees(atan(((y - cfg.eyeHeight) / r).toDouble()))

    @Test fun demoRoomsLoaded() = assertEquals(6, DemoRooms.all.size)

    @Test fun everyConceptPlacedOnce() = rooms.forEach { r ->
        assertEquals(r.concepts.map { it.id }.sorted(), layoutRoom(r).map { it.conceptId }.sorted())
    }

    // Panels as seen from the eye: angular rectangles must not intersect (covers overlap and occlusion).
    @Test fun noOcclusionOrOverlap() = rooms.forEach { room ->
        val p = layoutRoom(room)
        for (i in p.indices) for (j in i + 1 until p.size) {
            val a = p[i]; val b = p[j]
            val ra = radius(a); val rb = radius(b)
            val azGap = abs(azimuthDeg(a) - azimuthDeg(b))
            val azHalf = Math.toDegrees(atan(cfg.panelWidth / 2.0 / ra) + atan(cfg.panelWidth / 2.0 / rb))
            val h = cfg.panelHeight / 2
            val elOverlap = elevDeg(a.position.y - h, ra) < elevDeg(b.position.y + h, rb) &&
                elevDeg(b.position.y - h, rb) < elevDeg(a.position.y + h, ra)
            assertTrue(azGap >= azHalf || !elOverlap, "${room.id}: ${a.conceptId} hides/overlaps ${b.conceptId}")
        }
    }

    @Test fun seatedArcAndDistance() = rooms.forEach { room ->
        layoutRoom(room).forEach {
            assertTrue(abs(azimuthDeg(it)) <= 60.0 + 1e-3, "${it.conceptId} at ${azimuthDeg(it)}")
            assertTrue(radius(it) in 1.2f..2.0f + 1e-4f, "${it.conceptId} at ${radius(it)} m")
            assertTrue(it.position.y in 0.5f..2.3f, "${it.conceptId} y=${it.position.y}")
        }
    }

    @Test fun deterministic() = assertEquals(layoutRoom(mixed), layoutRoom(mixed))

    @Test fun fullRingSpillsOutward() {
        val radii = layoutRoom(twelve).map { (radius(it) * 100).toInt() }
        assertEquals(listOf(130, 165, 200), radii.distinct().sorted())
    }

    @Test fun outermostRingAddsHeightTierNotDistance() {
        val p = layoutRoom(room((0 until 12).map { concept("c$it", 2) }))
        assertEquals(1, p.map { (radius(it) * 100).toInt() }.toSet().size, "same ring")
        assertTrue(p.map { it.position.y }.toSet().size > 1, "extra height tiers")
    }

    @Test fun yawFacesOrigin() = layoutRoom(mixed).forEach {
        val yaw = Math.toRadians(it.yawDeg.toDouble())
        val dot = (sin(yaw) * -it.position.x + cos(yaw) * -it.position.z) / radius(it)
        assertTrue(dot > 0.999, "${it.conceptId} dot=$dot")
    }

    @Test fun linkedConceptsAdjacent() {
        val r = room(listOf(concept("a"), concept("b"), concept("c")), listOf(Link("a", "c")))
        assertEquals(listOf("a", "c", "b"), layoutRoom(r).map { it.conceptId })
    }

    @Test fun emptyRoom() = assertEquals(emptyList(), layoutRoom(room(emptyList())))
}
