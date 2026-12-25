package com.dinam.app.rules

import java.time.LocalDate
import java.time.LocalDateTime

/** The app day ends at midnight (decided 23 Dec 2026, F-DAT-14; it was 4 am). The same as data.ROUTINE_DAY_ENDS_AT_HOUR. */
const val DAY_ENDS_AT_HOUR = com.dinam.app.data.ROUTINE_DAY_ENDS_AT_HOUR

/** The app day [now] belongs to. */
fun appDay(now: LocalDateTime): LocalDate = now.minusHours(DAY_ENDS_AT_HOUR.toLong()).toLocalDate()

/**
 * Fix yesterday (RELEASE_1.1.0 §7): only the day before the current app day can be changed, until the app day
 * ends at midnight. So Monday can be fixed all of Tuesday; from Wednesday 00:00 it's locked.
 * Saving a fix marks the day "Edited" (DayEdit row).
 */
fun canEditDay(day: LocalDate, now: LocalDateTime): Boolean = day == appDay(now).minusDays(1)
