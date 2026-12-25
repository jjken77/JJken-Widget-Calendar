package com.jjken.calendar.data

import java.time.LocalDate
import java.time.YearMonth

/**
 * Normal calendar layout: Monday..Sunday columns, the 1st sits below its real
 * weekday, and cells outside the current month stay empty. Adjacent-month
 * dates are never shown. A month uses 4, 5 or 6 week rows as needed.
 */
object CalendarMath {
    fun weeksFor(month: YearMonth): List<List<LocalDate?>> {
        val first = month.atDay(1)
        val leading = first.dayOfWeek.value - 1 // Monday = 0 empty cells
        val days = month.lengthOfMonth()
        val rows = (leading + days + 6) / 7
        val cells = ArrayList<LocalDate?>(rows * 7)
        repeat(leading) { cells.add(null) }
        for (day in 1..days) cells.add(month.atDay(day))
        while (cells.size < rows * 7) cells.add(null)
        return cells.chunked(7)
    }

    fun weekdayLabel(date: LocalDate): String =
        "周" + "一二三四五六日"[date.dayOfWeek.value - 1]
}

