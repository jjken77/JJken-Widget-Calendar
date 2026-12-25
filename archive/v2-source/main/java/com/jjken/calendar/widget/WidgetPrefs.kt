package com.jjken.calendar.widget

import android.content.Context
import java.time.LocalDate
import java.time.YearMonth

/** Each widget keeps its own displayed month and selected day. */
internal object WidgetPrefs {
    private const val PREFS = "jjken_widget_state"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun monthKey(id: Int) = "month_$id"
    private fun selectedKey(id: Int) = "selected_$id"

    fun ensure(context: Context, appWidgetId: Int) {
        val p = prefs(context)
        if (!p.contains(monthKey(appWidgetId))) {
            p.edit()
                .putString(monthKey(appWidgetId), YearMonth.now().toString())
                .putString(selectedKey(appWidgetId), LocalDate.now().toString())
                .apply()
        }
    }

    fun displayedMonth(context: Context, appWidgetId: Int): YearMonth {
        val raw = prefs(context).getString(monthKey(appWidgetId), null)
        return runCatching { YearMonth.parse(raw!!) }.getOrElse { YearMonth.now() }
    }

    fun setDisplayedMonth(context: Context, appWidgetId: Int, month: YearMonth) {
        prefs(context).edit().putString(monthKey(appWidgetId), month.toString()).apply()
    }

    fun selectedDate(context: Context, appWidgetId: Int): LocalDate {
        val raw = prefs(context).getString(selectedKey(appWidgetId), null)
        return runCatching { LocalDate.parse(raw!!) }.getOrElse { LocalDate.now() }
    }

    fun setSelectedDate(context: Context, appWidgetId: Int, date: LocalDate) {
        prefs(context).edit().putString(selectedKey(appWidgetId), date.toString()).apply()
    }

    fun remove(context: Context, appWidgetId: Int) {
        prefs(context).edit()
            .remove(monthKey(appWidgetId))
            .remove(selectedKey(appWidgetId))
            .apply()
    }
}

