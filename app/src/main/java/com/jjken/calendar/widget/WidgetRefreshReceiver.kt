package com.jjken.calendar.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Re-syncs widgets after reboot, a clock/time-zone change or an app update.
 * Everything is read again from CalendarProvider; no cached events exist.
 */
class WidgetRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED -> {
                CalendarChangeNotifier.ensure(context)
                JJkenWidgetProvider.refreshAll(context)
                JJkenWidgetProvider.scheduleMidnightRefresh(context)
            }
        }
    }
}

