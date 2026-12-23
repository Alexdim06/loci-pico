package loci.hands

import loci.layout.Vec3
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HandGrabTest {
    private val head = Vec3(0f, 1.5f, 0f)
    private val room = mapOf("ahead" to Vec3(0f, 1.5f, -1.5f), "right" to Vec3(1.5f, 1.5f, 0f))
    private fun HandGrab.at(x: Float, z: Float, gap: Float, targets: Map<String, Vec3> = room) =
        update(head, Vec3(x, 1.5f + gap / 2, z), Vec3(x, 1.5f - gap / 2, z), targets)

    @Test fun pinchingWhereYouSeeAnObjectMovesItWithTheHand() {
        val g = HandGrab()
        assertNull(g.at(0f, -0.5f, 0.06f)); assertEquals("ahead", g.aim)
        assertNull(g.at(0f, -0.5f, 0.01f)); assertEquals("ahead", g.id)
        val d = g.at(0.1f, -0.5f, 0.01f)!!
        assertTrue(abs(d.x - 0.3f) < 0.001f) // three times as far away, so three times the movement
        g.at(0.1f, -0.5f, 0.06f); assertNull(g.id)
    }

    @Test fun nothingUnderTheHandMeansNothingIsGrabbedLater() {
        val g = HandGrab()
        g.at(-0.4f, -0.4f, 0.06f); g.at(-0.4f, -0.4f, 0.01f)
        assertNull(g.id)
        assertNull(g.at(0f, -0.5f, 0.01f)); assertNull(g.id) // sweeping a closed pinch over an object does not take it
    }

    @Test fun aHandThatAppearsPinchedOrDisappearsHoldsNothing() {
        val g = HandGrab()
        g.at(0f, -0.5f, 0.01f); assertNull(g.id)
        g.at(0f, -0.5f, 0.06f); g.at(0f, -0.5f, 0.01f); assertEquals("ahead", g.id)
        g.update(head, null, null, room); assertNull(g.id)
        g.at(0f, -0.5f, 0.01f); assertNull(g.id)
    }

    @Test fun aShakyPinchKeepsItAndASmallTrembleDoesNotMoveIt() {
        val g = HandGrab()
        g.at(0f, -0.5f, 0.06f); g.at(0f, -0.5f, 0.01f)
        assertNull(g.at(0.005f, -0.5f, 0.03f)); assertEquals("ahead", g.id)
        g.at(0.05f, -0.5f, 0.01f, mapOf("other" to head)); assertNull(g.id) // the object left the screen
    }
}
