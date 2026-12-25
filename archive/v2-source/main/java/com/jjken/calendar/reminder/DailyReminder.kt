package com.jjken.calendar.reminder

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.jjken.calendar.MainActivity
import com.jjken.calendar.R
import com.jjken.calendar.data.CalendarEvent
import com.jjken.calendar.data.EventRepository
import com.jjken.calendar.widget.WidgetIntents
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

data class ReminderSettings(
    val enabled: Boolean,
    val hour: Int,
    val minute: Int,
)

/**
 * Local-only daily agenda digest.
 *
 * One notification per day, only on days that have events. The exact reminder
 * time is configurable in the app. If the time has already passed when the
 * first event of the day is added, the digest is posted immediately.
 *
 * Everything is persisted in a small private SharedPreferences file and
 * scheduled with AlarmManager. No network or background service is involved.
 */
object DailyReminder {
    const val CHANNEL_ID = "jjken_daily_agenda"
    const val NOTIFICATION_ID = 2401
    const val ACTION_DAILY_ALARM = "com.jjken.calendar.action.DAILY_AGENDA_ALARM"

    private const val PREFS = "jjken_reminder"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_HOUR = "hour"
    private const val KEY_MINUTE = "minute"
    private const val KEY_LAST_DATE = "last_notified_date"
    private const val KEY_LAST_SIGNATURE = "last_notified_signature"
    private const val KEY_LAST_COUNT = "last_notified_count"
    private const val KEY_PERMISSION_ASKED = "notification_permission_asked"
    private const val REQUEST_ALARM = 7402
    private const val REQUEST_OPEN = 7401

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun settings(context: Context): ReminderSettings {
        val p = prefs(context)
        return ReminderSettings(
            enabled = p.getBoolean(KEY_ENABLED, true),
            hour = p.getInt(KEY_HOUR, 8).coerceIn(0, 23),
            minute = p.getInt(KEY_MINUTE, 0).coerceIn(0, 59),
        )
    }

    fun wasPermissionAsked(context: Context): Boolean =
        prefs(context).getBoolean(KEY_PERMISSION_ASKED, false)

    fun markPermissionAsked(context: Context) {
        prefs(context).edit().putBoolean(KEY_PERMISSION_ASKED, true).apply()
    }

    /** True when Android allows this app to actually post a notification. */
    fun canPost(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    /** True when the system lets the app use exact alarms. */
    fun canScheduleExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return alarm.canScheduleExactAlarms()
    }

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "每日日程提醒",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "有日程的当天提醒当天的日程"
            enableVibration(true)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }
        manager.createNotificationChannel(channel)
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        val app = context.applicationContext
        prefs(app).edit().putBoolean(KEY_ENABLED, enabled).apply()
        if (!enabled) {
            cancelAlarm(app)
            cancelDigest(app)
            resetDeliveredState(app)
        }
        sync(app)
    }

    fun setTime(context: Context, hour: Int, minute: Int) {
        val app = context.applicationContext
        prefs(app).edit()
            .putInt(KEY_HOUR, hour.coerceIn(0, 23))
            .putInt(KEY_MINUTE, minute.coerceIn(0, 59))
            .apply()
        // A new time is a new reminder: let it alert once at the new time.
        cancelAlarm(app)
        cancelDigest(app)
        resetDeliveredState(app)
        sync(app)
    }

    /**
     * Recomputes the next alarm and, when due, posts/updates today's digest.
     * Called on app start/resume, after event changes, after settings changes
     * and from the alarm/boot/time-change receiver. Safe to call repeatedly.
     */
    @Synchronized
    fun sync(context: Context) {
        val app = context.applicationContext
        ensureChannel(app)
        val settings = settings(app)
        if (!settings.enabled) {
            cancelAlarm(app)
            return
        }

        val notificationManager =
            app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val store = prefs(app)
        val today = LocalDate.now()
        val todayKey = today.toString()
        val now = LocalDateTime.now()
        val zone = ZoneId.systemDefault()
        val prefsNow = System.currentTimeMillis()

        // Yesterday's digest is stale once the date rolls over.
        var lastDate = store.getString(KEY_LAST_DATE, null)
        var lastSignature = store.getString(KEY_LAST_SIGNATURE, "").orEmpty()
        var lastCount = store.getInt(KEY_LAST_COUNT, 0)
        if (lastDate != null && lastDate != todayKey) {
            notificationManager.cancel(NOTIFICATION_ID)
            resetDeliveredState(app)
            lastDate = null
            lastSignature = ""
            lastCount = 0
        }

        val allEvents = EventRepository.events.value
        val byDate = allEvents.groupBy { it.date }
        val todayEvents = byDate[today].orEmpty()
            .sortedWith(compareBy<CalendarEvent>({ it.createdAt }, { it.id }))
        val signature = todayEvents.joinToString("\u001F") {
            "${it.id}:${it.title}:${it.colorKey}"
        }
        val reminderTime = LocalTime.of(settings.hour, settings.minute)
        val timeReached = !now.toLocalTime().isBefore(reminderTime)

        if (todayEvents.isNotEmpty() && timeReached && canPost(app)) {
            if (lastDate != todayKey || lastSignature != signature) {
                // Additions (or the first digest of the day) alert again.
                // Edits/deletions after a digest update it silently.
                val shouldAlert = lastDate != todayKey || todayEvents.size > lastCount
                notifyDigest(app, todayEvents, shouldAlert)
                store.edit()
                    .putString(KEY_LAST_DATE, todayKey)
                    .putString(KEY_LAST_SIGNATURE, signature)
                    .putInt(KEY_LAST_COUNT, todayEvents.size)
                    .apply()
                lastDate = todayKey
                lastSignature = signature
                lastCount = todayEvents.size
            }
        } else if (todayEvents.isEmpty() && lastDate == todayKey) {
            // The last event of today was deleted: don't leave a stale digest.
            cancelDigest(app)
            store.edit()
                .putString(KEY_LAST_SIGNATURE, "")
                .putInt(KEY_LAST_COUNT, 0)
                .apply()
        }

        // Earliest future reminder time belonging to a day that has events.
        val nextAt = byDate.asSequence()
            .filter { (date, list) -> date >= today && list.isNotEmpty() }
            .map { (date, _) ->
                LocalDateTime.of(date, reminderTime).atZone(zone).toInstant().toEpochMilli()
            }
            .filter { it > prefsNow + 500L }
            .minOrNull()

        if (nextAt != null) {
            scheduleAlarm(app, nextAt)
        } else {
            cancelAlarm(app)
        }
    }

    private fun notifyDigest(
        context: Context,
        eventsForToday: List<CalendarEvent>,
        alertAgain: Boolean,
    ) {
        val count = eventsForToday.size
        val shown = eventsForToday.take(3)
        val more = count - shown.size
        val title = "今天有 $count 条日程"
        val shortBody = shown.joinToString("、") { it.title } +
            if (more > 0) " 等 $count 条" else ""
        val bigBody = buildString {
            shown.forEach { append("• ").append(it.title).append('\n') }
            if (more > 0) append("还有 ").append(more).append(" 条日程")
        }.trimEnd()

        val openIntent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            putExtra(WidgetIntents.EXTRA_DATE, LocalDate.now().toString())
        }
        val openPending = PendingIntent.getActivity(
            context,
            REQUEST_OPEN,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.ic_launcher_bg))
            .setContentTitle(title)
            .setContentText(shortBody)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigBody))
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openPending)
            .setOnlyAlertOnce(!alertAgain)
            .setAutoCancel(true)
            .setWhen(System.currentTimeMillis())
            .setShowWhen(true)
            .build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, notification)
    }

    private fun resetDeliveredState(context: Context) {
        prefs(context).edit()
            .remove(KEY_LAST_DATE)
            .remove(KEY_LAST_SIGNATURE)
            .remove(KEY_LAST_COUNT)
            .apply()
    }

    private fun cancelDigest(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(NOTIFICATION_ID)
    }

    private fun scheduleAlarm(context: Context, triggerAtMillis: Long) {
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pending = alarmPending(context)
        try {
            if (canScheduleExact(context)) {
                alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
            } else {
                // Still works without the special exact-alarm access, but MIUI
                // may deliver it a little later in Doze mode.
                alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
            }
        } catch (_: SecurityException) {
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
        }
    }

    private fun cancelAlarm(context: Context) {
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarm.cancel(alarmPending(context))
    }

    private fun alarmPending(context: Context): PendingIntent {
        val intent = Intent(context, DailyReminderReceiver::class.java).apply {
            action = ACTION_DAILY_ALARM
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_ALARM,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

