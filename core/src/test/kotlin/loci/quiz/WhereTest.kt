package loci.quiz

import loci.layout.Vec3
import kotlin.test.Test
import kotlin.test.assertEquals

class WhereTest {
    private val spots = mapOf("left" to Vec3(-1f, 1.5f, -1f), "right" to Vec3(1f, 1.5f, -1f))

    @Test fun nearestSpotDecidesAndDepthDoesNotCount() {
        assertEquals(Landing(0, true), landing("left", Vec3(-1f, 1.5f, -1f), spots))
        assertEquals(Landing(0, true), landing("left", Vec3(-0.5f, 1.5f, -0.5f), spots))
        assertEquals(Landing(222, false), landing("left", Vec3(1f, 1.5f, -1f), spots)) // 90 degrees at 1.41 m
        assertEquals(true, landing("right", Vec3(0.2f, 1.3f, -1f), spots).right)
    }
}
