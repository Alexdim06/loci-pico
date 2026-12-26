package loci.quiz

import loci.model.Room
import kotlin.test.*

class RecallTest {
    private val now = 10 * DAY_MS
    private fun walk(id: String, ago: Long) = PastWalk(Room(id, id, id, emptyList()), emptyMap(), 7, 9, now - ago)

    @Test fun offersTheLongestWaitingWalkOnceItIsADayOld() {
        assertNull(nextRecall(emptyList(), now))
        assertEquals("b", nextRecall(listOf(walk("a", 7_200_000), walk("b", 60_000)), now)!!.room.id)
        assertEquals("b", nextRecall(listOf(walk("a", 60_000), walk("b", 3 * DAY_MS), walk("c", DAY_MS)), now)!!.room.id)
        assertEquals("a", nextRecall(listOf(walk("a", 60_000), walk("b", DAY_MS - 1)), now)!!.room.id)
    }

    @Test fun waitsLongerAfterEveryPerfectWalkOnItsDay() {
        val first = walk("a", DAY_MS)
        assertEquals(0, nextStep(null, true, now))
        assertEquals(1, nextStep(first, true, now))
        assertEquals(0, nextStep(first, false, now))
        assertEquals(2, nextStep(first.copy(step = 2), true, now), "a day later is too early for the 7-day step")
        assertEquals(3, nextStep(walk("a", 7 * DAY_MS).copy(step = 2), true, now))
        assertEquals(4, nextStep(walk("a", 99 * DAY_MS).copy(step = 4), true, now))
        val due = walk("late", 2 * DAY_MS); val resting = walk("resting", 5 * DAY_MS).copy(step = 2)
        assertEquals("late", nextRecall(listOf(resting, due), now)!!.room.id)
    }

    @Test fun saysHowLongAgo() {
        assertEquals("7 / 9, just now", pastScore(walk("a", 60_000), now))
        assertEquals("7 / 9, just now", pastScore(walk("a", -DAY_MS), now))
        assertEquals("7 / 9, 1 hour ago", pastScore(walk("a", 3_600_000), now))
        assertEquals("7 / 9, 23 hours ago", pastScore(walk("a", DAY_MS - 1), now))
        assertEquals("7 / 9, a day ago", pastScore(walk("a", DAY_MS), now))
        assertEquals("7 / 9, 3 days ago", pastScore(walk("a", 3 * DAY_MS), now))
    }

    @Test fun `places move with the room when the headset starts facing another way`() {
        val shelf = loci.layout.Vec3(1f, 0.9f, -2f)
        val now = carry(shelf, Seat("a"), Seat("a", 0.5f, 0.1f, 0f, 90f))
        assertEquals(listOf(-1.5f, 1f, -1f), listOf(now.x, now.y, now.z).map { Math.round(it * 1000) / 1000f })
        val back = carry(now, Seat("a", 0.5f, 0.1f, 0f, 90f), Seat("a"))
        assertEquals(listOf(1f, 0.9f, -2f), listOf(back.x, back.y, back.z).map { Math.round(it * 1000) / 1000f })
    }
}
