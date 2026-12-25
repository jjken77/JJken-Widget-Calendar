package com.jjken.calendar

import com.jjken.calendar.data.LunarInfo
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class LunarInfoTest {
    private fun label(y: Int, m: Int, d: Int) = LunarInfo.label(LocalDate.of(y, m, d))

    @Test
    fun referenceMonthLabels() {
        assertEquals("元旦", label(2026, 1, 1))
        assertEquals("十四", label(2026, 1, 2))
        assertEquals("小寒", label(2026, 1, 5))
        assertEquals("腊月", label(2026, 1, 19))
        assertEquals("大寒", label(2026, 1, 20))
        assertEquals("平安夜", label(2026, 12, 24))
        assertEquals("圣诞节", label(2026, 12, 25))
        assertEquals("冬至", label(2025, 12, 21))
    }

    @Test
    fun lunarFestivalsAndSolarTerms() {
        assertEquals("除夕", label(2026, 2, 16))
        assertEquals("春节", label(2026, 2, 17))
        assertEquals("清明", label(2026, 4, 5))
        assertEquals("端午节", label(2026, 6, 19))
        assertEquals("中秋节", label(2026, 9, 25))
    }
}

