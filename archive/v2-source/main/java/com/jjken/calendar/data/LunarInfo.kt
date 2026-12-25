package com.jjken.calendar.data

import com.nlf.calendar.Solar
import java.time.LocalDate

/**
 * One short line under each date: festival first, then a solar term, then the
 * lunar day (or the lunar month name on the first day of a lunar month).
 * All calculations happen on the device using the bundled lunar tables.
 */
object LunarInfo {
    private val cache = HashMap<LocalDate, String>()

    @Synchronized
    fun label(date: LocalDate): String = cache.getOrPut(date) {
        val solar = Solar.fromYmd(date.year, date.monthValue, date.dayOfMonth)
        val lunar = solar.lunar
        val festival = solar.festivals.firstOrNull() ?: lunar.festivals.firstOrNull()
        festival?.takeIf { it.isNotBlank() }?.let { if (it == "元旦节") "元旦" else it }
            ?: lunar.jieQi?.takeIf { it.isNotBlank() }
            ?: if (lunar.day == 1) "${lunar.monthInChinese}月" else lunar.dayInChinese
    }
}
