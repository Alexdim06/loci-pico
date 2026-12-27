package loci.flow

import loci.ai.FallbackKind
import loci.quiz.Landing

/** All English UI copy. Keep lines short: panels are read at arm's length. */
object Strings {
    const val APP_NAME = "Strange Room"

    data class Card(val title: String, val body: String)

    val ONBOARDING = listOf(
        Card("Odd things, on purpose", "Every idea becomes a strange object, and the objects stand all around you. Turn your head: the room is bigger than a screen."),
        Card("Give each one a place", "Look at an object and it tells you its name. Pinch it and drag it to a spot you will remember. Tap its card to read more."),
        Card("Then everything turns to stone", "We ask, you point at the object. Every right answer wakes one up. Wake them all."),
    )

    // Buttons
    const val NEXT = "Next"
    const val SKIP = "Skip"
    const val START = "Let's go"
    const val TASTE = "Try it in a minute"
    const val HOME = "Home"
    const val START_TEST = "Walk the test"
    const val SHOW_ME = "Show me"
    const val VOICE_ON = "Voice on"
    const val VOICE_OFF = "Voice off"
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
    fun met(n: Int, of: Int) = if (n < of) "Met $n of $of. Look at an object to hear its name, tap it to read more." else "You have met them all. Drag them where you like, then start the test."
    const val MOVED_HINT = "Nice spot. Move a few more, then walk the test."

    // Hands
    const val USE_HANDS = "Use my hands"
    const val HANDS_ON = "Hands on. Pinch an object and move it."
    const val HANDS_REFUSED = "Hands stay off. Look and pinch still works."

    // The real room
    const val USE_ROOM = "Use my furniture"
    const val ROOM_SCANNING = "Looking for your table, your shelves, your sofa…"
    /** [kinds] are the headset's own words for what it found. */
    fun roomFound(kinds: List<String>) = "Found: " + kinds.map { if (it == "UNKNOWN") "shelf" else it.lowercase().replace('_', ' ') }.groupingBy { it }.eachCount()
        .map { (k, n) -> if (n > 1) "$k \u00d7$n" else k }.joinToString(", ")
    const val ROOM_ON = "Your room is the palace now. Move an object and it lands on whatever is under it."
    const val ROOM_REFUSED = "No problem, the objects stay in the air."
    const val ROOM_NONE = "I found no furniture here, so the objects stay in the air."

    // Walk test
    /** [all]: how many the room has. Fewer questions than that is the second try, with only the missed ones. */
    fun questionProgress(index: Int, total: Int, all: Int) = when {
        total == all -> "Spot ${index + 1} of $total"
        total == 1 -> "Second try: the one you missed"
        else -> "Second try: ${index + 1} of the $total you missed"
    }
    const val POINT = "Look around. Point at the object that answers this."
    const val RIGHT = "Yes. It is awake."
    fun wrong(picked: String?) = if (picked == null) "It was this one" else "That was: $picked"
    const val TURN_LEFT = "\u2190  Turn left"
    const val TURN_RIGHT = "Turn right  \u2192"

    fun lastTime(before: String) = "Last time: $before"

    // Where was it?
    const val WHERE = "Where was it?"
    const val WHERE_HINT = "The room is empty. The object goes where you look: turn to its spot."
    const val PLACE = "It was here"
    /** The nearest spot is the right one from quite far away, so the words are stricter than the count. */
    fun landed(l: Landing) = when {
        !l.right -> "Not there: ${l.cm} cm off"
        l.cm <= 25 -> "Right spot, ${l.cm} cm off"
        else -> "Close: ${l.cm} cm off"
    }
    fun placedTitle(ls: List<Landing>) = "${ls.count { it.right }} / ${ls.size} back in place"
    fun placedMessage(ls: List<Landing>) = "On average ${ls.sumOf { it.cm } / ls.size} cm from the real spot."

    // The Human Heart tells its own story
    const val HEART_STOPPED = "This heart has stopped. Each right answer brings one part back."
    const val HEART_ALIVE = "It beats again. Dark blood comes back from your body, goes round the room and returns to you bright red. You are the body."

    const val ALL_AWAKE = "The whole room is awake"

    fun comeBack(days: Int) = if (days == 1) "Walk it again tomorrow." else "Walk it again in $days days."

    // Result by score band
    fun resultTitle(score: Int, total: Int) = "$score / $total remembered"
    fun resultMessage(score: Int, total: Int): String {
        val pct = if (total == 0) 0 else score * 100 / total
        return when {
            pct == 100 -> "You woke every object in it."
            pct >= 70 -> "Almost. Wake the last ones and see what happens."
            pct >= 40 -> "Good start. Wake the ones that are still stone."
            else -> "Most of the room is still stone. Walk it once more."
        }
    }
}
