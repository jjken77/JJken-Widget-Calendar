package com.jjken.calendar.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.provider.CalendarContract
import android.widget.RemoteViews
import com.jjken.calendar.MainActivity
import com.jjken.calendar.R
import com.jjken.calendar.data.CalendarMath
import com.jjken.calendar.data.LunarInfo
import com.jjken.calendar.data.SystemCalendarReader
import com.jjken.calendar.data.WidgetEvent
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

/**
 * A read-only home-screen month calendar that mirrors Xiaomi's system calendar.
 *
 * It is intentionally widget-only: there is no local event database, no editor
 * and no launcher icon. Add, edit, repeat and reminders all stay in Xiaomi
 * Calendar; this provider only renders CalendarProvider instances with
 * RemoteViews. Every day shows at most three coloured strips plus "+N".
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
        CalendarChangeNotifier.ensure(context)
        scheduleMidnightRefresh(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_PREV, ACTION_NEXT, ACTION_TODAY -> {
                val id = intent.getIntExtra(
                    WidgetIntents.EXTRA_WIDGET_ID,
                    AppWidgetManager.INVALID_APPWIDGET_ID,
                )
                if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return
                WidgetPrefs.ensure(context, id)
                val shown = WidgetPrefs.displayedMonth(context, id)
                when (intent.action) {
                    ACTION_PREV -> WidgetPrefs.setDisplayedMonth(context, id, shown.minusMonths(1))
                    ACTION_NEXT -> WidgetPrefs.setDisplayedMonth(context, id, shown.plusMonths(1))
                    ACTION_TODAY -> WidgetPrefs.setDisplayedMonth(context, id, YearMonth.now())
                }
                updateWidget(context, id)
                return
            }

            ACTION_MIDNIGHT_REFRESH -> {
                refreshAll(context)
                scheduleMidnightRefresh(context)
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
        CalendarChangeNotifier.ensure(context)
        scheduleMidnightRefresh(context)
    }

    override fun onDisabled(context: Context) {
        cancelMidnightRefresh(context)
    }

    companion object {
        private const val ACTION_PREV = "com.jjken.calendar.widget.action.PREV"
        private const val ACTION_NEXT = "com.jjken.calendar.widget.action.NEXT"
        private const val ACTION_TODAY = "com.jjken.calendar.widget.action.TODAY"
        private const val ACTION_MIDNIGHT_REFRESH = "com.jjken.calendar.widget.action.MIDNIGHT_REFRESH"
        private const val REQUEST_MIDNIGHT = 9001

        private const val KIND_DATE = 1
        private const val KIND_PREV = 3
        private const val KIND_NEXT = 4
        private const val KIND_TODAY = 5
        private const val KIND_ADD = 6
        private const val KIND_SETTINGS = 7

        private const val MAX_STRIPS = 3
        private const val XIAOMI_CALENDAR_PACKAGE = "com.android.calendar"

        /** Called by the content observer, refresh receiver and Setup screen. */
        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, JJkenWidgetProvider::class.java))
            ids.forEach { id ->
                WidgetPrefs.ensure(context, id)
                updateWidget(context, id)
            }
        }

        fun updateWidget(context: Context, appWidgetId: Int) {
            val manager = AppWidgetManager.getInstance(context)
            val valid = manager.getAppWidgetIds(
                ComponentName(context, JJkenWidgetProvider::class.java)
            ).contains(appWidgetId)
            if (!valid) return
            if (SystemCalendarReader.hasReadPermission(context)) {
                CalendarChangeNotifier.ensure(context)
            }
            val views = buildRemoteViews(context, appWidgetId)
            manager.updateAppWidget(appWidgetId, views)
        }

        private fun buildRemoteViews(context: Context, widgetId: Int): RemoteViews {
            WidgetPrefs.ensure(context, widgetId)
            if (!SystemCalendarReader.hasReadPermission(context)) {
                return buildPermissionViews(context, widgetId)
            }

            val packageName = context.packageName
            val today = LocalDate.now()
            val shown = WidgetPrefs.displayedMonth(context, widgetId)
            val byDate = SystemCalendarReader.eventsByDate(context, shown)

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
            root.setOnClickPendingIntent(
                R.id.widget_add,
                newEventPending(context, widgetId)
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
                                today, packageName
                            )
                        )
                    }
                }
                root.addView(R.id.widget_weeks, row)
            }
            return root
        }

        private fun buildPermissionViews(context: Context, widgetId: Int): RemoteViews {
            val packageName = context.packageName
            val root = RemoteViews(packageName, R.layout.widget_permission)
            root.setOnClickPendingIntent(R.id.widget_permission_root, settingsPending(context, widgetId))
            return root
        }

        private fun buildDayCell(
            context: Context,
            widgetId: Int,
            date: LocalDate,
            events: List<WidgetEvent>,
            today: LocalDate,
            packageName: String,
        ): RemoteViews {
            val cell = RemoteViews(packageName, R.layout.widget_day_cell)
            cell.setTextViewText(R.id.widget_day_number, date.dayOfMonth.toString())
            cell.setTextViewText(R.id.widget_day_lunar, LunarInfo.label(date))

            if (date == today) {
                cell.setInt(R.id.widget_day_number, "setBackgroundResource", R.drawable.widget_today_circle)
                cell.setTextColor(R.id.widget_day_lunar, Color.parseColor("#99F2E7"))
            }

            val openDay = calendarDayPending(context, widgetId, date)
            cell.setOnClickPendingIntent(R.id.widget_day_root, openDay)

            val visible = events.take(MAX_STRIPS)
            visible.forEach { event ->
                val chip = RemoteViews(packageName, R.layout.widget_event_chip)
                chip.setTextViewText(R.id.widget_chip_text, event.title)
                chip.setInt(R.id.widget_chip_text, "setBackgroundResource", chipBackground(event.colorKey))
                chip.setOnClickPendingIntent(R.id.widget_chip_text, openDay)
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

        /**
         * Opens Xiaomi Calendar at the chosen day. Uses the standard
         * CalendarContract "time" deep link; the default calendar app handles
         * it, so JJken never needs write access to the calendar.
         */
        private fun calendarDayPending(
            context: Context,
            widgetId: Int,
            date: LocalDate,
        ): PendingIntent {
            val zone = ZoneId.systemDefault()
            val noon = date.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
            val uri: Uri = CalendarContract.CONTENT_URI.buildUpon()
                .appendPath("time")
                .appendPath(noon.toString())
                .build()
            val intent = Intent(Intent.ACTION_VIEW).apply {
                // Xiaomi Calendar's VIEW filter is typed "time/epoch"; without
                // the type Android shows a chooser with file managers, etc.
                setDataAndType(uri, "time/epoch")
                setPackage(XIAOMI_CALENDAR_PACKAGE)
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
            }
            return PendingIntent.getActivity(
                context,
                requestCode(widgetId, KIND_DATE, date.dayOfMonth),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        /** Opens Xiaomi Calendar's new-event editor, prefilled for the next hour. */
        private fun newEventPending(context: Context, widgetId: Int): PendingIntent {
            val zone = ZoneId.systemDefault()
            val start = LocalDateTime.now().plusHours(1)
                .withMinute(0).withSecond(0).withNano(0)
                .atZone(zone).toInstant().toEpochMilli()
            val end = start + 60L * 60L * 1000L
            val intent = Intent(Intent.ACTION_INSERT).apply {
                setDataAndType(
                    CalendarContract.Events.CONTENT_URI,
                    "vnd.android.cursor.dir/event",
                )
                setPackage(XIAOMI_CALENDAR_PACKAGE)
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
                putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
                putExtra(CalendarContract.EXTRA_EVENT_END_TIME, end)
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
                putExtra(WidgetIntents.EXTRA_WIDGET_ID, widgetId)
            }
            return PendingIntent.getActivity(
                context,
                requestCode(widgetId, KIND_SETTINGS),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun midnightPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, JJkenWidgetProvider::class.java).apply {
                action = ACTION_MIDNIGHT_REFRESH
            }
            return PendingIntent.getBroadcast(
                context,
                REQUEST_MIDNIGHT,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        /** Refreshes "today" highlighting and lunar labels just after midnight. */
        fun scheduleMidnightRefresh(context: Context) {
            val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val nextMidnight = LocalDate.now().plusDays(1)
                .atStartOfDay(ZoneId.systemDefault())
                .plusSeconds(1)
                .toInstant()
                .toEpochMilli()
            alarm.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                nextMidnight,
                midnightPendingIntent(context),
            )
        }

        private fun cancelMidnightRefresh(context: Context) {
            val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            alarm.cancel(midnightPendingIntent(context))
        }
    }
}
