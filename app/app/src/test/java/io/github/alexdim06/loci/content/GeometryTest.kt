package io.github.alexdim06.loci.content

import loci.layout.Vec3
import kotlin.test.Test
import kotlin.test.assertEquals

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
}
