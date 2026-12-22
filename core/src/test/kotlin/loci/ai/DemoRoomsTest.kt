package loci.ai

import loci.model.validateRoom
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DemoRoomsTest {
    @Test fun allDemoRoomsLoadAndValidate() {
        assertEquals(6, DemoRooms.all.size)
        assertEquals(DemoRooms.all.size, DemoRooms.all.map { it.id }.toSet().size)
        for (r in DemoRooms.all) {
            assertEquals(emptyList(), validateRoom(r), r.id)
            assertTrue(r.concepts.size in 7..10, r.id)
            assertEquals(setOf(0, 1, 2), r.concepts.map { it.group }.toSet(), r.id)
            assertTrue(r.links.isNotEmpty(), r.id)
            assertEquals("demo", r.source)
        }
    }

    /** The test shows only the object, so a question that names the idea gives the answer away. */
    @Test fun noQuestionNamesItsIdeaAndEveryAnswerDoes() {
        fun plain(s: String) = s.lowercase().substringBefore(" (").filter { it.isLetterOrDigit() }
        for (r in DemoRooms.all) for (c in r.concepts) {
            assertTrue(plain(c.title) !in plain(c.question), c.question)
            assertTrue(plain(c.answer) !in plain(c.question), c.question)
            assertTrue(plain(c.answer) in plain(c.title) || c.id in setOf("sa_node", "equation"), "${c.title}: ${c.answer}")
        }
    }

    @Test fun closestDemoMatchesKeywords() {
        assertEquals("human_heart", DemoRooms.closestDemo("How does the heart pump blood?").id)
        assertEquals("photosynthesis", DemoRooms.closestDemo("photosynthesis in plants").id)
        assertEquals("how_vaccines_work", DemoRooms.closestDemo("mRNA vaccines").id)
        assertEquals("spanish_greetings", DemoRooms.closestDemo("learn Spanish").id)
    }

    @Test fun closestDemoFallsBackToFirst() {
        assertEquals(DemoRooms.all.first(), DemoRooms.closestDemo("medieval jousting"))
        assertEquals(null, DemoRooms.closestDemoOrNull("medieval jousting"))
    }
}
