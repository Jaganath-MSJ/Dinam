package com.dinam.app.notify

import com.dinam.app.atMs
import com.dinam.app.data.Prefs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.TimeZone

/**
 * The night the clocks change is 23 or 25 hours long: times are clock times, not minutes since midnight added up
 * (an 08:00 dose was set for 09:00, Dec 2026 pre-release check).
 */
class ClockChangeTest {
    private val old = TimeZone.getDefault(); private val ny = ZoneId.of("America/New_York")
    @Before fun newYork() = TimeZone.setDefault(TimeZone.getTimeZone(ny))
    @After fun back() = TimeZone.setDefault(old)
    private val spring = LocalDate.of(2027, 3, 14); private val autumn = LocalDate.of(2027, 11, 7)
    private fun ms(t: LocalDateTime) = t.atZone(ny).toInstant().toEpochMilli()

    @Test fun quietHoursEndAtTheWakeUpTime() {
        for (d in listOf(spring, autumn, LocalDate.of(2027, 6, 1))) {
            val asleep = Prefs(wake = "06:30", sleep = "23:00", sleeping = true, sleepStart = ms(d.minusDays(1).atTime(23, 0)))
            assertEquals("$d", ms(d.atTime(6, 30)), sleepQuietUntil(asleep))
            assertEquals("asleep after midnight, $d", ms(d.atTime(6, 30)), sleepQuietUntil(asleep.copy(sleepStart = ms(d.atTime(0, 30)))))
        }
    }

    @Test fun aTimeOfDayIsTheClockTime() {
        for (d in listOf(spring, autumn)) for (h in listOf(0, 8, 23)) assertEquals("$d $h:15", ms(d.atTime(h, 15)), atMs(d, h * 60 + 15))
    }
}
