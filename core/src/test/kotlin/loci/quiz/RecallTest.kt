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

    @Test fun saysHowLongAgo() {
        assertEquals("7 / 9, just now", pastScore(walk("a", 60_000), now))
        assertEquals("7 / 9, just now", pastScore(walk("a", -DAY_MS), now))
        assertEquals("7 / 9, 1 hour ago", pastScore(walk("a", 3_600_000), now))
        assertEquals("7 / 9, 23 hours ago", pastScore(walk("a", DAY_MS - 1), now))
        assertEquals("7 / 9, a day ago", pastScore(walk("a", DAY_MS), now))
        assertEquals("7 / 9, 3 days ago", pastScore(walk("a", 3 * DAY_MS), now))
    }
}
