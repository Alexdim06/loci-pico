package loci.flow

import loci.ai.FallbackKind
import loci.quiz.Landing

/** All English UI copy. Keep lines short: panels are read at arm's length. */
object Strings {
    const val APP_NAME = "Strange Room"
    const val TAGLINE = "Turn any topic into a room you can walk through."

    data class Card(val title: String, val body: String)

    val ONBOARDING = listOf(
        Card("Look around", "Your topic becomes a room. Each idea floats in its own place around you."),
        Card("Grab a panel", "Pinch or click and drag a panel to put it where it feels right. Where you place it is how you remember it."),
        Card("Walk the test", "When you're ready, we'll walk the room together and ask about each spot in turn."),
    )

    // Buttons
    const val NEXT = "Next"
    const val SKIP = "Skip"
    const val START = "Let's go"
    const val HOME = "Home"
    const val START_TEST = "Walk the test"
    const val CORRECT = "I knew it"
    const val MISSED = "Not yet"
    const val SHOW_ANSWER = "Show answer"
    const val RETRY_MISSED = "Retry the ones I missed"
    const val NEW_ROOM = "Pick another room"

    // Pick screen
    const val RECALL_SECTION = "Your objects are still where you left them"
    fun recall(title: String, past: String) = "Walk again: $title ($past)"
    const val PICK_TITLE = "Choose a room"
    const val DEMO_SECTION = "Ready-made rooms (work offline)"
    const val LIVE_SECTION = "Build a room from any topic"
    const val TOPIC_HINT = "e.g. The French Revolution"
    const val LIVE_DISABLED = "Add your own free Groq or Gemini key to build a room from any topic. Ready-made rooms always work."
    const val USE_OWN_KEY = "Use my own free key"
    const val GENERATING = "Building your room…"

    // Fallback notices, chosen by kind; technical reasons stay in logs.
    const val FALLBACK_NO_KEY = "Here's a ready-made room. Add your own free key under “Use my own free key” to build any topic."
    const val FALLBACK_NO_MATCH = "No ready-made room matches that topic yet. Try one of these."
    const val FALLBACK_OFFLINE = "We couldn't reach the AI right now, so here's a ready-made room."
    const val FALLBACK_BUSY = "The AI is busy at the moment, so here's a ready-made room."
    const val FALLBACK_UNREADABLE = "That topic came back a little scrambled, so here's a ready-made room."
    const val FALLBACK_KEY = "Your key didn't connect this time. Here's a ready-made room; you can check the key under “Use my own free key”."

    fun fallbackNotice(kind: FallbackKind): String = when (kind) {
        FallbackKind.NO_KEY -> FALLBACK_NO_KEY
        FallbackKind.OFFLINE -> FALLBACK_OFFLINE
        FallbackKind.BUSY -> FALLBACK_BUSY
        FallbackKind.KEY -> FALLBACK_KEY
        FallbackKind.UNREADABLE -> FALLBACK_UNREADABLE
        FallbackKind.NO_MATCH -> FALLBACK_NO_MATCH
    }

    // Exploring hints
    const val EXPLORE_HINT = "Look around. Grab any panel and move it somewhere memorable."
    const val MOVED_HINT = "Nice spot. Move a few more, then walk the test."

    // Hands
    const val USE_HANDS = "Use my hands"
    const val HANDS_ON = "Hands on. Pinch an object and move it."
    const val HANDS_REFUSED = "Hands stay off. Look and pinch still works."

    // The real room
    const val USE_ROOM = "Use my furniture"
    const val ROOM_SCANNING = "Looking for your table, your shelves, your sofa…"
    const val ROOM_ON = "Your room is the palace now. Move an object and it lands on whatever is under it."
    const val ROOM_REFUSED = "No problem, the objects stay in the air."
    const val ROOM_NONE = "I found no furniture here, so the objects stay in the air."

    // Walk test
    fun questionProgress(index: Int, total: Int) = "Spot ${index + 1} of $total"
    const val TURN_TO_SPOT = "Think of the object. What does it stand for?"

    fun lastTime(before: String) = "Last time: $before"

    // Where was it?
    const val WHERE = "Where was it?"
    const val WHERE_HINT = "The room is empty. Drag this object back to its spot."
    const val PLACE = "It was here"
    fun landed(l: Landing) = if (l.right) "Right spot, ${l.cm} cm off" else "Not there: ${l.cm} cm off"
    fun placedTitle(ls: List<Landing>) = "${ls.count { it.right }} / ${ls.size} back in place"
    fun placedMessage(ls: List<Landing>) = "On average ${ls.sumOf { it.cm } / ls.size} cm from the real spot."

    // Result by score band
    fun resultTitle(score: Int, total: Int) = "$score / $total remembered"
    fun resultMessage(score: Int, total: Int): String {
        val pct = if (total == 0) 0 else score * 100 / total
        return when {
            pct == 100 -> "Perfect walk. The room is yours."
            pct >= 70 -> "Great memory palace. Just a few spots to revisit."
            pct >= 40 -> "Good start. A second walk will lock it in."
            else -> "Every palace starts empty. Walk the missed spots once more."
        }
    }
}
