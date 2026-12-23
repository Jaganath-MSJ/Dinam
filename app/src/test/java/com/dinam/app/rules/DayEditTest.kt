package com.dinam.app.rules

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class DayEditTest {
    private val monday = LocalDate.of(2026, 11, 23)

    @Test fun at11pmOnTuesdayMondayCanBeFixed() =
        assertTrue(canEditDay(monday, LocalDateTime.of(2026, 11, 24, 23, 0)))

    @Test fun atMidnightOnWednesdayMondayIsLocked() {   // the day ends at midnight (F-DAT-14; it was 4 am)
        assertTrue(canEditDay(monday, LocalDateTime.of(2026, 11, 24, 23, 59)))
        assertFalse(canEditDay(monday, LocalDateTime.of(2026, 11, 25, 0, 0)))
    }

    @Test fun at5amOnWednesdayMondayIsLocked() {
        assertFalse(canEditDay(monday, LocalDateTime.of(2026, 11, 25, 5, 0)))
        assertTrue("Tuesday is the new yesterday", canEditDay(monday.plusDays(1), LocalDateTime.of(2026, 11, 25, 5, 0)))
    }

    @Test fun todayAndOlderDaysAreNeverEditable() {
        val now = LocalDateTime.of(2026, 11, 24, 12, 0)
        assertFalse(canEditDay(monday.plusDays(1), now)); assertFalse(canEditDay(monday.minusDays(1), now))
    }
}
