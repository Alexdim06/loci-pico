package loci.model

import kotlin.test.Test
import kotlin.test.assertTrue

class RoomValidatorTest {
    private fun c(id: String) = Concept(id, "T $id", "summary", "mnemonic", "cube", 0, "q?", "a")
    private val ok = Room("r", "Room", "topic", listOf(c("a"), c("b"), c("c")), listOf(Link("a", "b")))

    private fun assertError(room: Room, fragment: String) {
        val errs = validateRoom(room)
        assertTrue(errs.any { fragment in it }, "expected '$fragment' in $errs")
    }

    @Test fun validRoomHasNoErrors() = assertTrue(validateRoom(ok).isEmpty())
    @Test fun tooFewConcepts() = assertError(ok.copy(concepts = ok.concepts.take(2), links = emptyList()), "3..12")
    @Test fun tooManyConcepts() = assertError(ok.copy(concepts = (1..13).map { c("x$it") }, links = emptyList()), "3..12")
    @Test fun blankId() = assertError(ok.copy(concepts = ok.concepts + c(" ")), "id is blank")
    @Test fun duplicateId() = assertError(ok.copy(concepts = ok.concepts + c("a")), "duplicate")
    @Test fun blankTitle() = assertError(ok.copy(title = ""), "room title")
    @Test fun blankFields() {
        val base = c("d")
        listOf(base.copy(title = " ") to "title", base.copy(summary = "") to "summary", base.copy(mnemonic = "") to "mnemonic",
            base.copy(question = "") to "question", base.copy(answer = "") to "answer")
            .forEach { (bad, f) -> assertError(ok.copy(concepts = ok.concepts + bad), "$f is blank") }
    }
    @Test fun longSummary() = assertError(ok.copy(concepts = ok.concepts + c("d").copy(summary = "x".repeat(241))), "summary longer")
    @Test fun longAnswer() = assertError(ok.copy(concepts = ok.concepts + c("d").copy(answer = "x".repeat(61))), "answer longer")
    @Test fun badMarker() = assertError(ok.copy(concepts = ok.concepts + c("d").copy(marker = "dragon")), "unknown marker")
    @Test fun badGroup() = assertError(ok.copy(concepts = ok.concepts + c("d").copy(group = 3)), "group 3")
    @Test fun missingLinkTarget() = assertError(ok.copy(links = listOf(Link("a", "zzz"))), "missing concept")
    @Test fun selfLink() = assertError(ok.copy(links = listOf(Link("a", "a"))), "self-link")
}
