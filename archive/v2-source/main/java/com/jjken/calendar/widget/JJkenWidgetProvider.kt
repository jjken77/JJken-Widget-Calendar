package com.jjken.calendar.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import com.jjken.calendar.MainActivity
import com.jjken.calendar.R
import com.jjken.calendar.data.CalendarEvent
import com.jjken.calendar.data.CalendarMath
import com.jjken.calendar.data.EventPalette
import com.jjken.calendar.data.EventRepository
import com.jjken.calendar.data.LunarInfo
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * The semi-transparent month calendar that lives on the home screen.
 *
 * It is built with standard RemoteViews (no Glance dependency), so every day
 * cell can carry up to three coloured event strips and a "+N" overflow line.
 */
class JJkenWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        appWidgetIds.forEach { id ->
            WidgetPrefs.ensure(context, id)
            updateWidget(context, id)
        }
        scheduleDailyRefresh(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_PREV, ACTION_NEXT, ACTION_TODAY -> {
                val id = intent.getIntExtra(WidgetIntents.EXTRA_WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return
                WidgetPrefs.ensure(context, id)
                val shown = WidgetPrefs.displayedMonth(context, id)
                when (intent.action) {
                    ACTION_PREV -> WidgetPrefs.setDisplayedMonth(context, id, shown.minusMonths(1))
                    ACTION_NEXT -> WidgetPrefs.setDisplayedMonth(context, id, shown.plusMonths(1))
                    ACTION_TODAY -> {
                        WidgetPrefs.setDisplayedMonth(context, id, YearMonth.now())
                        WidgetPrefs.setSelectedDate(context, id, LocalDate.now())
                    }
                }
                updateWidget(context, id)
                return
            }

            ACTION_DAILY_REFRESH -> {
                refreshAll(context)
                scheduleDailyRefresh(context)
                return
            }
        }
        super.onReceive(context, intent)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: android.os.Bundle,
    ) {
        updateWidget(context, appWidgetId)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        appWidgetIds.forEach { WidgetPrefs.remove(context, it) }
    }

    override fun onEnabled(context: Context) {
        scheduleDailyRefresh(context)
    }

    override fun onDisabled(context: Context) {
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarm.cancel(dailyPendingIntent(context))
    }

    companion object {
        private const val ACTION_PREV = "com.jjken.calendar.widget.action.PREV"
        private const val ACTION_NEXT = "com.jjken.calendar.widget.action.NEXT"
        private const val ACTION_TODAY = "com.jjken.calendar.widget.action.TODAY"
        private const val ACTION_DAILY_REFRESH = "com.jjken.calendar.widget.action.DAILY_REFRESH"
        private const val REQUEST_DAILY = 9001

        private const val KIND_DATE = 1
        private const val KIND_CHIP = 2
        private const val KIND_PREV = 3
        private const val KIND_NEXT = 4
        private const val KIND_TODAY = 5
        private const val KIND_ADD = 6
        private const val KIND_SETTINGS = 7

        private const val MAX_STRIPS = 3

        /** Called after every add/edit/delete, and when the app comes back. */
        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, JJkenWidgetProvider::class.java))
            ids.forEach {
                WidgetPrefs.ensure(context, it)
                updateWidget(context, it)
            }
        }

        /** Called when the user opens a date from a particular widget. */
        fun setSelectedDate(context: Context, appWidgetId: Int, date: LocalDate) {
            if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
            WidgetPrefs.setSelectedDate(context, appWidgetId, date)
            updateWidget(context, appWidgetId)
        }

        fun updateWidget(context: Context, appWidgetId: Int) {
            val manager = AppWidgetManager.getInstance(context)
            val valid = manager.getAppWidgetIds(
                ComponentName(context, JJkenWidgetProvider::class.java)
            ).contains(appWidgetId)
            if (!valid) return
            val views = buildRemoteViews(context, appWidgetId, EventRepository.events.value)
            manager.updateAppWidget(appWidgetId, views)
        }

        private fun buildRemoteViews(
            context: Context,
            widgetId: Int,
            allEvents: List<CalendarEvent>,
        ): RemoteViews {
            val packageName = context.packageName
            val today = LocalDate.now()
            val shown = WidgetPrefs.displayedMonth(context, widgetId)
            val selected = WidgetPrefs.selectedDate(context, widgetId)
            val byDate = allEvents
                .filter { YearMonth.from(it.date) == shown }
                .groupBy { it.date }

            val root = RemoteViews(packageName, R.layout.widget_calendar)
            root.setTextViewText(R.id.widget_month_label, "${shown.year}年${shown.monthValue}月")

            root.setOnClickPendingIntent(
                R.id.widget_prev,
                broadcastPending(context, widgetId, ACTION_PREV, KIND_PREV)
            )
            root.setOnClickPendingIntent(
                R.id.widget_next,
                broadcastPending(context, widgetId, ACTION_NEXT, KIND_NEXT)
            )
            root.setOnClickPendingIntent(
                R.id.widget_today,
                broadcastPending(context, widgetId, ACTION_TODAY, KIND_TODAY)
            )
            root.setOnClickPendingIntent(
                R.id.widget_settings,
                settingsPending(context, widgetId)
            )

            // "+" starts a new event on the selected day when it is visible;
            // otherwise today (if visible) or the 1st of the shown month.
            val addDate = when {
                YearMonth.from(selected) == shown -> selected
                YearMonth.from(today) == shown -> today
                else -> shown.atDay(1)
            }
            root.setOnClickPendingIntent(
                R.id.widget_add,
                newEventPending(context, widgetId, addDate)
            )

            // RemoteViews re-applies onto the existing host view. Always clear
            // old week rows first, otherwise navigating months would append a
            // new month underneath the previous one.
            root.removeAllViews(R.id.widget_weeks)
            CalendarMath.weeksFor(shown).forEach { week ->
                val row = RemoteViews(packageName, R.layout.widget_week)
                week.forEach { date ->
                    if (date == null) {
                        row.addView(
                            R.id.widget_week_row,
                            RemoteViews(packageName, R.layout.widget_day_blank)
                        )
                    } else {
                        row.addView(
                            R.id.widget_week_row,
                            buildDayCell(
                                context, widgetId, date, byDate[date].orEmpty(),
                                today, selected, packageName
                            )
                        )
                    }
                }
                root.addView(R.id.widget_weeks, row)
            }
            return root
        }

        private fun buildDayCell(
            context: Context,
            widgetId: Int,
            date: LocalDate,
            rawEvents: List<CalendarEvent>,
            today: LocalDate,
            selected: LocalDate,
            packageName: String,
        ): RemoteViews {
            val events = rawEvents.sortedWith(compareBy({ it.createdAt }, { it.id }))
            val cell = RemoteViews(packageName, R.layout.widget_day_cell)
            cell.setTextViewText(R.id.widget_day_number, date.dayOfMonth.toString())
            cell.setTextViewText(R.id.widget_day_lunar, LunarInfo.label(date))

            if (date == today) {
                cell.setInt(R.id.widget_day_number, "setBackgroundResource", R.drawable.widget_today_circle)
                cell.setTextColor(R.id.widget_day_lunar, Color.parseColor("#99F2E7"))
            }
            if (date == selected) {
                cell.setInt(R.id.widget_day_root, "setBackgroundResource", R.drawable.widget_cell_selected)
            }

            val openDay = datePending(context, widgetId, date, date.dayOfMonth, KIND_DATE)
            cell.setOnClickPendingIntent(R.id.widget_day_root, openDay)

            val visible = events.take(MAX_STRIPS)
            visible.forEachIndexed { index, event ->
                val chip = RemoteViews(packageName, R.layout.widget_event_chip)
                chip.setTextViewText(R.id.widget_chip_text, event.title)
                chip.setInt(R.id.widget_chip_text, "setBackgroundResource", chipBackground(event.colorKey))
                chip.setOnClickPendingIntent(
                    R.id.widget_chip_text,
                    editEventPending(context, widgetId, date, event.id, index)
                )
                cell.addView(R.id.widget_day_events, chip)
            }
            repeat(MAX_STRIPS - visible.size) {
                cell.addView(
                    R.id.widget_day_events,
                    RemoteViews(packageName, R.layout.widget_event_spacer)
                )
            }
            cell.setTextViewText(
                R.id.widget_day_overflow,
                if (events.size > MAX_STRIPS) "+${events.size - MAX_STRIPS}" else ""
            )
            return cell
        }

        private fun chipBackground(colorKey: String): Int = when (colorKey) {
            "rose" -> R.drawable.widget_chip_rose
            "coral" -> R.drawable.widget_chip_coral
            "amber" -> R.drawable.widget_chip_amber
            "violet" -> R.drawable.widget_chip_violet
            "blue" -> R.drawable.widget_chip_blue
            "green" -> R.drawable.widget_chip_green
            "slate" -> R.drawable.widget_chip_slate
            else -> R.drawable.widget_chip_teal
        }

        private fun requestCode(widgetId: Int, kind: Int, value: Int = 0): Int =
            ((widgetId and 0xFFFF) shl 16) or ((kind and 0xFF) shl 8) or (value and 0xFF)

        private fun broadcastPending(
            context: Context,
            widgetId: Int,
            action: String,
            kind: Int,
            value: Int = 0,
        ): PendingIntent {
            val intent = Intent(context, JJkenWidgetProvider::class.java).apply {
                this.action = action
                putExtra(WidgetIntents.EXTRA_WIDGET_ID, widgetId)
            }
            return PendingIntent.getBroadcast(
                context,
                requestCode(widgetId, kind, value),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun datePending(
            context: Context,
            widgetId: Int,
            date: LocalDate,
            value: Int,
            kind: Int,
        ): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
                putExtra(WidgetIntents.EXTRA_DATE, date.toString())
                putExtra(WidgetIntents.EXTRA_WIDGET_ID, widgetId)
            }
            return PendingIntent.getActivity(
                context,
                requestCode(widgetId, kind, value),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun editEventPending(
            context: Context,
            widgetId: Int,
            date: LocalDate,
            eventId: Long,
            slot: Int,
        ): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
                putExtra(WidgetIntents.EXTRA_DATE, date.toString())
                putExtra(WidgetIntents.EXTRA_EDIT_ID, eventId)
                putExtra(WidgetIntents.EXTRA_WIDGET_ID, widgetId)
            }
            return PendingIntent.getActivity(
                context,
                // One request code per day *and* slot. PendingIntent equality
                // ignores extras, so sharing a code across dates would make
                // every same-slot chip open the last-built day's event.
                requestCode(widgetId, KIND_CHIP, date.dayOfMonth * 4 + slot),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun newEventPending(context: Context, widgetId: Int, date: LocalDate): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
                putExtra(WidgetIntents.EXTRA_NEW_DATE, date.toString())
                putExtra(WidgetIntents.EXTRA_WIDGET_ID, widgetId)
            }
            return PendingIntent.getActivity(
                context,
                requestCode(widgetId, KIND_ADD),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun settingsPending(context: Context, widgetId: Int): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
                putExtra(WidgetIntents.EXTRA_SETTINGS, true)
            }
            return PendingIntent.getActivity(
                context,
                requestCode(widgetId, KIND_SETTINGS),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun dailyPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, JJkenWidgetProvider::class.java).apply {
                action = ACTION_DAILY_REFRESH
            }
            return PendingIntent.getBroadcast(
                context,
                REQUEST_DAILY,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun scheduleDailyRefresh(context: Context) {
            val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val zone = ZoneId.systemDefault()
            val nextMidnight = LocalDate.now().plusDays(1)
                .atStartOfDay(zone)
                .plusSeconds(1)
                .toInstant()
                .toEpochMilli()
            alarm.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                nextMidnight,
                dailyPendingIntent(context),
            )
        }

        /** True when the launcher supports the system "add widget" pin dialog. */
        fun requestPin(context: Context): Boolean {
            val manager = AppWidgetManager.getInstance(context)
            if (!manager.isRequestPinAppWidgetSupported) return false
            val provider = ComponentName(context, JJkenWidgetProvider::class.java)
            return manager.requestPinAppWidget(provider, null, null)
        }
    }
}
