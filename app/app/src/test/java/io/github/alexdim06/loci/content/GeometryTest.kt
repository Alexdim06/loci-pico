package io.github.alexdim06.loci.content

import loci.layout.Vec3
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GeometryTest {
    @Test fun yawZeroKeepsOffsetAndYaw90SwapsAxes() {
        val p = Vec3(1f, 2f, -3f)
        val a = localToRoom(p, 0f, Vec3(0.5f, 0.1f, 0f))
        assertEquals(1.5f, a.x, 1e-5f); assertEquals(2.1f, a.y, 1e-5f); assertEquals(-3f, a.z, 1e-5f)
        val b = localToRoom(p, 90f, Vec3(0.5f, 0f, 0f))
        assertEquals(1f, b.x, 1e-5f); assertEquals(-3.5f, b.z, 1e-5f)
    }
}

class FlightTest {
    @Test fun anObjectStartsWhereItWasAndEndsExactlyOnItsPlace() {
        val a = Vec3(0f, 1.5f, -1.75f); val b = Vec3(1f, 0.8f, -2f)
        assertEquals(a, flight(a, b, -3f).first)
        flight(a, b, 9f).let { (p, done) -> assertEquals(1f, done); assertEquals(0f, kotlin.math.abs(p.x - b.x) + kotlin.math.abs(p.y - b.y) + kotlin.math.abs(p.z - b.z), 1e-5f) }
    }
}

class NudgeTest {
    @Test fun droppedObjectIsPushedOffTheOneItCovers() {
        for (room in loci.ai.DemoRooms.all) for (to in listOf(1, room.concepts.lastIndex)) {
            val ps = loci.layout.layoutRoom(room)
            val onto = ps[to].position - ps[0].position // onto the one to its right, then across the seam to its left
            val off = nudgeFree(ps, 0.8f, mapOf(ps[0].conceptId to onto), ps[0].conceptId)
            val moved = ps[0].position + off
            assertTrue(ps.drop(1).none { panelsOverlap(moved, 0.8f, it.position, 0.8f) }, "${room.id}: still overlapping")
        }
    }

    @Test fun anAwakeObjectMovesButStaysInItsPlace() {
        for (m in Motion.entries) {
            val ps = (0..600).map { pose(m, it / 30.0, 0.3f) }
            assertTrue(ps.toSet().size > 100, "$m stands still")
            assertTrue(ps.all { kotlin.math.abs(it.dx) <= 0.13f && it.dy in -0.02f..0.07f && it.wide in 0.95f..1.2f && it.tall in 0.9f..1.05f }, "$m")
        }
    }

    @Test fun heartBeatsOncePerCycleAndStaysSmall() {
        val period = 60.0 / 70
        val v = (0..200).map { beat(it * period / 200) }
        assertTrue(v.all { it in 1f..1.08f }); assertTrue(v.max() > 1.06f)
        assertTrue(kotlin.math.abs(beat(0.1) - beat(0.1 + period)) < 1e-3)
    }

    @Test fun everyConceptHasItsObjectAndEveryHeartIdeaItsPart() {
        val files = java.io.File("src/main/assets/models").listFiles()!!.associate { it.name to it.length() }
        for (room in loci.ai.DemoRooms.all) for (c in room.concepts) {
            assertTrue((files["${room.id}_${c.id}.glb"] ?: 0) in 1..900_000, "${room.id}_${c.id}")
            if (room.id == "human_heart") assertTrue("heart_${c.id}.glb" in files && c.id in HEART_PARTS, c.id)
        }
    }

    @Test fun everyObjectTheAiCanChooseHasItsModel() {
        val files = java.io.File("src/main/assets/models").list().orEmpty().toSet()
        assertEquals(62, loci.model.Props.ALL.size)
        loci.model.Props.ALL.values.forEach { assertTrue("$it.glb" in files, it) }
    }
}
