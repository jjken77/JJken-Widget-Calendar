package com.jjken.calendar.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Receives the daily reminder alarm and the system broadcasts that require
 * the next reminder to be recomputed (boot, manual time/date/timezone change,
 * or installing an app update).
 */
class DailyReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            DailyReminder.ACTION_DAILY_ALARM,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED
            -> DailyReminder.sync(context)
        }
    }
}
