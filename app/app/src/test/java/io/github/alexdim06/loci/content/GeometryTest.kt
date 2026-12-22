package io.github.alexdim06.loci.content

import loci.layout.Vec3
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GeometryTest {
    @Test fun dotsAreEvenlySpacedBetweenEndpoints() {
        val d = linkDots(Vec3(0f, 0f, 0f), Vec3(7f, 0f, 0f), 6)
        assertEquals(6, d.size)
        assertEquals(1f, d.first().x, 1e-5f)
        assertEquals(6f, d.last().x, 1e-5f)
    }

    @Test fun yawZeroKeepsOffsetAndYaw90SwapsAxes() {
        val p = Vec3(1f, 2f, -3f)
        val a = localToRoom(p, 0f, Vec3(0.5f, 0.1f, 0f))
        assertEquals(1.5f, a.x, 1e-5f); assertEquals(2.1f, a.y, 1e-5f); assertEquals(-3f, a.z, 1e-5f)
        val b = localToRoom(p, 90f, Vec3(0.5f, 0f, 0f))
        assertEquals(1f, b.x, 1e-5f); assertEquals(-3.5f, b.z, 1e-5f)
    }

    @Test fun fitKeepsEveryDemoRoomInsideTheViewCone() {
        for (room in loci.ai.DemoRooms.all) {
            val fit = fitToView(loci.layout.layoutRoom(room))
            assertEquals(room.concepts.size, fit.placements.size)
            for (p in fit.placements) {
                val el = Math.toDegrees(kotlin.math.atan2((p.position.y - 1.5f).toDouble(), kotlin.math.hypot(p.position.x.toDouble(), p.position.z.toDouble())))
                assert(el < 12 && el > -25) { "${room.id} elevation $el" }
                assert(kotlin.math.abs(Math.toDegrees(kotlin.math.atan2(p.position.x.toDouble(), -p.position.z.toDouble()))) <= 33) { room.id }
            }
        }
    }

    @Test fun noTwoPanelsOverlapInAnyDemoRoom() {
        for (room in loci.ai.DemoRooms.all) {
            val fit = fitToView(loci.layout.layoutRoom(room))
            assert(!overlaps(fit.placements, fit.scales)) { "${room.id} overlaps; min scale ${fit.scales.min()}" }
            println("${room.id}: scale ${fit.scales.min()}..${fit.scales.max()}")
        }
    }
}

class NudgeTest {
    @Test fun droppedPanelIsPushedOffTheOneItCovers() {
        for (room in loci.ai.DemoRooms.all) {
            val fit = fitToView(loci.layout.layoutRoom(room))
            val ps = fit.placements
            val a = ps[0]; val b = ps[1]
            // drop panel 0 exactly onto panel 1
            val onto = Vec3(b.position.x - a.position.x, b.position.y - a.position.y, b.position.z - a.position.z)
            val off = nudgeFree(ps, fit.scales, mapOf(a.conceptId to onto), a.conceptId)
            val moved = ps.mapIndexed { i, p -> if (i == 0) loci.layout.Placement(p.conceptId, Vec3(p.position.x + off.x, p.position.y + off.y, p.position.z + off.z), p.yawDeg) else p }
            assert(!overlaps(moved, fit.scales)) { "${room.id}: still overlapping after nudge" }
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
        assertEquals(54, loci.model.Props.ALL.size)
        loci.model.Props.ALL.values.forEach { assertTrue("$it.glb" in files, it) }
    }
}
