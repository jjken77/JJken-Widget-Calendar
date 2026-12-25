package com.jjken.calendar.widget

import android.content.Context
import java.time.YearMonth

/** Each widget instance remembers which month it is showing. */
internal object WidgetPrefs {
    private const val PREFS = "jjken_widget_state"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun monthKey(id: Int) = "month_$id"

    fun ensure(context: Context, appWidgetId: Int) {
        val p = prefs(context)
        if (!p.contains(monthKey(appWidgetId))) {
            p.edit().putString(monthKey(appWidgetId), YearMonth.now().toString()).apply()
        }
    }

    fun displayedMonth(context: Context, appWidgetId: Int): YearMonth {
        val raw = prefs(context).getString(monthKey(appWidgetId), null)
        return runCatching { YearMonth.parse(raw!!) }.getOrElse { YearMonth.now() }
    }

    fun setDisplayedMonth(context: Context, appWidgetId: Int, month: YearMonth) {
        prefs(context).edit().putString(monthKey(appWidgetId), month.toString()).apply()
    }

    fun remove(context: Context, appWidgetId: Int) {
        prefs(context).edit().remove(monthKey(appWidgetId)).apply()
    }
}

