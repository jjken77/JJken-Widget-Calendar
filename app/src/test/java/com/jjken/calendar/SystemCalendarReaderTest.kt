package com.jjken.calendar

import com.jjken.calendar.data.EventPalette
import com.jjken.calendar.data.SystemCalendarReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class SystemCalendarReaderTest {
    private val shanghai: ZoneId = ZoneId.of("Asia/Shanghai")

    @Test
    fun allDayInstanceUsesUtcMidnightAndExclusiveEnd() {
        val begin = ZonedDateTime.parse("2026-12-02T00:00:00Z").toInstant().toEpochMilli()
        val end = ZonedDateTime.parse("2026-12-03T00:00:00Z").toInstant().toEpochMilli()
        assertEquals(
            listOf(LocalDate.of(2026, 12, 2)),
            SystemCalendarReader.coveredDates(begin, end, allDay = true, zone = shanghai),
        )
    }

    @Test
    fun allDayMultiDayCoversEveryDate() {
        val begin = ZonedDateTime.parse("2026-12-30T00:00:00Z").toInstant().toEpochMilli()
        val end = ZonedDateTime.parse("2027-01-02T00:00:00Z").toInstant().toEpochMilli()
        assertEquals(
            listOf(
                LocalDate.of(2026, 12, 30),
                LocalDate.of(2026, 12, 31),
                LocalDate.of(2027, 1, 1),
            ),
            SystemCalendarReader.coveredDates(begin, end, allDay = true, zone = shanghai),
        )
    }

    @Test
    fun timedEventEndingAtMidnightDoesNotLeakIntoNextDay() {
        val begin = ZonedDateTime.of(2026, 12, 24, 22, 0, 0, 0, shanghai).toInstant().toEpochMilli()
        val end = ZonedDateTime.of(2026, 12, 25, 0, 0, 0, 0, shanghai).toInstant().toEpochMilli()
        assertEquals(
            listOf(LocalDate.of(2026, 12, 24)),
            SystemCalendarReader.coveredDates(begin, end, allDay = false, zone = shanghai),
        )
    }

    @Test
    fun timedEventCrossingMidnightCoversBothDays() {
        val begin = ZonedDateTime.of(2026, 12, 24, 23, 30, 0, 0, shanghai).toInstant().toEpochMilli()
        val end = ZonedDateTime.of(2026, 12, 25, 0, 30, 0, 0, shanghai).toInstant().toEpochMilli()
        assertEquals(
            listOf(LocalDate.of(2026, 12, 24), LocalDate.of(2026, 12, 25)),
            SystemCalendarReader.coveredDates(begin, end, allDay = false, zone = shanghai),
        )
    }

    @Test
    fun zeroLengthInstanceStillAppearsOnItsDay() {
        val t = ZonedDateTime.of(2026, 12, 24, 9, 0, 0, 0, shanghai).toInstant().toEpochMilli()
        assertEquals(
            listOf(LocalDate.of(2026, 12, 24)),
            SystemCalendarReader.coveredDates(t, t, allDay = false, zone = shanghai),
        )
    }

    @Test
    fun eventColoursMapToNearestWidgetPalette() {
        EventPalette.entries.forEach { entry ->
            assertEquals(entry.key, EventPalette.nearestKey(entry.argb))
        }
        assertEquals("blue", EventPalette.nearestKey(0))
    }

    @Test
    fun colourOverrideLookupRejectsUnknownKeys() {
        assertEquals("violet", EventPalette.find("violet")?.key)
        assertNull(EventPalette.find(null))
        assertNull(EventPalette.find(""))
        assertNull(EventPalette.find("not-a-colour"))
    }
}
