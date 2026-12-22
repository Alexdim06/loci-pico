package io.github.alexdim06.loci.content

import loci.ai.DemoRooms
import loci.flow.AppState
import loci.flow.Screen
import loci.layout.Vec3
import loci.quiz.PastWalk
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PersistTest {
    private val room = DemoRooms.all.first()

    @Test fun walkProgressAndOffsetsSurviveARoundTrip() {
        val q = room.concepts.take(4)
        val st = AppState(Screen.WalkTest(room, q, index = 2, correct = 1, missed = listOf(q[0]), before = "3 / 9, a day ago"), hasKey = false)
        val (back, off) = Persist.decode(Persist.encode(st, mapOf(room.concepts[0].id to Vec3(0.1f, -0.2f, 0f))), hasKey = true)!!
        assertEquals(st.screen, back.screen)
        assertEquals(true, back.hasKey)
        assertEquals(Vec3(0.1f, -0.2f, 0f), off[room.concepts[0].id])
    }

    @Test fun otherScreensRoundTrip() {
        for (s in listOf(Screen.Welcome(1), Screen.Pick, Screen.Exploring(room, 2), Screen.Result(room, 3, 4, listOf(room.concepts[1])), Screen.Result(room, 3, 4, emptyList(), "2 / 4, a day ago"))) {
            assertEquals(s, Persist.decode(Persist.encode(AppState(s), emptyMap()), false)!!.first.screen)
        }
    }

    @Test fun pastWalksRoundTripAndBadDataIsEmpty() {
        val walks = mapOf(room.id to PastWalk(room, mapOf(room.concepts[0].id to listOf(0.1f, 0f, -0.3f)), 7, 9, 123L))
        assertEquals(walks, Persist.decodeWalks(Persist.encodeWalks(walks)))
        assertEquals(emptyMap(), Persist.decodeWalks(null))
        assertEquals(emptyMap(), Persist.decodeWalks("{broken"))
    }

    @Test fun garbageIsRejected() {
        assertNull(Persist.decode("{not json", false))
        assertNull(Persist.decode("""{"screen":"walk"}""", false))
    }
}
