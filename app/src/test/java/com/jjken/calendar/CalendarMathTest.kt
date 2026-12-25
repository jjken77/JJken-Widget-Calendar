package com.jjken.calendar

import com.jjken.calendar.data.CalendarMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

class CalendarMathTest {
    @Test
    fun january2026StartsOnThursdayAndUsesFiveRows() {
        val weeks = CalendarMath.weeksFor(YearMonth.of(2026, 1))
        assertEquals(5, weeks.size)
        val first = weeks.first()
        assertEquals(7, first.size)
        assertNull(first[0]) // Monday
        assertNull(first[1]) // Tuesday
        assertNull(first[2]) // Wednesday
        assertEquals(LocalDate.of(2026, 1, 1), first[3]) // Thursday
        assertEquals(DayOfWeek.THURSDAY, first[3]!!.dayOfWeek)
        assertEquals(LocalDate.of(2026, 1, 31), weeks.last()[5])
        assertNull(weeks.last()[6])
        // Adjacent-month dates never leak into the grid.
        assertNull(weeks.last()[6])
        assertEquals(31, weeks.flatten().filterNotNull().size)
    }

    @Test
    fun february2026StartsOnSundayWithSixLeadingBlanks() {
        val weeks = CalendarMath.weeksFor(YearMonth.of(2026, 2))
        assertEquals(5, weeks.size)
        val dates = weeks.flatten().filterNotNull()
        assertEquals(LocalDate.of(2026, 2, 1), dates.first())
        assertEquals(DayOfWeek.SUNDAY, dates.first().dayOfWeek)
        for (i in 0 until 6) assertNull(weeks.first()[i])
        assertEquals(LocalDate.of(2026, 2, 28), dates.last())
        assertEquals(28, dates.size)
    }

    @Test
    fun sixWeekMonthsExistAndAllHaveSevenColumns() {
        val w = CalendarMath.weeksFor(YearMonth.of(2026, 8))
        assertEquals(6, w.size)
        assertTrue(w.all { it.size == 7 })
        assertEquals(31, w.flatten().filterNotNull().size)
        val firstDate = w.flatMap { it }.filterNotNull().first()
        assertEquals(LocalDate.of(2026, 8, 1), firstDate)
        assertEquals(DayOfWeek.SATURDAY, firstDate.dayOfWeek)
        assertEquals(w[0], w[0].take(7))
    }

    @Test
    fun weekdayLabelsAreMondayFirst() {
        assertEquals("周四", CalendarMath.weekdayLabel(LocalDate.of(2026, 1, 1)))
        assertEquals("周一", CalendarMath.weekdayLabel(LocalDate.of(2026, 1, 5)))
        assertEquals("周日", CalendarMath.weekdayLabel(LocalDate.of(2026, 1, 4)))
    }
}
