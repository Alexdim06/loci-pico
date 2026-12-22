package loci.flow

import loci.ai.FallbackKind
import loci.model.Concept
import loci.model.Room

/** What the user is looking at. Pure data, no platform types. */
sealed interface Screen {
    data class Welcome(val step: Int = 0) : Screen // onboarding cards 0..2
    data object Pick : Screen                      // demo list + live topic (live only if hasKey)
    data class Generating(val topic: String) : Screen
    data class Exploring(val room: Room, val movedCount: Int = 0) : Screen
    data class WalkTest(
        val room: Room,
        val questions: List<Concept>, // already in walk order, supplied by the caller
        val index: Int = 0,
        val correct: Int = 0,
        val missed: List<Concept> = emptyList(),
        val before: String? = null, // last score, when an old room is walked again from memory
    ) : Screen {
        val current: Concept get() = questions[index]
    }
    data class Result(val room: Room, val score: Int, val total: Int, val missed: List<Concept>, val before: String? = null) : Screen
}

/** [notice] is a one-shot toast; it is cleared by the next transition. */
data class AppState(
    val screen: Screen = Screen.Welcome(),
    val hasKey: Boolean = false,
    val notice: String? = null,
) {
    val liveEnabled: Boolean get() = hasKey
}

sealed interface AppEvent {
    data object Next : AppEvent
    data object Skip : AppEvent
    data class PickDemo(val room: Room) : AppEvent
    data class EnterTopic(val topic: String) : AppEvent
    /** [topic] must match the pending Generating screen (stale results are dropped). [fallback] != null: [room] is a demo stand-in. */
    data class GenerationDone(val topic: String, val room: Room, val fallback: FallbackKind? = null) : AppEvent
    data object PanelMoved : AppEvent
    data class StartTest(val questions: List<Concept>) : AppEvent
    /** Walk a saved room again straight from the pick screen: no names, only the objects where they were left. */
    data class WalkAgain(val room: Room, val questions: List<Concept>, val before: String) : AppEvent
    data class Answer(val correct: Boolean) : AppEvent
    data object RetryMissed : AppEvent
    data object Home : AppEvent
    data class KeySet(val present: Boolean) : AppEvent
}

/** Pure reducer. Events that make no sense for the current screen return [state] unchanged. */
fun reduce(state: AppState, event: AppEvent): AppState {
    fun go(screen: Screen, notice: String? = null) = state.copy(screen = screen, notice = notice)
    val s = state.screen
    return when (event) {
        is AppEvent.KeySet -> state.copy(hasKey = event.present)
        AppEvent.Home -> if (s == Screen.Pick) state else go(Screen.Pick)
        AppEvent.Next -> when (s) {
            is Screen.Welcome -> go(if (s.step >= 2) Screen.Pick else Screen.Welcome(s.step + 1))
            else -> state
        }
        AppEvent.Skip -> if (s is Screen.Welcome) go(Screen.Pick) else state
        is AppEvent.PickDemo -> if (s == Screen.Pick) go(Screen.Exploring(event.room)) else state
        is AppEvent.EnterTopic -> {
            val topic = event.topic.trim()
            if (s == Screen.Pick && state.hasKey && topic.isNotEmpty()) go(Screen.Generating(topic)) else state
        }
        is AppEvent.GenerationDone -> when {
            s !is Screen.Generating || s.topic != event.topic.trim() -> state
            event.fallback == null -> go(Screen.Exploring(event.room))
            // the fallback room is unrelated to the topic: let the user choose instead
            event.fallback == FallbackKind.NO_MATCH -> go(Screen.Pick, Strings.fallbackNotice(event.fallback))
            else -> go(Screen.Exploring(event.room), Strings.fallbackNotice(event.fallback))
        }
        AppEvent.PanelMoved ->
            if (s is Screen.Exploring) state.copy(screen = s.copy(movedCount = s.movedCount + 1)) else state
        is AppEvent.StartTest ->
            if (s is Screen.Exploring && event.questions.isNotEmpty()) go(Screen.WalkTest(s.room, event.questions)) else state
        is AppEvent.WalkAgain ->
            if (s == Screen.Pick && event.questions.isNotEmpty()) go(Screen.WalkTest(event.room, event.questions, before = event.before)) else state
        is AppEvent.Answer -> if (s !is Screen.WalkTest) state else {
            val correct = s.correct + if (event.correct) 1 else 0
            val missed = if (event.correct) s.missed else s.missed + s.current
            if (s.index + 1 < s.questions.size) go(s.copy(index = s.index + 1, correct = correct, missed = missed))
            else go(Screen.Result(s.room, correct, s.questions.size, missed, s.before))
        }
        AppEvent.RetryMissed ->
            if (s is Screen.Result && s.missed.isNotEmpty()) go(Screen.WalkTest(s.room, s.missed)) else state
    }
}
