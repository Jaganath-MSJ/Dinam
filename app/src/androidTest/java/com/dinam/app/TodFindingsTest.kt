package com.dinam.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dinam.app.data.*
import com.dinam.app.notify.*
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** The Today findings decided on 22 Dec 2026 (F-TOD-01, 03, 06, 07, 12, 13). */
@RunWith(AndroidJUnit4::class)
class TodFindingsTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val dao get() = Repo.dao
    private val day1: LocalDate = LocalDate.now().plusDays(3); private val day2: LocalDate = day1.plusDays(1)
    private fun ms(t: LocalDateTime) = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Before fun reset() = runBlocking { Repo.init(ctx); Repo.resetAll(); Repo.settle(); dao.wipeNotified() }
    @After fun realClock() { TestClock.reset() }

    /** F-TOD-06: after the goal is lowered (8 of 5), "+" keeps 8 and "−" goes to 7. */
    @Test fun plusNeverLowersAValueAboveTheGoal() = runBlocking {
        dao.putHabit(Habit("c1", "Pages", "📖", "#fff", HabitType.Count, 5, "", ALL_DAYS, null, false, 1))
        val d = routineDay(); HabitRepo.setLog(d, "c1", 8)
        HabitRepo.bumpHabit("c1", 1); assertEquals(8, HabitRepo.logVal(d, "c1"))
        HabitRepo.bumpHabit("c1", -1); assertEquals(7, HabitRepo.logVal(d, "c1"))
        HabitRepo.setLog(d, "c1", 4); HabitRepo.bumpHabit("c1", 1); HabitRepo.bumpHabit("c1", 1)
        assertEquals("still capped at the goal from below", 5, HabitRepo.logVal(d, "c1"))
    }

    /** F-TOD-12: a water reminder from the evening, tapped at 1:00, adds the glass to the new day (F-DAT-14: ends at midnight). */
    @Test fun waterButtonAfterMidnightAdds() = runBlocking {
        val night = day2.atTime(1, 0); AppClock.now = { ms(night) }
        assertEquals(day2.toString(), routineDay())
        val before = WaterRepo.ml(day2.toString())
        handleAction(ctx, A.WATER, "w:$day1:1320", day1.toString(), WATER_ID, 250)
        assertEquals(before + 250, WaterRepo.ml(day2.toString()))
    }

    /** F-TOD-07: the wrap-up notification counts habits, tasks and routines not run, like the app's card. */
    @Test fun wrapUpCountIncludesRoutines() = runBlocking {
        SettingsRepo.store.beforeBed(false, 30)
        val t = day1.atTime(22, 5); AppClock.now = { ms(t) }
        val d = day1.toString(); val hs = dao.habitsOnce(); val logs = hs.associate { it.id to HabitRepo.logVal(d, it.id) }
        val plan = com.dinam.app.rules.todayPlan(day1, 22 * 60 + 5, com.dinam.app.rules.kindOf(day1, DayRepo.kindSetup()), hs,
            { logs[it] ?: 0 }, dao.routinesOnce(), emptySet(), emptySet(), null, dao.openTasksOnce(), emptySet())
        val expected = plan.habits.count { !HabitRepo.doneHabit(it, d) } + plan.tasks.size + plan.openRoutines.count { it.mkey != "sleep" }
        assertTrue("some routines planned on $d", plan.openRoutines.any { it.mkey != "sleep" })
        val n = planDay(ctx, t).first { it.kind == Kind.WrapUp }
        assertEquals(n.body, expected, Regex("^(\\d+)").find(n.body)?.value?.toInt())
    }

    /** F-TOD-01: an old wrap-up time of 00:30 (from when the day ended at 4 am) falls back to 1 h before sleep (F-DAT-14). */
    @Test fun aWrapUpAfterMidnightFallsBackBeforeMidnight() = runBlocking {
        SettingsRepo.store.wrapUp(true, "00:30"); SettingsRepo.store.beforeBed(false, 30)
        val p = SettingsRepo.current()
        val n = planDay(ctx, day1.atTime(10, 0)).first { it.kind == Kind.WrapUp }
        assertEquals("1 h before sleep", p.sleepMin - 60, n.at); assertEquals("wrap:$day1", n.key)
        SettingsRepo.store.wrappedOn(day1.toString())
        assertTrue("done for that day: no more", planDay(ctx, day1.atTime(23, 0)).none { it.kind == Kind.WrapUp })
    }

    /** F-TOD-03: a routine ticked in Fix yesterday is marked, so it makes no sleep or work hours. */
    @Test fun fixYesterdayRunsAreMarked() = runBlocking {
        val y = LocalDate.parse(routineDay()).minusDays(1).toString()
        val wake = dao.routinesOnce().first { it.mkey == "wake" }
        DayRepo.fixDay(y, 0, emptyMap(), mapOf(wake.id to true), null)
        assertEquals(FIXED_RUN, dao.runsOn(y).first { it.momentId == wake.id }.total)
    }

    /** F-TOD-13: the top 3 saved from a wrap-up go on the day after the wrapped day, even if saved after 4 am. */
    @Test fun topThreeGoOnTheDayAfterTheWrappedDay() = runBlocking {
        TaskRepo.saveTomorrowPlan(listOf("Gym"), day2.toString())
        assertEquals(day2.toString(), dao.tasksOnce().first { it.title == "Gym" }.date)
    }
}
