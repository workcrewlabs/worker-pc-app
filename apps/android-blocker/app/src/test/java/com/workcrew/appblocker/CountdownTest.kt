package com.workcrew.appblocker

import org.junit.Assert.assertEquals
import org.junit.Test

class CountdownTest {

    private val second = 1_000L
    private val minute = 60 * second

    @Test
    fun readsAsMinutesAndSeconds() {
        assertEquals("12:30", Countdown.format(12 * minute + 30 * second))
        assertEquals("0:05", Countdown.format(5 * second))
        assertEquals("20:00", Countdown.format(20 * minute))
    }

    @Test
    fun gainsAnHoursPartOnlyOnceThereIsAnHourToShow() {
        assertEquals("59:59", Countdown.format(59 * minute + 59 * second))
        assertEquals("1:00:00", Countdown.format(60 * minute))
        assertEquals("2:05:09", Countdown.format(2 * 60 * minute + 5 * minute + 9 * second))
    }

    @Test
    fun roundsUpSoItNeverReadsZeroWhileTimeRemains() {
        assertEquals("0:01", Countdown.format(1))
        assertEquals("0:01", Countdown.format(999))
        assertEquals("0:02", Countdown.format(second + 1))
        assertEquals("0:00", Countdown.format(0))
    }

    @Test
    fun nothingLeftReadsAsZeroRatherThanANegativeClock() {
        assertEquals("0:00", Countdown.format(-1))
        assertEquals("0:00", Countdown.format(-5 * minute))
    }

    @Test
    fun countsDownFromWhereItStarted() {
        val start = 12 * minute + 30 * second
        assertEquals(start, Countdown.after(start, 0))
        assertEquals(start - 3 * second, Countdown.after(start, 3 * second))
        assertEquals("12:27", Countdown.format(Countdown.after(start, 3 * second)))
    }

    @Test
    fun stopsAtZeroRatherThanGoingNegative() {
        val start = 5 * second
        assertEquals(0L, Countdown.after(start, 5 * second))
        assertEquals(0L, Countdown.after(start, 60 * minute))
    }

    @Test
    fun aClockMovedBackwardsDoesNotAddTime() {
        // A negative elapsed would otherwise show more time left than there is.
        assertEquals(5 * minute, Countdown.after(5 * minute, -60 * second))
    }
}
