package com.dinam.app.rules

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

/** The new-user guide's decisions: who gets it, the tour, the first day (docs/plans/new-user-guide/ONBOARDING_GUIDE.md). */
class GuideTest {
    private val d0 = LocalDate.parse("2027-01-10")

    @Test fun onlyNewUsersGetTheGuide() {
        assertFalse(isNew(null, d0)); assertTrue(isNew(d0, d0))
        assertTrue(isNew(d0, d0.plusDays(13))); assertFalse(isNew(d0, d0.plusDays(14)))
    }

    @Test fun theTourIsDueOnce() {
        assertTrue(tourDue(d0, d0, emptySet())); assertFalse(tourDue(d0, d0, setOf(SEEN_TOUR)))
        assertFalse(tourDue(null, d0, emptySet()))
    }

    @Test fun missingPartsAreLeftOutOfTheTour() {
        assertEquals(TourStop.entries, tourStops(upNext = true, water = true))
        assertEquals(listOf(TourStop.Arc, TourStop.Tabs), tourStops(upNext = false, water = false))
    }

    @Test fun firstDaySkipsOnlyWhatIsLongPast() {
        fun past(now: Int) = listOf("wake" to 390, "office" to 540, "home" to 1110, "sleep" to 1380)
            .filter { pastOnFirstDay(it.first, it.second, now) }.map { it.first }
        assertEquals(emptyList<String>(), past(6 * 60))
        assertEquals(listOf("office"), past(10 * 60 + 49))              // I woke up stays until noon
        assertEquals(listOf("wake", "office"), past(13 * 60))
        assertEquals(listOf("wake", "office", "home"), past(22 * 60))
        assertFalse("exactly 1 hour ago isn't past", pastOnFirstDay("office", 540, 600))
        assertEquals("00:30", emptyList<String>(), past(30))
    }

    // ── the Get started card ──

    private val all = GuideStep.entries.toSet()
    private fun card(seen: Set<String> = setOf(SEEN_TOUR), done: Set<GuideStep> = emptySet(), available: Set<GuideStep> = all,
                     routineNow: Boolean = true, day: Long = 0, from: LocalDate? = d0) =
        guideCard(from, d0.plusDays(day), seen, done, available, routineNow)

    @Test fun theCardComesAfterTheTour() {
        assertNull(card(seen = emptySet())); assertNotNull(card())
        assertNull(card(from = null)); assertNull(card(seen = setOf(SEEN_TOUR, SEEN_HIDDEN)))
        assertNotNull(card(day = 13)); assertNull(card(day = 14))
    }

    @Test fun stepsComeInOrder() {
        assertEquals(GuideStep.Tick, card()!!.next)
        assertEquals(GuideStep.Routine, card(done = setOf(GuideStep.Tick, GuideStep.Reminders))!!.next)
        assertEquals(GuideStep.Task, card(done = setOf(GuideStep.Tick, GuideStep.Routine, GuideStep.Reminders))!!.next)
    }

    @Test fun aDoneStepStaysDone() = assertEquals(setOf(GuideStep.Task), card(seen = setOf(SEEN_TOUR, "s-task"))!!.done)

    @Test fun aRoutineThatCantStartYetIsPassedOver() {
        assertEquals(GuideStep.Reminders, card(done = setOf(GuideStep.Tick), routineNow = false)!!.next)
        val c = card(done = all - GuideStep.Routine, routineNow = false)!!
        assertNull(c.next); assertFalse(c.allDone)
    }

    @Test fun stepsThatCantBeDoneAreLeftOut() {
        val c = card(available = all - GuideStep.Widget - GuideStep.Routine, done = setOf(GuideStep.Widget))!!
        assertEquals(listOf(GuideStep.Tick, GuideStep.Reminders, GuideStep.Task), c.steps); assertEquals(emptySet<GuideStep>(), c.done)
    }

    @Test fun allStepsDone() { val c = card(done = all)!!; assertTrue(c.allDone); assertNull(c.next) }

    @Test fun whichRoutineCanStart() {
        assertTrue("10:49", startableNow("wake", 390, 649)); assertFalse("noon", startableNow("wake", 390, 720))
        assertFalse("00:30", startableNow("wake", 390, 30)); assertTrue("5:30", startableNow("wake", 390, 330))
        assertFalse("sleep at 10:49", startableNow("sleep", 1380, 649)); assertTrue("sleep at 22:00", startableNow("sleep", 1380, 1320))
        assertTrue("1 hour after", startableNow("office", 540, 600)); assertFalse(startableNow("office", 540, 601))
        assertFalse("no time", startableNow(null, null, 600))
    }

    // ── tips ──

    private val progress = listOf(Tip.Progress, Tip.Yesterday)
    private val toured = setOf(SEEN_TOUR)

    @Test fun noTipBeforeTheTourEnds() {
        assertNull(tipShown(listOf(Tip.Plan), d0, d0, emptySet())); assertEquals(Tip.Plan, tipShown(listOf(Tip.Plan), d0, d0, toured))
    }

    @Test fun tipsAreForNewUsersOnly() {
        assertNull(tipShown(listOf(Tip.Plan), null, d0, toured)); assertNull(tipShown(listOf(Tip.Plan), d0, d0.plusDays(14), toured))
    }

    @Test fun oneTipAtATimeAndYesterdayFromDay2() {
        assertEquals(Tip.Progress, tipShown(progress, d0, d0.plusDays(1), toured))
        assertNull(tipShown(progress, d0, d0, toured + "t-progress"))
        assertEquals(Tip.Yesterday, tipShown(progress, d0, d0.plusDays(1), toured + "t-progress"))
    }

    @Test fun hidingTheCardKeepsTheTips() = assertEquals(Tip.Plan, tipShown(listOf(Tip.Plan), d0, d0, toured + SEEN_HIDDEN))
}
