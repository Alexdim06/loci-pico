package loci.layout

import loci.ai.DemoRooms
import loci.model.Concept
import loci.model.Link
import loci.model.Room
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

fun concept(id: String, group: Int = 0) = Concept(id, id, "s", "m", "cube", group, "q?", "a")

fun room(concepts: List<Concept>, links: List<Link> = emptyList()) = Room("r", "R", "t", concepts, links)

class LayoutTest {
    private val rooms = DemoRooms.all + DemoRooms.taste + (3..12).map { n -> room((0 until n).map { concept("c$it") }) }

    @Test fun everyIdeaStandsOnceInItsOrderStartingAhead() = rooms.forEach { r ->
        val ps = layoutRoom(r)
        assertEquals(r.concepts.map { it.id }, ps.map { it.conceptId })
        if (closes(r)) assertEquals(0f, heading(ps[0].position), 1e-3f)
    }

    /** Cards are 0.56 m wide on the ring, so neighbours need more than that between them. */
    @Test fun neighboursNeverTouch() = rooms.forEach { r ->
        val ps = layoutRoom(r)
        for (a in ps) for (b in ps) if (a !== b)
            assertTrue(hypot(a.position.x - b.position.x, a.position.z - b.position.z) > 0.65f, "${r.id} ${a.conceptId} ${b.conceptId}")
    }

    @Test fun fewObjectsStayInFrontAndManyCloseTheCircle() {
        assertTrue(layoutRoom(DemoRooms.taste).all { abs(heading(it.position)) <= 36.1f })
        val heart = layoutRoom(DemoRooms.all.first { it.id == "human_heart" })
        assertEquals(40f, turn(heading(heart.last().position), heading(heart.first().position)), 1e-2f)
    }

    @Test fun yawFacesThePlayer() = rooms.forEach { r -> layoutRoom(r).forEach {
        val yaw = Math.toRadians(it.yawDeg.toDouble())
        assertTrue((sin(yaw) * -it.position.x + cos(yaw) * -it.position.z) / RING_RADIUS > 0.999, it.conceptId)
    } }

    @Test fun turnTakesTheShortWay() {
        assertEquals(20f, turn(350f, 10f), 1e-3f)
        assertEquals(-20f, turn(10f, -10f), 1e-3f)
        assertEquals(-20f, turn(-170f, 170f), 1e-3f)
        assertEquals(90f, heading(Vec3(1f, 0f, 0f)), 1e-3f)
    }

    @Test fun theStreamGoesRoundThePlayerNotThroughThem() {
        val a = around(170f, 1.75f, 1f); val b = around(-120f, 1.75f, 2f)
        for (i in 0..10) arcBetween(a, b, i / 10f).let { assertEquals(1.75f, hypot(it.x, it.z), 1e-3f) }
        val end = arcBetween(a, b, 1f)
        assertEquals(b.x, end.x, 1e-3f); assertEquals(b.y, end.y, 1e-3f); assertEquals(b.z, end.z, 1e-3f)
    }
}
