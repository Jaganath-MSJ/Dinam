package com.dinam.app

import com.dinam.app.data.*
import com.dinam.app.ui.screens.taskOnDay
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

/** F-PLN-09: Plan puts tasks on the same days as Today. */
class PlanDaysTest {
    private val today = LocalDate.of(2026, 12, 23)   // a Wednesday
    private fun t(date: String?, repeat: Repeat = Repeat.None) = Task("t", "T", TaskKind.Note, date, null, null, repeat, false, false, null, 0, 0)

    @Test fun aDailyTaskStartsOnItsDate() {
        val x = t("2026-12-26", Repeat.Daily)
        assertFalse("not before its start", taskOnDay(x, today, today))
        assertFalse(taskOnDay(x, today.plusDays(2), today))
        assertTrue("from its start", taskOnDay(x, today.plusDays(3), today)); assertTrue(taskOnDay(x, today.plusDays(10), today))
        assertTrue("no date: from today", taskOnDay(t(null, Repeat.Daily), today, today))
    }

    @Test fun anUndatedOneOffIsOnToday() {
        assertTrue(taskOnDay(t(null), today, today)); assertFalse(taskOnDay(t(null), today.plusDays(1), today))
    }

    @Test fun weekdaysFromTheStartDate() {
        val x = t("2026-12-28", Repeat.Weekdays)   // a Monday
        assertFalse(taskOnDay(x, today.plusDays(2), today)); assertTrue(taskOnDay(x, today.plusDays(5), today))
        assertFalse("Saturday", taskOnDay(x, LocalDate.of(2027, 1, 2), today))
    }
}
