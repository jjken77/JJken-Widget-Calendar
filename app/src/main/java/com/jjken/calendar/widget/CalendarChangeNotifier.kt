package com.jjken.calendar.widget

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import com.jjken.calendar.data.SystemCalendarReader

/**
 * While the process is alive, refresh widgets shortly after Xiaomi Calendar
 * (or any calendar sync adapter) changes CalendarProvider data. A short
 * debounce avoids dozens of redundant RemoteViews updates during a sync.
 *
 * If MIUI later kills the process, widgets still refresh on tap, on the
 * provider's periodic update and when the app/widget setup is opened.
 */
object CalendarChangeNotifier {
    private val handler = Handler(Looper.getMainLooper())
    private var registered = false
    private var appContext: Context? = null

    private val refreshRunnable = Runnable {
        appContext?.let { JJkenWidgetProvider.refreshAll(it) }
    }

    private val observer = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            handler.removeCallbacks(refreshRunnable)
            handler.postDelayed(refreshRunnable, 450L)
        }
    }

    @Synchronized
    fun ensure(context: Context) {
        if (registered) return
        val app = context.applicationContext
        if (!SystemCalendarReader.hasReadPermission(app)) return
        appContext = app
        runCatching {
            app.contentResolver.registerContentObserver(
                CalendarContract.CONTENT_URI,
                true,
                observer,
            )
            registered = true
        }
    }
}

