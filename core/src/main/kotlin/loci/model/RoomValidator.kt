package loci.model

private fun plain(s: String) = s.lowercase().substringBefore(" (").filter { it.isLetterOrDigit() }

/** The test shows only the object, so a question that names the idea gives the answer away. */
fun givesAway(c: Concept) = listOf(c.title, c.answer).any { plain(it).isNotEmpty() && plain(it) in plain(c.question) }

/** Returns human-readable problems; empty list = valid. */
fun validateRoom(room: Room): List<String> {
    val errs = mutableListOf<String>()
    if (room.title.isBlank()) errs += "room title is blank"
    if (room.concepts.size !in 3..12) errs += "room needs 3..12 concepts, has ${room.concepts.size}"
    val ids = room.concepts.map { it.id }
    if (ids.any { it.isBlank() }) errs += "concept id is blank"
    ids.groupingBy { it }.eachCount().filter { it.value > 1 }.keys.forEach { errs += "duplicate concept id '$it'" }
    for (c in room.concepts) {
        val p = "concept '${c.id}'"
        if (c.title.isBlank()) errs += "$p: title is blank"
        if (c.summary.isBlank()) errs += "$p: summary is blank"
        if (c.mnemonic.isBlank()) errs += "$p: mnemonic is blank"
        if (c.question.isBlank()) errs += "$p: question is blank"
        if (c.answer.isBlank()) errs += "$p: answer is blank"
        if (c.summary.length > 240) errs += "$p: summary longer than 240 chars"
        if (c.answer.length > 60) errs += "$p: answer longer than 60 chars"
        if (c.marker !in Markers.ALL) errs += "$p: unknown marker '${c.marker}'"
        if (c.group !in 0..2) errs += "$p: group ${c.group} not in 0..2"
    }
    val idSet = ids.toSet()
    for (l in room.links) {
        if (l.from !in idSet || l.to !in idSet) errs += "link ${l.from}->${l.to} references a missing concept"
        if (l.from == l.to) errs += "self-link on '${l.from}'"
    }
    return errs
}
