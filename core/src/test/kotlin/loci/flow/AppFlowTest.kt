package loci.flow

import loci.ai.FallbackKind
import loci.flow.AppEvent.*
import loci.model.Concept
import loci.model.Room
import loci.quiz.Landing
import kotlin.test.*

class AppFlowTest {
    private fun concept(id: String) = Concept(id, id, "s", "m", "cube", 0, "q $id?", "a")
    private val room = Room("r", "Planets", "planets", listOf(concept("a"), concept("b"), concept("c")))
    private fun run(vararg events: AppEvent, from: AppState = AppState()) = events.fold(from) { s, e ->
        if (e !== yes && e !== no) reduce(s, e) else reduce(reduce(s, Pick(if (e === yes) (s.screen as Screen.WalkTest).current.id else "?")), Next)
    }
    private val yes = Pick("right"); private val no = Pick("wrong")

    @Test fun happyPathDemoToResult() {
        val s = run(Next, Next, Next, PickDemo(room), PanelMoved, PanelMoved, StartTest(room.concepts),
            yes, no, yes)
        val r = assertIs<Screen.Result>(s.screen)
        assertEquals(2, r.score); assertEquals(3, r.total)
        assertEquals(listOf("b"), r.missed.map { it.id })
    }

    @Test fun walkAgainGoesStraightToTheTestAndKeepsTheOldScore() {
        val again = WalkAgain(room, room.concepts, "1 / 3, a day ago")
        val s = run(Skip, again, yes, yes, no)
        assertEquals("1 / 3, a day ago", assertIs<Screen.Result>(s.screen).before)
        assertNull(assertIs<Screen.WalkTest>(reduce(s, RetryMissed).screen).before)
        val exploring = run(Skip, PickDemo(room))
        assertEquals(exploring, reduce(exploring, again))
        assertEquals(Screen.Pick, run(Skip, WalkAgain(room, emptyList(), "x")).screen)
    }

    @Test fun objectsArePutBackOneByOneAfterTheTest() {
        val result = run(Skip, PickDemo(room), StartTest(room.concepts.take(1)), yes)
        val first = reduce(result, StartPlacing(room.concepts.take(2)))
        assertEquals("a", assertIs<Screen.Placing>(first.screen).current?.id)
        assertEquals(first, reduce(first, Next)) // nothing placed yet
        val shown = reduce(first, Placed(Landing(12, true)))
        assertEquals("a", assertIs<Screen.Placing>(shown.screen).current?.id)
        assertEquals(shown, reduce(shown, Placed(Landing(1, true)))) // a double press counts once
        assertEquals(listOf("Right spot, 25 cm off", "Close: 26 cm off", "Not there: 5 cm off"), listOf(Landing(25, true), Landing(26, true), Landing(5, false)).map(Strings::landed))
        val end = assertIs<Screen.Placing>(run(Next, Placed(Landing(40, false)), Next, from = shown).screen)
        assertNull(end.current)
        assertEquals("1 / 2 back in place", Strings.placedTitle(end.landings))
        assertEquals("On average 26 cm from the real spot.", Strings.placedMessage(end.landings))
    }

    @Test fun movedCountTracksPanels() {
        val s = run(Skip, PickDemo(room), PanelMoved, PanelMoved)
        assertEquals(2, assertIs<Screen.Exploring>(s.screen).movedCount)
    }

    @Test fun skipOnboarding() {
        assertEquals(Screen.Pick, run(Skip).screen)
        assertEquals(Screen.Welcome(1), run(Next).screen)
    }

    @Test fun liveDisabledWithoutKey() {
        val pick = run(Skip)
        assertFalse(pick.liveEnabled)
        assertEquals(pick, reduce(pick, EnterTopic("cells")))
        val keyed = run(KeySet(true), EnterTopic("  cells "), from = pick)
        assertEquals(Screen.Generating("cells"), keyed.screen)
        assertEquals(keyed.copy(), run(EnterTopic("x"), from = keyed)) // ignored while generating
    }

    @Test fun fallbackReasonSurfacesAsNoticeThenClears() {
        val s = run(Skip, KeySet(true), EnterTopic("cells"), GenerationDone("cells", room, FallbackKind.OFFLINE))
        assertIs<Screen.Exploring>(s.screen)
        assertEquals(Strings.FALLBACK_OFFLINE, s.notice)
        assertNull(reduce(s, StartTest(room.concepts)).notice)
        assertNull(run(Skip, KeySet(true), EnterTopic("cells"), GenerationDone("cells", room)).notice)
    }

    @Test fun noticeIsAlwaysFriendlyCopy() {
        val gen = run(Skip, KeySet(true), EnterTopic("cells"))
        val friendly = FallbackKind.entries.map(Strings::fallbackNotice).toSet()
        for (k in FallbackKind.entries) {
            val notice = assertNotNull(reduce(gen, GenerationDone("cells", room, k)).notice)
            assertTrue(notice in friendly)
            assertFalse(Regex("HTTP|\\d{3}|Exception|API key|rejected", RegexOption.IGNORE_CASE).containsMatchIn(notice), notice)
        }
    }

    @Test fun noMatchReturnsToPickWithNotice() {
        val s = run(Skip, KeySet(true), EnterTopic("cells"), GenerationDone("cells", room, FallbackKind.NO_MATCH))
        assertEquals(Screen.Pick, s.screen)
        assertEquals(Strings.FALLBACK_NO_MATCH, s.notice)
    }

    @Test fun staleGenerationIgnored() {
        val gen = run(Skip, KeySet(true), EnterTopic("cells"))
        val home = run(Home, from = gen)
        assertEquals(home, reduce(home, GenerationDone("cells", room))) // arrived after Home
        val other = run(EnterTopic("atoms"), from = home)
        assertEquals(other, reduce(other, GenerationDone("cells", room))) // result for an older topic
        assertIs<Screen.Exploring>(reduce(other, GenerationDone("atoms", room)).screen)
    }

    @Test fun retryMissedAsksOnlyMissed() {
        val s = run(Skip, PickDemo(room), StartTest(room.concepts), no, yes, no, RetryMissed)
        assertEquals("Second try: 1 of the 2 you missed", Strings.questionProgress(0, 2, 3))
        assertEquals("Second try: the one you missed", Strings.questionProgress(0, 1, 3))
        assertEquals("Spot 3 of 3", Strings.questionProgress(2, 3, 3))
        val t = assertIs<Screen.WalkTest>(s.screen)
        assertEquals(listOf("a", "c"), t.questions.map { it.id })
        assertEquals(0, t.index)
        val done = run(yes, yes, from = s)
        assertEquals(emptyList(), assertIs<Screen.Result>(done.screen).missed)
        assertEquals(done, reduce(done, RetryMissed)) // nothing left to retry
    }

    @Test fun aRightAnswerWakesItsObjectAndAWrongOneStaysStone() {
        val test = run(Skip, PickDemo(room), StartTest(room.concepts))
        assertEquals(emptySet(), awake(test.screen))
        assertEquals(test, reduce(test, Next)) // nothing pointed at yet
        val right = reduce(test, Pick("a"))
        assertEquals(setOf("a"), awake(right.screen))
        assertEquals(right, reduce(right, Pick("b"))) // the first answer counts
        val wrong = run(Next, Pick("c"), from = right)
        assertEquals(setOf("a"), awake(wrong.screen))
        val result = run(Next, yes, from = wrong)
        assertEquals(setOf("a", "c"), awake(result.screen))
        assertEquals(setOf("a", "c"), awake(reduce(result, RetryMissed).screen))
        assertEquals(setOf("a", "b", "c"), awake(run(RetryMissed, yes, from = result).screen))
    }

    @Test fun invalidEventsIgnored() {
        val welcome = AppState()
        listOf(PanelMoved, StartTest(room.concepts), Pick("a"), RetryMissed, GenerationDone("x", room))
            .forEach { assertEquals(welcome, reduce(welcome, it)) }
        val exploring = run(Skip, PickDemo(room))
        listOf(Next, Skip, Pick("a"), StartTest(emptyList()), PickDemo(room), RetryMissed)
            .forEach { assertEquals(exploring, reduce(exploring, it)) }
        assertEquals(Screen.Pick, reduce(exploring, Home).screen)
    }

    @Test fun resultMessagesByBand() {
        assertTrue(Strings.resultMessage(3, 3).startsWith("You woke"))
        assertNotEquals(Strings.resultMessage(0, 3), Strings.resultMessage(2, 3))
        assertEquals(3, Strings.ONBOARDING.size)
    }
}
