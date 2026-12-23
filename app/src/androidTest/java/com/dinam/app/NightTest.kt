package com.dinam.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dinam.app.data.*
import com.dinam.app.widget.nextRoutine
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Between midnight and 4 am it's still the evening before (the app day): Today, the widget and "Plan tomorrow". */
@RunWith(AndroidJUnit4::class)
class NightTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val dao get() = Repo.dao
    private val evening = appToday().minusDays(1)

    /** The app clock at [time] on the night after [evening]. */
    private fun at(time: LocalTime) { val ms = evening.plusDays(1).atTime(time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(); AppClock.now = { ms } }

    @Before fun reset() = runBlocking { Repo.init(ctx); Repo.resetAll(); Repo.settle() }
    @After fun realClock() { TestClock.reset() }

    // the day ends at midnight (decided 23 Dec 2026, F-DAT-14; it was 4 am)
    @Test fun at2359TodayIsStillTheEvening() = runBlocking {
        AppClock.now = { evening.atTime(23, 59).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() }
        assertEquals(evening.toString(), routineDay())
        // the evening's routines are done except Going to sleep: it is next, on the widget's shortcut too
        listOf("m-wake", "m-office", "m-home").forEach { dao.putRun(RoutineRun("r-$it", it, evening.toString(), nowMs(), 5, 5, "")) }
        assertEquals("m-sleep", DayRepo.todayPlan().next?.id)
        assertEquals("m-sleep", nextRoutine()?.id)
    }

    @Test fun at1amTheEveningsTasksAreOverdue() = runBlocking {
        at(LocalTime.of(1, 0))
        dao.putTask(Task("t", "Pay rent", TaskKind.Note, evening.toString(), "21:00", null, Repeat.None, false, false, null, nowMs(), 0))
        assertEquals(listOf("t"), DayRepo.todayPlan().overdue.map { it.id })
    }

    @Test fun atMidnightANewDayStarts() = runBlocking {
        at(LocalTime.of(0, 0))
        assertEquals(evening.plusDays(1).toString(), routineDay())
        dao.putTask(Task("t", "Pay rent", TaskKind.Note, evening.toString(), "21:00", null, Repeat.None, false, false, null, nowMs(), 0))
        assertEquals("yesterday's task is now overdue", listOf("t"), DayRepo.todayPlan().overdue.map { it.id })
    }

    @Test fun planTomorrowAt1amIsForTheDayAfter() = runBlocking {
        at(LocalTime.of(1, 0))
        TaskRepo.saveTomorrowPlan(listOf("  Call the bank ", "", "Buy milk"))
        val ts = dao.tasksOnce().filter { it.title in setOf("Call the bank", "Buy milk") }
        assertEquals("blank lines dropped, text trimmed", 2, ts.size)
        assertTrue("1 am is the new day, so tomorrow is the day after it", ts.all { it.date == evening.plusDays(2).toString() })
        assertEquals("kept in the order typed", listOf("Call the bank", "Buy milk"), ts.sortedBy { it.sortOrder }.map { it.title })
    }

    @Test fun planTomorrowInTheEveningIsForTheNextDay() = runBlocking {
        AppClock.now = { evening.atTime(21, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() }
        TaskRepo.saveTomorrowPlan(listOf("Gym"))
        assertEquals(evening.plusDays(1).toString(), dao.tasksOnce().single { it.title == "Gym" }.date)
    }
}
